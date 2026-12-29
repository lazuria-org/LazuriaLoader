package lazuria.mods.bridge125;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.SortedMap;
import java.util.TreeMap;
import lazuria.api.Adapter;
import lazuria.api.AdapterContext;
import lazuria.api.Archive;
import lazuria.api.Claim;
import lazuria.api.Environment;
import lazuria.api.Lifecycle;
import lazuria.api.Severity;
import lazuria.api.Side;
import lazuria.mods.bridge125.jar125.Bundled125;
import lazuria.mods.bridge125.jar125.Climates125;
import lazuria.mods.bridge125.jar125.Game125;
import lazuria.mods.bridge125.jar125.VanillaAi;
import lazuria.mods.bridge125.sites.GamePatches;
import lazuria.mods.bridge125.sites.PrivateReach;
import lazuria.mods.bridge125.translate.Era125Names;
import lazuria.mods.bridge125.translate.GameCall;
import lazuria.mods.bridge125.translate.ModTranslation;
import lazuria.mods.bridge125.translate.BetaStandIns;
import lazuria.mods.bridge125.translate.Namespace125;
import lazuria.mods.modloader.ModArchives;

/**
 * Minecraft 1.2.5 ModLoader mods on Beta 1.7.3 ({@code docs/reference/bridge-125.md}). It claims a
 * {@code mods/} archive whose root {@code mod_*} class has the 1.2.5 {@code BaseMod} shape, checks
 * and translates it into runtime names ({@link ModTranslation}), puts the result on the class path,
 * and starts the mods at {@code mod.init} through the relocated ModLoader API it ships. A reference
 * the bridge cannot satisfy stops the boot before any game class loads.
 */
public final class Bridge125Adapter implements Adapter {
    /** The 1.2.5 Calamus gen2 file the build packs into the loader archive. */
    static final String TINY = "lazuria/bridge125/calamus-1.2.5.tiny";
    /** Fired by the stationapi adapter where ModLoader starts, while StationAPI's registries still take entries. */
    static final String REGISTRIES_OPEN = "registries.open";

    @Override
    public String id() {
        return "bridge-1.2.5";
    }

    @Override
    public int priority() {
        return 400;
    }

    @Override
    public Claim classify(Archive archive, Environment environment) {
        boolean beta = environment.gameVersion().equals("b1.7.3");
        return beta && archive.origin() == Archive.Origin.MODS && !modClasses(archive).isEmpty()
                ? Claim.own("mod-1.2.5") : Claim.none();
    }

    /**
     * The {@code mod_*} classes with the 1.2.5 {@code BaseMod} shape, by name. ModLoader 1.2.5 under
     * Forge finds them in any package, not only at the archive's root.
     */
    static List<String> modClasses(Archive archive) {
        List<String> out = new ArrayList<>();
        for (String entry : archive.entries()) {
            String simple = entry.substring(entry.lastIndexOf('/') + 1);
            if (simple.startsWith("mod_") && simple.indexOf('$') < 0 && entry.endsWith(".class")
                    && !entry.startsWith("META-INF/")
                    && ModArchives.baseMod125(archive, entry)) {
                out.add(entry.substring(0, entry.length() - 6));
            }
        }
        return out;
    }

