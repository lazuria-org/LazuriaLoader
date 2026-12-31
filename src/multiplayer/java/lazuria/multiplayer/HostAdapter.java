package lazuria.multiplayer;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import lazuria.api.Adapter;
import lazuria.api.AdapterContext;
import lazuria.api.Archive;
import lazuria.api.Claim;
import lazuria.api.ClassTransform;
import lazuria.api.Environment;
import lazuria.api.EventBus;
import lazuria.api.Lifecycle;
import lazuria.api.LoaderException;
import lazuria.api.Severity;
import lazuria.api.Side;
import lazuria.multiplayer.console.ChatCommandScan;
import lazuria.multiplayer.modcode.GameFailure;
import lazuria.multiplayer.modcode.ModInput;
import lazuria.multiplayer.modcode.ModLocalPlayer;
import lazuria.multiplayer.modcode.ModMessages;
import lazuria.multiplayer.modcode.ModPlayerY;
import lazuria.multiplayer.modcode.NetworkWorldTest;
import lazuria.multiplayer.modcode.PlayerOwnFiles;
import lazuria.multiplayer.modcode.PlayerTicks;
import lazuria.multiplayer.modcode.RandomTickEdge;

/**
 * Hosting a client's world for guests, and joining such a host. Off by default: with
 * {@code host.mode=off} and {@code host.join=off} only local world and folder tracking
 * and protection from failing mod ticks remain. {@code host.mode=lan} serves the single-player world the player opens ("play with
 * friends"); {@code host.mode=dedicated} is the same world in a headless client run as a service.
 * {@code host.join=on} lets this client join a host: it asks for the host side channel at login.
 * {@code host.script} and {@code host.trace} (proof hooks) work in any of these, single player included.
 *
 * <p>The game-linked half ({@code game/}) is built against the game and shipped in this archive
 * once per runtime namespace; this class names no game class.
 */
public final class HostAdapter implements Adapter {
    private static HostHooks hooks;
    private static ChatCommandScan chatScan;

    @Override
    public String id() {
        return "hosting";
    }

    @Override
    public int priority() {
        return 300;
    }

    @Override
    public Claim classify(Archive archive, Environment environment) {
        return Claim.none();
    }

