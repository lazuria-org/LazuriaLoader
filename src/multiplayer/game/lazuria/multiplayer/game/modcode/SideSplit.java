package lazuria.multiplayer.game.modcode;

import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.HashSet;
import lazuria.api.AdapterContext;
import lazuria.multiplayer.game.guest.Guest;
import lazuria.multiplayer.game.server.Host;
import lazuria.multiplayer.game.server.HostSettings;
import lazuria.multiplayer.modcode.PlayerTicks;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.mob.player.ClientPlayerEntity;

/** Connects {@link PlayerTicks} to the running host: a guest pass runs each guest in its player context. */
public final class SideSplit {
    private static AdapterContext context;
    // the answer reads the game's archive, and random ticks at the edge ask for it every tick
    private static final ClassValue<Boolean> GAME = new ClassValue<Boolean>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            return game(type.getName().replace('.', '/'));
        }
    };

    private SideSplit() {
    }

    public static void start(AdapterContext adapter) {
        context = adapter;
    }

    /** A mod's class, jar-mods included: one the game's mappings do not name in another namespace. */
    public static boolean modClass(Class<?> type) {
        // A failed list lookup often puts Java's own classes above the mod in the stack.
        if (context == null || type.getClassLoader() == null) {
            return false;
        }
        String name = type.getName().replace('.', '/');
        for (String namespace : context.mappings().namespaces()) {
            if (!namespace.equals(context.mappings().runtimeNamespace())
                    && !context.mappings().unmapClass(namespace, name).equals(name)) {
                return false;
            }
        }
        return !name.startsWith("lazuria/");
    }

    public static void install(HostSettings settings) {
        String field = null;
        java.util.Set<String> worlds = new HashSet<>();
        for (Field f : Minecraft.class.getDeclaredFields()) {
            field = f.getType() == ClientPlayerEntity.class ? f.getName() : field;
            if (net.minecraft.world.World.class.isAssignableFrom(f.getType())
                    || net.minecraft.client.gui.screen.Screen.class.isAssignableFrom(f.getType())) {
                worlds.add(f.getName());
            }
        }
        String once = settings.sideSplitOnce;
        PlayerTicks.replay(settings.sideSplitReplay);
        PlayerTicks.entities(name -> {
            try {
                return net.minecraft.entity.Entity.class.isAssignableFrom(Class.forName(name.replace('/', '.'), false,
                        Minecraft.class.getClassLoader()));
            } catch (ClassNotFoundException | LinkageError error) {
                return false;
            }
        });
        PlayerTicks.install(new PlayerTicks.Guests() {
            @Override
            public void each(Runnable call) {
                Host host = Host.running;
                if (host == null || host.context != null) {
                    return;
                }
                for (Guest g : host.playing()) {
                    host.as(g.player, call);
                }
            }

            @Override
            public void replay(Object mod, Runnable call) {
                Host host = Host.running;
                if (host != null && host.context == null) {
                    GuestReplay.replay(host, mod, call);
                }
            }
        }, Minecraft.class.getName().replace('.', '/'), field, worlds, SideSplit::game,
                new HashSet<>(Arrays.asList(once.isEmpty() ? new String[0] : once.split(","))));
    }

    /**
     * A block whose metadata changes the game's own {@code setBlockMetadata} must tell the world's
     * listeners about: the original marks its blocks one by one ({@code updateClients}), since only
     * those that a client draws differently need it; single-player mods never mark theirs, so a
     * host would never send their state changes (a crank's stage). On a host every mod block is
     * marked; the game's own blocks keep their marks. Returns how many were marked.
     */
    public static int markModBlocks() {
        modBlocks = false;
        int marked = 0;
        boolean[] table = net.minecraft.block.Block.UPDATE_CLIENTS;
        net.minecraft.block.Block[] blocks = net.minecraft.block.Block.BY_ID;
        for (int id = 1; id < blocks.length; id++) {
            net.minecraft.block.Block b = blocks[id];
            if (b == null || game(b.getClass().getName().replace('.', '/'))) {
                continue;
            }
            modBlocks = true;
            for (int slot : new int[] {id, id & 0xFF}) {
                net.minecraft.block.Block owner = slot < blocks.length ? blocks[slot] : null;
                boolean gameSlot = owner != null && game(owner.getClass().getName().replace('.', '/'));
                if (slot < table.length && !table[slot] && !gameSlot) {
                    table[slot] = true;
                    marked++;
                }
            }
        }
        return marked;
    }

    private static boolean modBlocks;

    public static boolean moddedMachines() {
        return modBlocks || lazuria.multiplayer.game.wire.Payloads.mods125();
    }

    /** Whether a mod, not the game, made the block. */
    public static boolean modBlock(net.minecraft.block.Block block) {
        return context == null || !GAME.get(block.getClass());
    }

    private static boolean game(String runtimeName) {
        try {
            return context != null && context.gameClassBytes(runtimeName) != null;
        } catch (UnsupportedOperationException error) {
            return false;
        }
    }
}