    @Override
    public void configure(AdapterContext context) {
        if (context.claimed().isEmpty()) {
            return;
        }
        if (context.environment().side() != Side.CLIENT) {
            throw context.diagnostics().fatal("bridge125.side", context.claimed().get(0).fileName(),
                    "1.2.5 mods run in single player only for now; a server cannot load them yet");
        }
        String runtime = context.mappings().runtimeNamespace();
        SortedMap<String, byte[]> api = Bundled125.nested("lazuria/bridge125/game-" + runtime + ".jar");
        List<String> mods = new ArrayList<>();
        Game125 game125 = Game125.locate(context.environment(), line -> context.diagnostics()
                .log(Severity.INFO, "1.2.5 bridge: " + line));
        SortedMap<String, byte[]> era = new TreeMap<>();
        java.util.SortedSet<String> content = new java.util.TreeSet<>();
        List<String> fields = new ArrayList<>();
        java.util.SortedSet<String> methods = new java.util.TreeSet<>();
        int refused = 0;
        java.util.Map<String, byte[]> together = new java.util.HashMap<>();
        for (Archive archive : context.claimed()) {
            for (String entry : archive.entries()) {
                if (entry.endsWith(".class") && !together.containsKey(entry.substring(0, entry.length() - 6))) {
                    together.put(entry.substring(0, entry.length() - 6), read(context, archive, entry));
                }
            }
        }
        Map<String, String> copies = new HashMap<>(); // the translated copy to the installed archive (CodeSources)
        List<Map<String, byte[]>> reached = new ArrayList<>(); // the translated classes (PrivateReach)
        BetaStandIns.on = !context.environment().property("bridge125.beta-only", "on").equals("off");
        Namespace125 space = namespace(context);
        together = space.classes(together);
        for (Archive archive : context.claimed()) {
            ModTranslation.Result result = translate(context, archive, api, together, game125, space);
            for (String problem : result.problems) {
                String[] p = problem.split("\t", 3);
                context.diagnostics().report(Severity.ERROR, p[0], archive.fileName() + "!" + p[1], p[2]);
            }
            refused += result.problems.isEmpty() ? 0 : 1;
            if (result.problems.isEmpty()) {
                OwnFolders.keepApart(context, archive, result.entries); // a copy of a mod another ecosystem has too
                Archive copy = context.derive(archive.fileName() + "@1.2.5>" + runtime, result.entries, archive);
                context.classPath().add(copy);
                copies.put(copy.sha256(), archive.path().toUri().toString());
                reached.add(result.entries);
                mods.addAll(result.modClasses);
                era.putAll(result.game125);
                content.addAll(result.content);
                fields.addAll(result.fields);
                methods.addAll(result.methods);
                context.diagnostics().log(Severity.INFO, "translated " + archive.fileName() + " " + result.modClasses);
                if (!result.unloaded.isEmpty()) {
                    context.diagnostics().log(Severity.INFO, "left out " + result.unloaded.size() + " class(es) of "
                            + archive.fileName() + " that integrate with a mod not installed: " + result.unloaded);
                }
            }
        }
        Map<String, String> starters = VanillaAi.build(context, together, api, game125, era, content); // 1.2.5's AI
        if (refused > 0) {
            throw context.diagnostics().fatal("bridge125.refused", refused + " archive(s)",
                    "1.2.5 mods use what Beta 1.7.3 or the bridge does not have; see the bridge125.* findings");
        }
        context.classPath().add(context.derive("bridge-1.2.5-api-" + runtime + ".jar", api));
        reached.add(era);
        PrivateReach.register(context, reached);
        if (!era.isEmpty()) {
            era.putAll(game125.resources());
            context.classPath().add(context.derive("minecraft-1.2.5@translated>" + runtime, era));
            context.diagnostics().log(Severity.INFO, "translated " + era.size() + " entries out of the player's"
                    + " 1.2.5 JAR, " + content.size() + " constant(s)");
        }
        GamePatches.register(context);
        List<String> holders = new ArrayList<>(content);
        boolean[] begun = {false};
        lazuria.api.EventBus.Listener begin = e -> {
            if (!begun[0]) {
                begun[0] = true;
                new GameCall(context, "lazuria.mods.bridge125.api.fml.common.PrivateFields").call("table",
                        fields);
                new GameCall(context, "lazuria.mods.bridge125.api.era.ForgeMethods").call("table",
                        new ArrayList<>(methods));
                new GameCall(context, "lazuria.mods.bridge125.api.era.CodeSources").call("table", copies);
                new GameCall(context, "lazuria.mods.bridge125.api.era.MobAi").call("starters", starters);
                new GameCall(context, "lazuria.mods.bridge125.api.era.Biomes").call("climates",
                        (Object) Climates125.read(game125));
                start(context, "content", holders);
                start(context, "load", mods);
            }
        };
        context.events().on(Lifecycle.INIT, 0, begin);
        // with StationAPI, where ModLoader starts before StationAPI freezes its registries (registries.open)
        // and their modsLoaded() there too: RedPower makes its items in it, which a frozen registry refuses
        boolean[] loaded = {false};
        context.events().on(REGISTRIES_OPEN, 0, e -> {
            begin.handle(e);
            loaded[0] = true;
            loaded(context, mods);
        });
        GameCall callbacks = new GameCall(context, "lazuria.mods.bridge125.api.Callbacks");
        context.events().on(Lifecycle.POST_INIT, 0, e -> {
            if (!loaded[0]) {
                loaded(context, mods);
            }
            callbacks.call("textures");
        });
        context.events().on(Lifecycle.CLIENT_TICK, 0, e -> callbacks.call("tick", e.arg(0)));
        // StationAPI's renderer asks which file an item is drawn from (stationapi/compat/OwnSheets)
        GameCall files = new GameCall(context, "lazuria.mods.bridge125.api.era.Textures");
        context.events().on("client.texture-file", 0, e -> e.result(files.call("named", e.arg(0))));
        context.events().on("item.fuel", 0, e -> {
            Object burnTime = callbacks.call("fuel", e.arg(0), e.arg(1));
            if (burnTime != null) {
                e.result(burnTime);
            }
        });
        context.events().on("item.smelted", 0, e -> callbacks.call("smelted", e.arg(0), e.arg(1)));
        context.events().on("item.crafted", 0, e -> callbacks.call("crafted", e.arg(0), e.arg(1)));
        context.events().on("worldgen.local-populate", 0, e -> callbacks.call("populate", e.arg(0), e.arg(1),
                e.arg(2), e.arg(3)));
        GameCall events = new GameCall(context, "lazuria.mods.bridge125.api.era.ForgeEvents");
        context.events().on("client.world-set", 0, e -> events.call("worldSet", e.arg(1)));
        context.events().on("hosting.world-left", 0, e -> events.call("worldLeft", e.arg(0)));
        context.events().on("hosting.player-left", 0, e -> events.call("playerLeft", e.arg(0)));
        context.events().on("world.saved", 0, e -> events.call("worldSaved", e.arg(0)));
        context.events().on("world.chunk-loaded", 0, e -> events.call("chunkLoaded", e.arg(0)));
        java.util.Set<String> names = new java.util.HashSet<>(together.keySet());
        if (context.environment().property("bridge125.beta-audit", "off").equals("on")) {
            context.events().on(Lifecycle.POST_INIT, 200, e -> new GameCall(context,
                    "lazuria.mods.bridge125.api.BetaAudit").call("audit", (Object) new ArrayList<>(names)));
        }
        context.events().on("hosting.era-class", 0, e -> e.result(names.contains(((String) e.arg(0)).replace('.', '/'))));
        // a Lazuria host's custom payloads and connections (api/Channels, host-contract.md "Custom payloads")
        GameCall channels = new GameCall(context, "lazuria.mods.bridge125.api.Channels");
        context.events().on("hosting.payload", 0, e -> {
            if (e.result() == null) { // else a mod's patch did what its guest's message asks (mods/patches)
                channels.call("received", e.arg(0), e.arg(1), e.arg(2), e.arg(3));
            }
        });
        GameCall forge = new GameCall(context, "lazuria.mods.bridge125.api.forge.MinecraftForge");
        context.events().on("hosting.chunk-kept", 0, e -> e.result(forge.call("keepsChunk", e.arg(0))));
        context.events().on("hosting.active-chunks", 0, e -> forge.call("activeChunks", e.arg(0), e.arg(1)));
        context.events().on("hosting.tick-start", 0, e -> callbacks.call("tickStart", e.arg(0)));
        context.events().on("hosting.world-tick", 0, e -> callbacks.call("worldTick", e.arg(0), e.arg(1)));
        context.events().on("hosting.description", 0, e -> e.result(channels.call("description", e.arg(0))));
        GameCall digs = new GameCall(context, "lazuria.mods.bridge125.api.Digs");
        context.events().on("hosting.mining-speed", 0, e -> {
            Object speed = digs.call("forGuest", e.arg(0), e.arg(1), e.arg(2), e.arg(3), e.arg(4));
            if (speed != null) {
                e.result(speed);
            }
        });
        context.events().on("hosting.connected", 0, e -> channels.call("connected", e.arg(0), e.arg(1)));
        context.events().on("hosting.disconnected", 0, e -> channels.call("disconnected", e.arg(0), e.arg(1), e.arg(2)));
    }

