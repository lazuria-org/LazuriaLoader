package lazuria.core;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.ServiceLoader;
import java.nio.file.Path;
import java.util.Set;
import lazuria.core.discovery.ArchiveFile;
import lazuria.core.discovery.Discovery;
import lazuria.core.events.Bus;
import lazuria.core.hooks.SiteInfo;
import lazuria.core.hooks.SiteSet;
import lazuria.core.mapping.RuntimeMappings;
import lazuria.core.pipeline.TransformTable;
import lazuria.core.registry.BlockIds;
import lazuria.core.registry.RegistryTable;
import lazuria.core.report.Report;
import lazuria.api.Adapter;
import lazuria.api.Archive;
import lazuria.api.Claim;
import lazuria.api.Environment;
import lazuria.api.Event;
import lazuria.api.Lifecycle;
import lazuria.api.LoaderException;
import lazuria.api.Mappings;
import lazuria.api.Registries;
import lazuria.api.Severity;
import lazuria.api.Side;

/** The lazuria-loader core: discovery, classification, configuration, the seal, and event dispatch. */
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
    private static final String BLOCK_ID = "registry.block-id";
    private boolean lifecycleFired;
    private boolean startedEarly;
    private BlockIds blockIds;

    private LoaderCore(Host host) throws IOException {
        this.host = host;
        this.environment = lazuria.core.config.ConfiguredEnvironment.of(host.environment());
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
            lazuria.core.hooks.Patching.framesComputed = host.computesFrames();
            core.report.begin();
            RuntimeNames.check(core.environment, host.runtimeNamespace(), core.report);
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
        installBlockIds();
        injector.seal();
        report.section("archives", archiveRows());
        report.section("transforms", transforms.order());
        report.section("game-targets", new ArrayList<>(transforms.gameTargets()));
        report.write();
    }

    /**
     * Block ids above 255 ({@link BlockIds}). {@code ids.remap}: {@code auto} (the default) is on
     * for a server that loads mod archives, {@code on}, {@code off}. A client keeps its ids until
     * the server's table reaches it at login. Off whenever wide ids ({@code ids.extend}) are on.
     */
    private void installBlockIds() {
        String mode = environment.property("ids.remap", "auto");
        boolean modded = false;
        for (ArchiveFile archive : archives) {
            modded |= archive.origin() != Archive.Origin.HOST && owners.containsKey(archive.sha256() + archive.fileName());
        }
        boolean wide = "on".equals(environment.property("ids.extend", "off"));
        boolean on = !wide && (mode.equals("on") || (mode.equals("auto") && environment.side() == Side.SERVER && modded));
        String owner = null;
        for (SiteInfo site : sites.sites()) {
            owner = site.id.equals(BLOCK_ID) ? site.owner : owner;
        }
        if (!on || owner == null) {
            return;
        }
        String runtime = mappings.mapClass("intermediary", owner).replace('/', '.');
        Path sidecar = environment.gameDir().resolve("lazuria").resolve("block-ids.txt");
        bus.view("core").on(BLOCK_ID, 0, event -> event.result(blockIds(runtime, sidecar).remap((Integer) event.arg(0))));
        report.line("ids.remap on, sidecar " + sidecar);
    }

    private synchronized BlockIds blockIds(String blockClass, Path sidecar) {
        if (blockIds == null) {
            try {
                blockIds = new BlockIds(Class.forName(blockClass, false, host.gameLoader()), sidecar,
                        report.view("core"));
            } catch (ClassNotFoundException error) {
                throw new LoaderException("ids.block-class", blockClass, error);
            }
        }
        return blockIds;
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
        String name = "lazuria.hooks." + GamePackages.of(game) + ".SitePatches";
        try {
            return (SiteSet) Class.forName(name, true, LoaderCore.class.getClassLoader()).newInstance();
        } catch (ReflectiveOperationException error) {
            throw new LoaderException("core.no-sites", "no generated hook sites for " + game + " (" + name + ")", error);
        }
    }

    /** Fires the init site's event ahead of the site, once ({@link Hooks#start}). */
    void start(Object game) {
        if (!startedEarly) {
            fire(injector.initSite(), game);
            startedEarly = true;
        }
    }

    /**
     * Fires an event. The first firing of the side's init site first fires the lifecycle events,
     * with the site's arguments.
     */
    public Event fire(String id, Object... args) {
        if (startedEarly && id.equals(injector.initSite())) {
            return bus.fire("core.started-early", args); // its listeners heard of it before the title screen
        }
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
            report.section("changes", transforms.changes());
            report.write();
        }
        return bus.fire(id, args);
    }

    /**
     * Runs the pipeline over a game class; returns new bytes or {@code null} when unchanged. When the
     * host {@link Host#replacesAtDefinition replaces at definition}, the {@code REPLACE} phase ran
     * there ({@link #replaceAtDefinition}) and this runs the phases after it.
     */
    public byte[] transformGame(String runtimeName, byte[] bytes) {
        return transformGame(runtimeName, bytes, host.replacesAtDefinition());
    }

    /**
     * {@link #transformGame(String, byte[])} for a host that knows per class whether the
     * {@code REPLACE} phase already ran ({@code replaced}): then the phases after it run, else all.
     */
    public byte[] transformGame(String runtimeName, byte[] bytes, boolean replaced) {
        return replaced ? transforms.afterReplace(runtimeName, bytes, true) : transforms.run(runtimeName, bytes, true);
    }

    /**
     * The {@code REPLACE} transforms over a class the host is defining, before any other
     * transformer: the replacement, or {@code null} when none applies. A class outside the game
     * then gets the rest of the pipeline too, since nothing else runs it over the new bytes.
     */
    public byte[] replaceAtDefinition(String runtimeName, byte[] bytes, boolean game) {
        if (!transforms.replaces(runtimeName, game)) {
            return null;
        }
        byte[] replaced = transforms.replace(runtimeName, bytes, game);
        if (replaced == null || game) {
            return replaced;
        }
        byte[] rest = transforms.afterReplace(runtimeName, replaced, false);
        return rest == null ? replaced : rest;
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

    RuntimeMappings runtimeMappings() {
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