    @Override
    public void configure(AdapterContext context) {
        Environment env = context.environment();
        if (env.side() == Side.CLIENT) { // every client's game folder is its --gameDir (rule client.game-dir)
            context.events().on("client.working-directory", 0, e -> e.result(env.gameDir().toFile()));
            context.events().on("world.opened", 0, e -> lazuria.launch.worlds.WorldCopies.opened(new java.io.File(
                    (java.io.File) e.arg(0), (String) e.arg(1))));
        }
        String mode = env.property("host.mode", "off");
        boolean join = env.property("host.join", "off").equals("on");
        boolean proof = !env.property("host.trace", "").isEmpty() || !env.property("host.script", "").isEmpty();
        boolean commands = !mode.equals("off") || env.property("commands.singleplayer", "off").equals("on");
        boolean local = !commands && !join && !proof;
        if (env.side() != Side.CLIENT || local && (!env.gameVersion().equals("b1.7.3")
                || !lazuria.multiplayer.rules.ClickEffects.withMods(context.archives()))) {
            return; // alone and without mods the game runs as it is
        }
        if (!mode.equals("off") && !mode.equals("lan") && !mode.equals("dedicated")) {
            throw context.diagnostics().fatal("host.mode", mode, "host.mode is off, lan or dedicated");
        }
        if (!env.gameVersion().equals("b1.7.3")) {
            throw context.diagnostics().fatal("host.game", env.gameVersion(), "hosting is written for b1.7.3");
        }
        String namespace = context.mappings().runtimeNamespace();
        String names = namespace.equals("intermediary") ? "intermediary" : "clientOfficial";
        context.classPath().add(context.derive("host-game-" + names + ".jar", gameClasses(names)));
        WorldSites.ticks(context);
        if (local) return;
        context.diagnostics().log(Severity.INFO, "host mode " + mode + ", join " + join + ", names " + namespace);
        listen(context, context.events(), join);
        if (env.property("host.render-probe", "off").equals("on")) {
            RenderProbe probe = new RenderProbe(context.diagnostics());
            context.events().on("client.tesselator-begin", 0, e -> probe.begin((Boolean) e.arg(1)));
            context.events().on("client.tesselator-end", 0, e -> probe.end());
        }
        WorldDraw.register(context, mode);
        if (mode.equals("dedicated")) {
            if (lazuria.multiplayer.plugins.PluginRuntime.installed(env.gameDir())) WorldSites.protection(context);
            RandomTickEdge.register(context); // a mod block's random tick waits for the chunks around it
            context.events().on("client.world-prepare", 0, e -> e.result(hooks(context).prepareWorld(e.arg(0))));
            context.events().on("world.light-updates", 0, e -> e.result(hooks(context).lightsBetweenTicks()));
            context.events().on("world.chunk-get", 0,
                    e -> e.result(hooks(context).chunk(e.arg(0), (Integer) e.arg(1), (Integer) e.arg(2))));
            context.events().on("world.can-modify", 0, e -> e.result(hooks(context).spawnProtected(e.arg(0), e.arg(1),
                    (Integer) e.arg(2), (Integer) e.arg(3)) ? Boolean.TRUE : null));
        }
        // a joined guest's replay of a menu's action: mods' "network world?" test answers as in single player
        NetworkWorldTest.register(context);
        ModLocalPlayer.register(context); // a mod entity's "the player" is the real player nearest it
        WorldSites.register(context); // what a mod does in a host's world
        ModPlayerY.register(context); // a mod reads a guest's y at its eyes, as single player's player
        PlayerOwnFiles.register(context); // a player base's file in the world's folder is each guest's own
        lazuria.multiplayer.modcode.ModPackets.register(context); // a Beta mod's own packet is no guest's to send
        ModMessages.register(context); // StationAPI and Glass Networking messages reach guests as from their server
        if (!mode.equals("off") || join) {
            ModInput.register(context); // a mod asks for the keys and the wheel of who acts
        }
        GameFailure.register(context, join); // a joined client whose game fails tells its host why
        if (!mode.equals("off")) {
            sideSplit(context);
            lazuria.multiplayer.modcode.ItemClocks.register(context);
            lazuria.multiplayer.modcode.PlayerCache.register(context);
            lazuria.multiplayer.modcode.PlayerClocks.register(context);
            if (env.property("side-split.replay", "on").equals("on")) {
                replay(context, context.events());
            }
        }
        cancelWhen(context.events(), "client.chat-line", e -> hooks(context).chatLine(e.arg(1)));
        if (commands) {
            chatScan = new ChatCommandScan();
            context.transforms().register("chat-commands", ClassTransform.Phase.OBSERVE, 0, ClassTransform.Scope.ANY,
                    null, (name, bytes) -> {
                        chatScan.add(name, bytes);
                        return null;
                    });
            cancelWhen(context.events(), "client.chat-send", e -> hooks(context).chatSend(e.arg(0), e.arg(1)));
            context.events().on("world.mob-spawns", 0, e -> hooks(context).mobSpawns(e.arg(0)));
        }
        if (!env.property("host.script", "").isEmpty()) {
            cancelWhen(context.events(), "client.mining-stop", e -> hooks(context).holdMining());
        }
    }

