package lazuli.loader.core;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.ServiceLoader;
import java.util.Set;
import lazuli.loader.core.discovery.ArchiveFile;
import lazuli.loader.core.discovery.Discovery;
import lazuli.loader.core.events.Bus;
import lazuli.loader.core.hooks.SiteSet;
import lazuli.loader.core.mapping.RuntimeMappings;
import lazuli.loader.core.pipeline.TransformTable;
import lazuli.loader.core.registry.RegistryTable;
import lazuli.loader.core.report.Report;
import lazuli.loader.spi.Adapter;
import lazuli.loader.spi.Archive;
import lazuli.loader.spi.Claim;
import lazuli.loader.spi.Environment;
import lazuli.loader.spi.Event;
import lazuli.loader.spi.Lifecycle;
import lazuli.loader.spi.LoaderException;
import lazuli.loader.spi.Mappings;
import lazuli.loader.spi.Registries;
import lazuli.loader.spi.Severity;
import lazuli.loader.spi.Side;

/** The lazuli-loader core: discovery, classification, configuration, the seal, and event dispatch. */
public final class LoaderCore {
    private static LoaderCore instance;

    private final Host host;
    private final Environment environment;
    private final Report report;
    private final Bus bus = new Bus();
    private final TransformTable transforms = new TransformTable();
    private final RuntimeMappings mappings;
    private final SiteSet sites;
    private final RegistryTable registries;
    private final List<ArchiveFile> archives = new ArrayList<>();
    private final Map<String, String> owners = new HashMap<>();
    private final List<Archive> pendingClassPath = new ArrayList<>();
    private final SiteInjector injector;
    private boolean lifecycleFired;

    private LoaderCore(Host host) throws IOException {
        this.host = host;
        this.environment = host.environment();
        this.report = new Report(environment.gameDir());
        String official = environment.side() == Side.SERVER ? "serverOfficial" : "clientOfficial";
        this.mappings = new RuntimeMappings(host.runtimeNamespace(), official, host::gameClassBytes,
                environment.cacheDir());
        this.sites = loadSites(environment.gameVersion());
        this.registries = new RegistryTable(new Registrar(sites));
        this.injector = new SiteInjector(this);
    }

    /** Boots once per class loader; later calls return the same core. Fails closed. */
    public static synchronized LoaderCore boot(Host host) {
        if (instance != null) {
            return instance;
        }
        try {
            LoaderCore core = new LoaderCore(host);
            core.report.begin();
            try (InputStream tiny = host.intermediaryMappings()) {
                core.mappings.addTiny(tiny, "intermediary", core.mappings.runtimeNamespace());
            }
            core.start();
            instance = core;
            Hooks.install(core);
            return core;
        } catch (IOException error) {
            throw new LoaderException("core.io", error.toString(), error);
        }
    }

    private void start() throws IOException {
        archives.addAll(Discovery.discover(environment));
        List<Adapter> adapters = adapters();
        new Classifier(report, environment).classify(adapters, archives, owners);
        for (Adapter adapter : adapters) {
            adapter.configure(new CoreContext(this, adapter));
        }
        injector.seal();
        report.section("archives", archiveRows());
        report.section("transforms", transforms.order());
        report.section("game-targets", new ArrayList<>(transforms.gameTargets()));
        report.write();
    }

    private List<Adapter> adapters() {
        List<Adapter> out = new ArrayList<>();
        for (Adapter adapter : ServiceLoader.load(Adapter.class, host.loaderClassLoader())) {
            if (adapter.spiVersion() != Adapter.SPI_VERSION) {
                throw new LoaderException("adapter.spi", adapter.id() + " was built for SPI " + adapter.spiVersion());
            }
            out.add(adapter);
        }
        Collections.sort(out, (a, b) -> a.priority() != b.priority() ? Integer.compare(a.priority(), b.priority())
                : a.id().compareTo(b.id()));
        for (int i = 1; i < out.size(); i++) {
            if (out.get(i).id().equals(out.get(i - 1).id())) {
                throw new LoaderException("adapter.duplicate", out.get(i).id());
            }
        }
        for (Adapter adapter : out) {
            report.line("adapter " + adapter.id() + " priority " + adapter.priority());
        }
        return out;
    }

    private List<String> archiveRows() {
        List<String> rows = new ArrayList<>();
        for (ArchiveFile archive : archives) {
            rows.add(archive.fileName() + "\t" + archive.sha256() + "\t" + archive.origin() + "\t"
                    + owners.getOrDefault(archive.sha256() + archive.fileName(), "-"));
        }
        return rows;
    }

    private static SiteSet loadSites(String game) {
        String name = "lazuli.loader.hooks." + GamePackages.of(game) + ".SitePatches";
        try {
            return (SiteSet) Class.forName(name, true, LoaderCore.class.getClassLoader()).newInstance();
        } catch (ReflectiveOperationException error) {
            throw new LoaderException("core.no-sites", "no generated hook sites for " + game + " (" + name + ")", error);
        }
    }

    /**
     * Fires an event. The first firing of the side's init site first fires the lifecycle events,
     * with the site's arguments.
     */
    public Event fire(String id, Object... args) {
        if (!lifecycleFired && id.equals(injector.initSite())) {
            lifecycleFired = true;
            for (String phase : new String[] {Lifecycle.PRE_INIT, Lifecycle.INIT, Lifecycle.POST_INIT,
                Lifecycle.FINISHED}) {
                bus.fire(phase, args);
            }
            List<String> rows = new ArrayList<>();
            for (Registries.Entry entry : registries.snapshot()) {
                rows.add(entry.toString());
            }
            report.section("registry", rows);
            report.section("changes", transforms.changes);
            report.write();
        }
        return bus.fire(id, args);
    }

    /** Runs the pipeline over a game class; returns new bytes or {@code null} when unchanged. */
    public byte[] transformGame(String runtimeName, byte[] bytes) {
        return transforms.run(runtimeName, bytes, true);
    }

    /** The game classes the pipeline may change, in runtime names, sorted. */
    public Set<String> gameTargets() {
        return transforms.gameTargets();
    }

    boolean injected(String id) {
        return injector.injected(id);
    }

    void queueClassPath(Archive archive) {
        if (injector.sealed()) {
            throw new LoaderException("classpath.late", archive.fileName() + " added after the seal");
        }
        pendingClassPath.add(archive);
    }

    List<Archive> pendingClassPath() {
        return pendingClassPath;
    }

    String ownerOf(Archive archive) {
        return owners.get(archive.sha256() + archive.fileName());
    }

    void severe(String code, String subject, String message) {
        report.finding(Severity.ERROR, code, "core", subject, message);
    }

    Environment environment() {
        return environment;
    }

    List<ArchiveFile> archives() {
        return archives;
    }

    Host host() {
        return host;
    }

    TransformTable transformTable() {
        return transforms;
    }

    Bus bus() {
        return bus;
    }

    SiteSet sites() {
        return sites;
    }

    public Mappings mappings() {
        return mappings;
    }

    public ClassLoader gameLoader() {
        return host.gameLoader();
    }

    Registries registries() {
        return registries;
    }

    Report report() {
        return report;
    }
}
