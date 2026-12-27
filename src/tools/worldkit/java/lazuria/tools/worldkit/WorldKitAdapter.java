package lazuria.tools.worldkit;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Map;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import lazuria.api.Adapter;
import lazuria.api.AdapterContext;
import lazuria.api.Archive;
import lazuria.api.Claim;
import lazuria.api.Environment;
import lazuria.api.Lifecycle;
import lazuria.api.LoaderException;
import lazuria.api.Mappings;
import lazuria.api.Severity;
import lazuria.api.Side;

/**
 * World kit: a test tool, off by default. With every {@code worldkit.*} setting empty it registers
 * nothing and the game is untouched. In a client world (single player, or a dedicated host) it can
 * <ul>
 * <li>{@code worldkit.export=DIR}: write the registry snapshot (blocks with their distinct metadata
 * values, items, entities, block entities, recipes), each entry attributed to the archive whose class
 * the game loaded;
 * <li>{@code worldkit.city=LAYOUT}: build a test world from a layout file (a flat base, roads and
 * signs, one plot per archive with each of its blocks, containers and entities, and curated fixtures
 * from data files), once per world, and write the lot metadata next to the layout's output;
 * <li>{@code worldkit.watch=LOTS}: while the world runs, write per-lot observations every
 * {@code worldkit.watch-every} ticks (item totals, block entities, entities, tick rate).
 * <li>{@code worldkit.keep-alive=NAME,...}: named players are put back at full health when they fall
 * under 10, so a scripted test player plays on;</li>
 * <li>{@code worldkit.keep=LOTS}: while the world runs, keep the museum's dropped items and penned
 * mobs on show (the game would remove them);
 * <li>{@code worldkit.shots=FILE}: in a windowed client, open {@code worldkit.open} and save a
 * screenshot from each pose of the file;</li>
 * <li>{@code worldkit.gallery=DIR}: in a windowed client, a picture of every item and block.
 * </ul>
 * Nothing here names a mod: what a world holds comes from the registries and from data files.
 */
public final class WorldKitAdapter implements Adapter {
    private static WorldKitHooks hooks;

    @Override
    public String id() {
        return "worldkit";
    }

    @Override
    public int priority() {
        return 310;
    }

    @Override
    public Claim classify(Archive archive, Environment environment) {
        return Claim.none();
    }

    @Override
    public void configure(AdapterContext context) {
        Environment env = context.environment();
        boolean on = !env.property("worldkit.export", "").isEmpty() || !env.property("worldkit.city", "").isEmpty()
                || !env.property("worldkit.watch", "").isEmpty() || !env.property("worldkit.shots", "").isEmpty()
                || !env.property("worldkit.scenery", "").isEmpty() || !env.property("worldkit.keep", "").isEmpty()
                || !env.property("worldkit.keep-alive", "").isEmpty()
                || !env.property("worldkit.gallery", "").isEmpty();
        if (env.side() != Side.CLIENT || !on) {
            return;
        }
        if (!env.gameVersion().equals("b1.7.3")) {
            throw context.diagnostics().fatal("worldkit.game", env.gameVersion(), "the world kit is written for b1.7.3");
        }
        String namespace = context.mappings().runtimeNamespace();
        String names = namespace.equals("intermediary") ? "intermediary" : "clientOfficial";
        context.classPath().add(context.derive("worldkit-game-" + names + ".jar", gameClasses(names)));
        Mappings mappings = context.mappings();
        Predicate<String> game = n -> context.gameClassBytes(n.replace('.', '/')) != null;
        Map<String, String> owners = new TreeMap<>();
        Function<String, String> runtime = n -> mappings.mapClass("official", n.replace('.', '/')).replace('/', '.');
        for (Map.Entry<String, String> e : ClassOwners.of(context.archives(), n -> game.test(runtime.apply(n)))
                .entrySet()) {
            owners.put(runtime.apply(e.getKey()), e.getValue());
        }
        context.diagnostics().log(Severity.INFO, "world kit on, " + owners.size() + " archive classes, names " + namespace);
        context.events().on(Lifecycle.CLIENT_STARTED, 1100, e -> hooks(context).started(env, context.diagnostics(),
                owners, game, e.arg(0)));
        context.events().on(Lifecycle.CLIENT_TICK, 1100, e -> hooks(context).tick(e.arg(0)));
    }

    /** The game-linked classes for the runtime namespace, from the nested archive the build wrote. */
    private static SortedMap<String, byte[]> gameClasses(String namespace) {
        String name = "lazuria/worldkit/game-" + namespace + ".jar";
        SortedMap<String, byte[]> entries = new TreeMap<>();
        try (InputStream raw = WorldKitAdapter.class.getClassLoader().getResourceAsStream(name)) {
            if (raw == null) {
                throw new LoaderException("worldkit.names", "no world kit classes for the runtime names " + namespace,
                        null);
            }
            try (ZipInputStream zip = new ZipInputStream(raw)) {
                for (ZipEntry entry; (entry = zip.getNextEntry()) != null;) {
                    ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                    byte[] buffer = new byte[8192];
                    for (int n; (n = zip.read(buffer)) > 0;) {
                        bytes.write(buffer, 0, n);
                    }
                    entries.put(entry.getName(), bytes.toByteArray());
                }
            }
        } catch (IOException error) {
            throw new LoaderException("worldkit.archive", error.toString(), error);
        }
        return entries;
    }

    private static synchronized WorldKitHooks hooks(AdapterContext context) {
        if (hooks == null) {
            try {
                hooks = (WorldKitHooks) Class.forName("lazuria.tools.worldkit.game.WorldKit", true,
                        context.classPath().gameLoader()).newInstance();
            } catch (ReflectiveOperationException error) {
                throw new LoaderException("worldkit.bridge", error.toString(), error);
            }
        }
        return hooks;
    }
}