    private static void listen(AdapterContext context, EventBus events, boolean join) {
        events.on(Lifecycle.CLIENT_STARTED, 1000, e -> hooks(context).started(context, e.arg(0)));
        events.on(Lifecycle.CLIENT_TICK, 1000, e -> hooks(context).tick(e.arg(0)));
        events.on("client.hud-drawn", 0, e -> hooks(context).overlay());
        events.on("hosting.keeps-world", 0, e -> e.result(hooks(context).keepsWorld(e.arg(0))));
        cancelWhen(events, "client.screen-open", e -> hooks(context).screen(e.arg(0), e.arg(1)));
        cancelWhen(events, "net.ride-received", e -> hooks(context).rideReceived(e.arg(0)));
        cancelWhen(events, "net.slot-received", e -> hooks(context).slotReceived(e.arg(0), e.arg(1)));
        cancelWhen(events, "client.world-set", e -> hooks(context).worldSet(e.arg(0), e.arg(1), e.arg(2), e.arg(3)));
        cancelWhen(events, "world.saving", e -> hooks(context).saving(e.arg(0)));
        events.on("world.tick-entity", 0, e -> { // rule vehicles.rider-tick
            if (hooks(context).skipsEntityTick(e.arg(0), e.arg(1))) {
                e.result(Boolean.TRUE);
            }
        });
        events.on("world.explosion-blocks", 0, e -> e.result(hooks(context).explosionBlocks(e.arg(0), e.arg(2))));
        events.on("world.saved", 0, e -> hooks(context).saved(e.arg(0)));
        events.on("world.chunk-saved", 100, e -> hooks(context).chunkSaved(e.arg(1)));
        cancelWhen(events, "hosting.payload-send", e -> hooks(context).payloadSend(null, 0, 0,
                (String) e.arg(0), (byte[]) e.arg(1)));
        events.on("hosting.payload-near", 0, e -> e.result(hooks(context).payloadSend(e.arg(0), (Integer) e.arg(1),
                (Integer) e.arg(2), (String) e.arg(3), (byte[]) e.arg(4))));
        cancelWhen(events, "hosting.as-guest", e -> hooks(context).asGuest(e.arg(0), (Runnable) e.arg(1)));
        events.on("world.entity-event", 0, e -> hooks(context).entityEvent(e.arg(0), e.arg(1), (Byte) e.arg(2)));
        events.on("world.block-event-end", 1, e -> hooks(context).blockEvent(e.arg(0), (Integer) e.arg(1),
                (Integer) e.arg(2), (Integer) e.arg(3), (Integer) e.arg(4), (Integer) e.arg(5)));
        events.on("world.sound", 0, e -> {
            if (hooks(context).sound(e.arg(0), (Double) e.arg(1), (Double) e.arg(2), (Double) e.arg(3), e.arg(4),
                    (Float) e.arg(5), (Float) e.arg(6))) {
                e.result(Boolean.TRUE);
            }
        });
        events.on("client.player-tick", 0, e -> hooks(context).ownTick(e.arg(0), true));
        events.on("client.player-tells", 0, e -> hooks(context).ownTick(e.arg(0), false));
        events.on("world.display-tick", 0, e -> hooks(context).displayTicks(true));
        events.on("world.display-tick-end", 0, e -> hooks(context).displayTicks(false));
        events.on("world.block-event", 1, e -> hooks(context).predicting(true));
        events.on("world.block-event-end", 0, e -> hooks(context).predicting(false));
        for (String action : new String[] {"mining-start", "break", "use-block", "use-item"}) {
            events.on("client.predict." + action, 0, e -> hooks(context).predicting(true));
            events.on("client.predict." + action + "-end", 0, e -> hooks(context).predicting(false));
        }
        if (join) {
            JoinTransport.register(context);
            for (String change : new String[] {"guest.set-block", "guest.set-metadata", "guest.set-block-metadata"}) {
                events.on(change, 0, e -> {
                    if (hooks(context).localBlockChange(e.arg(0), (Integer) e.arg(1), (Integer) e.arg(2),
                            (Integer) e.arg(3))) {
                        e.result(Boolean.TRUE);
                    }
                });
            }
            cancelWhen(events, "guest.screen-pressed", e -> hooks(context).screenInput(e.arg(0), 0, (Integer) e.arg(1),
                    (Integer) e.arg(2), (Integer) e.arg(3)));
            cancelWhen(events, "guest.screen-released", e -> hooks(context).screenInput(e.arg(0), 1, (Integer) e.arg(1),
                    (Integer) e.arg(2), (Integer) e.arg(3)));
            cancelWhen(events, "guest.screen-key", e -> hooks(context).screenInput(e.arg(0), 2, (Character) e.arg(1),
                    (Integer) e.arg(2), 0));
            cancelWhen(events, "guest.screen-removed", e -> hooks(context).screenRemoved(e.arg(0)));
            events.on("guest.force-entity", 0, e -> hooks(context).forcing(e.arg(1)));
            events.on("guest.force-entity-end", 0, e -> hooks(context).forcing(null));
            cancelWhen(events, "guest.add-entity", e -> hooks(context).localSpawn(e.arg(0), e.arg(1)));
            for (String packet : new String[] {"guest.block-packet", "guest.blocks-packet"}) {
                events.on(packet, 0, e -> hooks(context).blockPacket(true));
                events.on(packet + "-end", 0, e -> hooks(context).blockPacket(false));
            }
            events.on("guest.set-block-entity", 0, e -> {
                if (hooks(context).blockEntitySet(e.arg(0), (Integer) e.arg(1), (Integer) e.arg(2), (Integer) e.arg(3),
                        e.arg(4))) {
                    e.result(Boolean.TRUE);
                }
            });
            events.on("net.login-request", 10, e -> hooks(context).loginRequest(e.arg(0)));
            cancelWhen(events, "net.add-player", e -> hooks(context).addPlayer(e.arg(0), e.arg(1)));
        }
    }