    private static byte[] read(AdapterContext context, Archive archive, String entry) {
        try {
            return archive.read(entry);
        } catch (IOException error) {
            throw context.diagnostics().fatal("bridge125.read", archive.fileName() + "!" + entry, error.toString());
        }
    }

    /** One archive, with the classes of the 1.2.5 archives beside it ({@code together}) visible to it. */
    private static ModTranslation.Result translate(AdapterContext context, Archive archive,
            SortedMap<String, byte[]> api, java.util.Map<String, byte[]> together, Game125 game125,
            Namespace125 space) {
        SortedMap<String, byte[]> entries = new TreeMap<>();
        for (String entry : archive.entries()) {
            entries.put(entry, read(context, archive, entry));
        }
        return translate(context, space.entries(entries), space.names(modClasses(archive)), api, together, game125);
    }

    /** Entries in 1.2.5 names (after the namespace's moves), with the 1.2.5 archives' classes beside them. */
    public static ModTranslation.Result translate(AdapterContext context, SortedMap<String, byte[]> entries,
            List<String> modClasses, SortedMap<String, byte[]> api, java.util.Map<String, byte[]> together,
            Game125 game125) {
        try (InputStream tiny = Bundled125.resource(TINY)) {
            return ModTranslation.translate(entries, together, modClasses, tiny, side(context), context.mappings(),
                    context::gameClassBytes, n -> api.get(n + ".class"), game125);
        } catch (IOException error) {
            throw context.diagnostics().fatal("bridge125.read", TINY, error.toString());
        }
    }

