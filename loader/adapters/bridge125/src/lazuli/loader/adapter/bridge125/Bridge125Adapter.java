package lazuli.loader.adapter.bridge125;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import lazuli.loader.adapter.modloader.ModArchives;
import lazuli.loader.spi.Adapter;
import lazuli.loader.spi.AdapterContext;
import lazuli.loader.spi.Archive;
import lazuli.loader.spi.Claim;
import lazuli.loader.spi.ClassTransform;
import lazuli.loader.spi.Environment;
import lazuli.loader.spi.Lifecycle;
import lazuli.loader.spi.LoaderException;
import lazuli.loader.spi.Severity;
import lazuli.loader.spi.Side;

/**
 * Minecraft 1.2.5 ModLoader mods on Beta 1.7.3 ({@code loader/docs/BRIDGE_125.md}). It claims a
 * {@code mods/} archive whose root {@code mod_*} class has the 1.2.5 {@code BaseMod} shape, checks
 * and translates it into runtime names ({@link ModTranslation}), puts the result on the class path,
 * and starts the mods at {@code mod.init} through the relocated ModLoader API it ships. A reference
 * the bridge cannot satisfy stops the boot before any game class loads.
 */
public final class Bridge125Adapter implements Adapter {
    /** The 1.2.5 Calamus gen2 file the build packs into the loader archive. */
    static final String TINY = "lazuli/bridge125/calamus-1.2.5.tiny";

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
        SortedMap<String, byte[]> api = nested("lazuli/bridge125/game-" + runtime + ".jar");
        List<String> mods = new ArrayList<>();
        Game125 game125 = Game125.locate(context.environment());
        SortedMap<String, byte[]> era = new TreeMap<>();
        java.util.SortedSet<String> content = new java.util.TreeSet<>();
        List<String> fields = new ArrayList<>();
        int refused = 0;
        java.util.Map<String, byte[]> together = new java.util.HashMap<>();
        for (Archive archive : context.claimed()) {
            for (String entry : archive.entries()) {
                if (entry.endsWith(".class") && !together.containsKey(entry.substring(0, entry.length() - 6))) {
                    together.put(entry.substring(0, entry.length() - 6), read(context, archive, entry));
                }
            }
        }
        for (Archive archive : context.claimed()) {
            ModTranslation.Result result = translate(context, archive, api, together, game125);
            for (String problem : result.problems) {
                String[] p = problem.split("\t", 3);
                context.diagnostics().report(Severity.ERROR, p[0], archive.fileName() + "!" + p[1], p[2]);
            }
            refused += result.problems.isEmpty() ? 0 : 1;
            if (result.problems.isEmpty()) {
                context.classPath().add(context.derive(archive.fileName() + "@1.2.5>" + runtime, result.entries,
                        archive));
                mods.addAll(result.modClasses);
                era.putAll(result.game125);
                content.addAll(result.content);
                fields.addAll(result.fields);
                context.diagnostics().log(Severity.INFO, "translated " + archive.fileName() + " " + result.modClasses);
            }
        }
        if (refused > 0) {
            throw context.diagnostics().fatal("bridge125.refused", refused + " archive(s)",
                    "1.2.5 mods use what Beta 1.7.3 or the bridge does not have; see the bridge125.* findings");
        }
        context.classPath().add(context.derive("bridge-1.2.5-api-" + runtime + ".jar", api));
        if (!era.isEmpty()) {
            era.putAll(game125.resources());
            context.classPath().add(context.derive("minecraft-1.2.5@translated>" + runtime, era));
            context.diagnostics().log(Severity.INFO, "translated " + era.size() + " entries out of the player's"
                    + " 1.2.5 JAR, " + content.size() + " constant(s)");
        }
        StackTags tags = new StackTags(context.mappings());
        context.transforms().register("item-stack-tags", ClassTransform.Phase.PATCH, 0, ClassTransform.Scope.GAME,
                java.util.Collections.singleton(tags.target()), tags);
        BlockModels models = new BlockModels(context.mappings());
        context.transforms().register("block-models", ClassTransform.Phase.PATCH, 0, ClassTransform.Scope.GAME,
                java.util.Collections.singleton(models.target()), models);
        TextureSites textures = new TextureSites(context.mappings());
        context.transforms().register("forge-texture-files", ClassTransform.Phase.PATCH, 0, ClassTransform.Scope.GAME,
                textures.targets(), textures);
        ForgeSites forge = new ForgeSites(context.mappings());
        context.transforms().register("forge-hook-sites", ClassTransform.Phase.PATCH, 0, ClassTransform.Scope.GAME,
                forge.targets(), forge);
        CallSites calls = new CallSites(context.mappings());
        context.transforms().register("forge-call-sites", ClassTransform.Phase.PATCH, 0, ClassTransform.Scope.GAME,
                calls.targets(), calls);
        ItemModelSites itemModels = new ItemModelSites(context.mappings());
        context.transforms().register("forge-item-renderers", ClassTransform.Phase.PATCH, 0, ClassTransform.Scope.GAME,
                itemModels.targets(), itemModels);
        SolidSites solid = new SolidSites(context.mappings());
        context.transforms().register("forge-solid-sites", ClassTransform.Phase.PATCH, 0, ClassTransform.Scope.GAME,
                solid.targets(), solid);
        ExplosionSites explosions = new ExplosionSites(context.mappings());
        context.transforms().register("forge-explosion-sites", ClassTransform.Phase.PATCH, 0,
                ClassTransform.Scope.GAME, explosions.targets(), explosions);
        RenderSites render = new RenderSites(context.mappings());
        context.transforms().register("forge-render-sites", ClassTransform.Phase.PATCH, 0, ClassTransform.Scope.GAME,
                render.targets(), render);
        LightSites lights = new LightSites(context.mappings());
        context.transforms().register("forge-light-sites", ClassTransform.Phase.PATCH, 0, ClassTransform.Scope.GAME,
                lights.targets(), lights);
        HandlerSites handlers = new HandlerSites(context.mappings());
        context.transforms().register("forge-handler-sites", ClassTransform.Phase.PATCH, 0, ClassTransform.Scope.GAME,
                handlers.targets(), handlers);
        PlacementSites placement = new PlacementSites(context.mappings());
        context.transforms().register("forge-placement-sites", ClassTransform.Phase.PATCH, 0,
                ClassTransform.Scope.GAME, placement.targets(), placement);
        FurnaceSites furnace = new FurnaceSites(context.mappings());
        context.transforms().register("forge-furnace-sites", ClassTransform.Phase.PATCH, 0,
                ClassTransform.Scope.GAME, furnace.targets(), furnace);
        MobSites mobs = new MobSites(context.mappings());
        context.transforms().register("mob-health-sites", ClassTransform.Phase.PATCH, 0, ClassTransform.Scope.GAME,
                mobs.targets(), mobs);
        List<String> holders = new ArrayList<>(content);
        context.events().on(Lifecycle.INIT, 0, e -> {
            new GameCall(context, "lazuli.loader.adapter.bridge125.api.fml.common.PrivateFields").call("table", fields);
            start(context, "content", holders);
            start(context, "load", mods);
        });
        GameCall callbacks = new GameCall(context, "lazuli.loader.adapter.bridge125.api.Callbacks");
        context.events().on(Lifecycle.POST_INIT, 0, e -> {
            start(context, "loaded", mods);
            callbacks.call("textures");
        });
        context.events().on(Lifecycle.CLIENT_TICK, 0, e -> callbacks.call("tick", e.arg(0)));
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
        GameCall events = new GameCall(context, "lazuli.loader.adapter.bridge125.api.era.ForgeEvents");
        context.events().on("client.world-set", 0, e -> events.call("worldSet", e.arg(1)));
        context.events().on("world.saved", 0, e -> events.call("worldSaved", e.arg(0)));
        context.events().on("world.chunk-loaded", 0, e -> events.call("chunkLoaded", e.arg(0)));
        // a Lazuli host's custom payloads and connections (api/Channels, HOST_CONTRACT.md "Custom payloads")
        GameCall channels = new GameCall(context, "lazuli.loader.adapter.bridge125.api.Channels");
        context.events().on("hosting.payload", 0, e -> channels.call("received", e.arg(0), e.arg(1), e.arg(2), e.arg(3)));
        context.events().on("hosting.description", 0, e -> e.result(channels.call("description", e.arg(0))));
        context.events().on("hosting.connected", 0, e -> channels.call("connected", e.arg(0), e.arg(1)));
        context.events().on("hosting.disconnected", 0, e -> channels.call("disconnected", e.arg(0), e.arg(1),
                e.arg(2)));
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
            SortedMap<String, byte[]> api, java.util.Map<String, byte[]> together, Game125 game125) {
        try (InputStream tiny = resource(TINY)) {
            SortedMap<String, byte[]> entries = new TreeMap<>();
            for (String entry : archive.entries()) {
                entries.put(entry, archive.read(entry));
            }
            String side = context.environment().side() == Side.CLIENT ? "clientOfficial" : "serverOfficial";
            return ModTranslation.translate(entries, together, modClasses(archive), tiny, side, context.mappings(),
                    context::gameClassBytes, n -> api.get(n + ".class"), game125);
        } catch (IOException error) {
            throw context.diagnostics().fatal("bridge125.read", archive.fileName(), error.toString());
        }
    }

    /** Calls {@code Mods.load} or {@code Mods.loaded} of the API on the game class path. */
    private static void start(AdapterContext context, String step, List<String> mods) {
        try {
            Class<?> type = Class.forName("lazuli.loader.adapter.bridge125.api."
                    + (step.equals("content") ? "era.Vanilla" : "Mods"), true, context.classPath().gameLoader());
            if (step.equals("content")) {
                type.getMethod("build", List.class, lazuli.loader.spi.Registries.class).invoke(null, mods,
                        context.registries());
            } else if (step.equals("load")) {
                type.getMethod(step, List.class, lazuli.loader.spi.Registries.class).invoke(null, mods,
                        context.registries());
            } else {
                type.getMethod(step).invoke(null);
            }
        } catch (ReflectiveOperationException error) {
            Throwable cause = error;
            while (cause instanceof java.lang.reflect.InvocationTargetException && cause.getCause() != null) {
                cause = cause.getCause();
            }
            StringBuilder where = new StringBuilder(cause.toString());
            for (StackTraceElement frame : java.util.Arrays.copyOf(cause.getStackTrace(), Math.min(8,
                    cause.getStackTrace().length))) {
                where.append(" at ").append(frame);
            }
            throw context.diagnostics().fatal("bridge125.start", String.valueOf(mods), where.toString());
        }
    }

    private static InputStream resource(String name) throws IOException {
        InputStream in = Bridge125Adapter.class.getClassLoader().getResourceAsStream(name);
        if (in == null) {
            throw new IOException("the loader archive has no " + name);
        }
        return in;
    }

    /** The entries of an archive nested in the loader archive. */
    private static SortedMap<String, byte[]> nested(String name) {
        SortedMap<String, byte[]> entries = new TreeMap<>();
        try (ZipInputStream zip = new ZipInputStream(resource(name))) {
            for (ZipEntry entry; (entry = zip.getNextEntry()) != null;) {
                ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                byte[] buffer = new byte[8192];
                for (int n; (n = zip.read(buffer)) > 0;) {
                    bytes.write(buffer, 0, n);
                }
                entries.put(entry.getName(), bytes.toByteArray());
            }
        } catch (IOException error) {
            throw new LoaderException("bridge125.archive", error.toString(), error);
        }
        return entries;
    }
}
