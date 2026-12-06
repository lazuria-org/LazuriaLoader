package lazuli.loader.adapter.modloader.server;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import lazuli.loader.adapter.modloader.ModArchives;
import lazuli.loader.spi.Adapter;
import lazuli.loader.spi.AdapterContext;
import lazuli.loader.spi.Archive;
import lazuli.loader.spi.Claim;
import lazuli.loader.spi.Environment;
import lazuli.loader.spi.EventBus;
import lazuli.loader.spi.Lifecycle;
import lazuli.loader.spi.LoaderException;
import lazuli.loader.spi.Registries;
import lazuli.loader.spi.Side;

/**
 * ModLoader and ModLoaderMP mods on the server: archives in {@code mods/} with a {@code mod_*}
 * class at their root, plus {@code mod_*} classes jar-mods carry. Their classes are remapped from
 * official names and run against this adapter's own ModLoader API; ModLoader's base-class edits
 * are the hook sites it listens to. This class names no game class: it loads while the core boots,
 * before the game's classes may load.
 */
public final class ServerAdapter implements Adapter {
    private static AdapterContext context;
    private static SiteHandler handler;
    private static Object server;

    @Override
    public String id() {
        return "modloader";
    }

    @Override
    public int priority() {
        return 200;
    }

    @Override
    public Claim classify(Archive archive, Environment environment) {
        boolean server = environment.side() == Side.SERVER && environment.gameVersion().equals("b1.7.3");
        return server && archive.origin() == Archive.Origin.MODS && !ModArchives.modClasses(archive).isEmpty()
                ? Claim.own("modloader-mod") : Claim.none();
    }

    @Override
    public void configure(AdapterContext ctx) {
        if (ctx.environment().side() != Side.SERVER || !ctx.environment().gameVersion().equals("b1.7.3")) {
            return;
        }
        if (ModArchives.originalModLoader(ctx.archives())) {
            ctx.diagnostics().report(lazuli.loader.spi.Severity.INFO, "modloader.pass-through", "jarmods",
                    "a jar-mod carries the player's own ModLoader; its API runs instead of this adapter's");
            ModArchives.passThrough(ctx, new ArrayList<>(ctx.claimed()));
            return;
        }
        Set<String> classes = new LinkedHashSet<>();
        for (Archive archive : ctx.claimed()) {
            classes.addAll(ModArchives.modClasses(archive));
        }
        for (Archive archive : ctx.archives()) {
            if (archive.origin() == Archive.Origin.JARMODS) {
                classes.addAll(ModArchives.modClasses(archive));
            }
        }
        String emulate = ctx.environment().property("modloader.emulate", "auto");
        if (emulate.equals("off") || (classes.isEmpty() && !emulate.equals("on"))) {
            return;
        }
        context = ctx;
        try {
            for (Archive archive : ctx.claimed()) {
                ctx.classPath().add(ctx.mappings().remap(archive, "official"));
            }
        } catch (IOException error) {
            throw ctx.diagnostics().fatal("modloader.remap", "mods", error.toString());
        }
        List<String> order = new ArrayList<>(classes);
        ctx.diagnostics().log(lazuli.loader.spi.Severity.INFO, "mod classes in load order: " + order);
        listen(ctx.events(), order);
    }

    private static void listen(EventBus events, List<String> order) {
        events.on(Lifecycle.PRE_INIT, 0, e -> {
            server = e.arg(0);
            handler().prepare(context, context.environment().gameDir().toFile(), order);
            handler().begin(server);
        });
        events.on(Lifecycle.INIT, 0, e -> handler().load());
        events.on(Lifecycle.POST_INIT, 0, e -> handler().finish());
        events.on(Lifecycle.SERVER_TICK, 0, e -> handler().tick(e.arg(0)));
        events.on("worldgen.chunk-populate", 0, e -> handler().populate(e.arg(0), e.arg(1), (Integer) e.arg(2),
                (Integer) e.arg(3)));
        events.on("player.login", 0, e -> handler().login(e.arg(0)));
        events.on("entity.tracked", 0, e -> handler().tracked(e.arg(0), e.arg(1)));
        events.on("entity.spawn-packet", 0, e -> e.result(handler().spawnPacket(e.arg(0))));
        events.on("item.fuel", 0, e -> e.result(handler().fuel(e.arg(0), (Integer) e.arg(1))));
        events.on("item.smelted", 0, e -> handler().smelted(e.arg(0), e.arg(1)));
        events.on("item.crafted", 0, e -> handler().crafted(e.arg(0), e.arg(1)));
        events.on("player.command", 0, e -> {
            if (handler().command(e.arg(2), e.arg(3))) {
                e.result(Boolean.TRUE);
            }
        });
        if (!context.environment().property("modloader.quirk.time-set", "on").equals("off")) {
            events.on("command.time-change", 0, e -> {
                handler().setTime(e.arg(0), (Long) e.arg(1));
                e.result(Boolean.TRUE);
            });
        }
    }

    private static synchronized SiteHandler handler() {
        if (handler == null) {
            try {
                handler = (SiteHandler) Class.forName("LazuliModLoaderHooks", true, ServerAdapter.class.getClassLoader())
                        .newInstance();
            } catch (ReflectiveOperationException error) {
                throw new LoaderException("modloader.bridge", error.toString(), error);
            }
        }
        return handler;
    }

    static AdapterContext context() {
        return context;
    }

    /** The running server; typed by the callers, so loading this class loads no game class. */
    static Object server() {
        return server;
    }

    /** The game registration alone, through the generated accessors (an id the facade already holds). */
    static void gameRegister(Registries.Kind kind, String key, int id, Object handle) {
        try {
            Class<?> access = Class.forName("lazuli.loader.hooks.b173.Access", true, ServerAdapter.class.getClassLoader());
            if (kind == Registries.Kind.ENTITY) {
                access.getMethod("registry_entity", Class.class, String.class, int.class).invoke(null, handle, key, id);
            } else if (kind == Registries.Kind.TILE_ENTITY) {
                access.getMethod("registry_tile_entity", Class.class, String.class).invoke(null, handle, key);
            }
        } catch (ReflectiveOperationException error) {
            throw new LoaderException("modloader.register", kind + " " + key, error);
        }
    }
}