    /** The 1.2.5 archives' namespace beside the classic mods' classes ({@link Namespace125}). */
    private static Namespace125 namespace(AdapterContext context) {
        try (InputStream tiny = Bundled125.resource(TINY)) {
            Era125Names names = new Era125Names(tiny, side(context), context.mappings(), n -> null, n -> null,
                    Game125.absent("<none>"));
            return Namespace125.of(context, n -> names.intermediary(n) != null);
        } catch (IOException error) {
            throw context.diagnostics().fatal("bridge125.read", TINY, error.toString());
        }
    }

    private static String side(AdapterContext context) {
        return context.environment().side() == Side.CLIENT ? "clientOfficial" : "serverOfficial";
    }

    /** The mods' {@code modsLoaded()}, after which no recipe is added. */
    private static void loaded(AdapterContext context, List<String> mods) {
        start(context, "loaded", mods);
        if (!context.environment().property("bridge125.beta-only", "on").equals("off")) {
            new GameCall(context, "lazuria.mods.bridge125.api.BetaContent").call("closeOff");
        }
    }

    /** Calls {@code Mods.load} or {@code Mods.loaded} of the API on the game class path. */
    private static void start(AdapterContext context, String step, List<String> mods) {
        try {
            Class<?> type = Class.forName("lazuria.mods.bridge125.api."
                    + (step.equals("content") ? "era.Vanilla" : "Mods"), true, context.classPath().gameLoader());
            if (step.equals("content")) {
                type.getMethod("build", List.class, lazuria.api.Registries.class).invoke(null, mods,
                        context.registries());
            } else if (step.equals("load")) {
                type.getMethod(step, List.class, lazuria.api.Registries.class).invoke(null, mods,
                        context.registries());
            } else {
                type.getMethod(step).invoke(null);
            }
        } catch (ReflectiveOperationException error) {
            Throwable cause = error;
            while (cause instanceof java.lang.reflect.InvocationTargetException && cause.getCause() != null) {
                cause = cause.getCause();
            }
            StringBuilder where = new StringBuilder();
            // a static start's error wraps the mod's own: each cause is named, with its first frames
            for (int depth = 0; cause != null && depth < 4; cause = cause.getCause(), depth++) {
                where.append(depth == 0 ? "" : " caused by ").append(cause);
                java.util.Arrays.stream(cause.getStackTrace()).limit(8).forEach(f -> where.append(" at ").append(f));
            }
            throw context.diagnostics().fatal("bridge125.start", String.valueOf(mods), where.toString());
        }
    }
}