    /** Per-tick mod hooks for every player ({@link PlayerTicks}): the loader's in-game tick call site. */
    private static void sideSplit(AdapterContext context) {
        context.transforms().register("tick-hooks", ClassTransform.Phase.PATCH, 0, ClassTransform.Scope.ANY,
                java.util.Collections.singleton("ModLoader"), (name, bytes) -> PlayerTicks.rewrite(bytes, true));
    }

    /** A guest's replay of a mixed tick hook: the world keeps none of its writes (see {@code GuestReplay}). */
    private static void replay(AdapterContext context, EventBus events) {
        for (String write : new String[] {"set-block", "set-metadata", "set-block-metadata", "set-block-entity",
            "remove-block-entity", "schedule-tick", "block-event", "particle"}) {
            events.on("replay." + write, 0, e -> {
                if (hooks(context).replayMuted()) {
                    e.result(Boolean.TRUE);
                }
            });
        }
        events.on("replay.add-entity", 0, e -> {
            if (hooks(context).replaySpawn(e.arg(1))) {
                e.result(Boolean.TRUE);
            }
        });
        events.on("replay.entity-remove", 0, e -> {
            if (hooks(context).replayRemove(e.arg(0))) {
                e.result(Boolean.TRUE);
            }
        });
        events.on("replay.step", 0, e -> hooks(context).replayStep(e.arg(0), true));
        events.on("replay.step-end", 0, e -> hooks(context).replayStep(e.arg(0), false));
        events.on("replay.collide", 0, e -> hooks(context).replayCollide(e.arg(0), true));
        events.on("replay.collide-end", 0, e -> hooks(context).replayCollide(e.arg(0), false));
        events.on("replay.entity-sound", 0, e -> {
            if (hooks(context).replaySound(e.arg(1), e.arg(2), (Float) e.arg(3), (Float) e.arg(4))) {
                e.result(Boolean.TRUE);
            }
        });
    }

    /** The chat command scan, or {@code null} when the host's commands are off. */
    public static ChatCommandScan chatScan() {
        return chatScan;
    }

    /** The game-linked classes for the runtime namespace, from the nested archive the build wrote. */
    private static SortedMap<String, byte[]> gameClasses(String namespace) {
        String name = "lazuria/host/game-" + namespace + ".jar";
        SortedMap<String, byte[]> entries = new TreeMap<>();
        try (InputStream raw = HostAdapter.class.getClassLoader().getResourceAsStream(name)) {
            if (raw == null) {
                throw new LoaderException("host.names", "no host classes for the runtime names " + namespace, null);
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
            throw new LoaderException("host.archive", error.toString(), error);
        }
        return entries;
    }

    private static synchronized HostHooks hooks(AdapterContext context) {
        if (hooks == null) {
            try {
                hooks = (HostHooks) Class.forName("lazuria.multiplayer.game.server.HostBridge", true,
                        context.classPath().gameLoader()).newInstance();
            } catch (ReflectiveOperationException error) {
                throw new LoaderException("host.bridge", error.toString(), error);
            }
        }
        return hooks;
    }

    /** A hook site whose original code is skipped when the host's answer is true. */
    private static void cancelWhen(EventBus events, String id, java.util.function.Predicate<lazuria.api.Event> skip) {
        events.on(id, 0, e -> {
            if (skip.test(e)) {
                e.result(Boolean.TRUE);
            }
        });
    }
}
