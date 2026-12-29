package lazuria.multiplayer.game.modcode;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import lazuria.multiplayer.game.guest.Guest;
import lazuria.multiplayer.game.guest.GuestPlayer;
import lazuria.multiplayer.game.menus.Stacks;
import lazuria.multiplayer.game.server.Host;
import lazuria.multiplayer.game.wire.SyncPacket;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

/**
 * A guest's replay of a mod's tick hook with the world muted. Some hooks mix the local player's
 * effects with world work in one method (a fall out of a dimension, air on another planet, items
 * given on arrival): single player runs them for its one player, and running them again for a guest
 * as they are would do the world work twice. So after the hook's own run, each guest gets a replay
 * with the player context on it, in a sandbox:
 * <ul>
 * <li>the host's worlds keep nothing the replay writes (blocks, block entities, scheduled ticks,
 * block events, spawns, removals, particles); a spawn is kept when the new entity is the replayed
 * player's own (it holds that player, rides it or carries it: a parachute, a mount), and a travel's
 * world work (the portal a teleporter builds) is kept once the player left its world;
 * <li>the world's random numbers are the guest's own (the world's sequence is untouched);
 * <li>the replay's sounds go to that guest only;
 * <li>the mod's own fields (and the static fields of its other classes the hook writes) are that
 * guest's: the values its last replay left, the host's restored after, so a flag or a timer the hook
 * keeps for "the local player" is per player;
 * <li>what the replay does to the player is kept, unless it changed the inventory in a replay whose
 * world work was discarded: the inventory goes back (an item that came from, or went to, a world
 * that did not change would be made or lost);
 * <li>on a host that draws, the replay draws nothing (colour and depth writes off).
 * </ul>
 * A replay that throws turns that mod's replay off, reported once; the game goes on.
 */
public final class GuestReplay {
    /** The replayed guest's player, while a replay runs. */
    private static GuestPlayer player;
    private static World start;
    private static int discarded;
    private static Random[] step;
    private static final Set<Object> OWNED = Collections.newSetFromMap(new IdentityHashMap<Object, Boolean>());
    private static final Set<Class<?>> OFF = new HashSet<>();
    // A mod field can be the player itself. A weak key in a static map would still keep that player alive.
    private final Map<Object, Object[]> states = new IdentityHashMap<>();
    private Random random;
    private boolean collided;

    /** Each playing guest's replay of {@code call}, a run of {@code mod}'s tick hook. */
    static void replay(Host host, Object mod, Runnable call) {
        if (player != null || OFF.contains(mod.getClass())) {
            return;
        }
        Field[] fields = ModState.fields(mod.getClass());
        Object[] hosts = ModState.read(mod, fields);
        boolean draws = !host.settings.dedicated();
        for (Guest g : host.playing()) {
            GuestPlayer p = g.player;
            Object[] own = p.replay.states.get(mod);
            ModState.write(mod, fields, own != null ? own : hosts);
            try {
                sandboxed(host, p, call, draws);
                p.replay.states.put(mod, ModState.read(mod, fields));
            } catch (RuntimeException | LinkageError | StackOverflowError error) {
                OFF.add(mod.getClass());
                host.log("replay of " + mod.getClass().getName() + "'s tick hook turned off: " + cause(error));
                return;
            } finally {
                ModState.write(mod, fields, hosts);
            }
        }
    }

    /**
     * The player class's own living update for a guest (where player bases of mods keep a player's
     * effects: air on another planet, an accessory's effect), which the host otherwise leaves to the
     * guest's client: replayed with the world muted, each replayed mod's fields set to this guest's,
     * and the player's place (the client's) put back afterwards. Its motion and its ground are kept, as the
     * official server's player keeps those of its own update (its next move's checks read them); {@code moved} runs where the update moved it (a hit with it falling hits harder; rule
     * {@code guest.server-player}). Its falls are the client's: the update starts with no fall distance.
     */
    public static boolean living(Host host, GuestPlayer p, Runnable update, Runnable moved) {
        if (player != null || !host.settings.sideSplitReplay) {
            return false;
        }
        List<Object[]> swapped = new ArrayList<>();
        for (Map.Entry<Object, Object[]> e : p.replay.states.entrySet()) {
            Object[] own = e.getValue();
            if (own != null) {
                Field[] fields = ModState.fields(e.getKey().getClass());
                swapped.add(new Object[] {e.getKey(), ModState.read(e.getKey(), fields)});
                ModState.write(e.getKey(), fields, own);
            }
        }
        World from = p.world;
        double[] at = {p.x, p.y, p.z, p.prevX, p.prevY, p.prevZ};
        float[] look = {p.yaw, p.pitch, p.lastYaw, p.lastPitch, p.fallDistance, p.portalTime, p.lastPortalTime};
        int cooldown = p.portalCooldown;
        p.fallDistance = 0.0f;
        p.replay.collided = false;
        try {
            sandboxed(host, p, update, !host.settings.dedicated());
        } catch (RuntimeException error) {
            if (!livingLogged) {
                livingLogged = true;
                host.log("a guest living update failed (logged once): " + cause(error));
            }
        } finally {
            // what the official server's player touches after its living update moved it (rule guest.server-player)
            try {
                moved.run();
            } finally {
                for (Object[] s : swapped) {
                    Field[] fields = ModState.fields(s[0].getClass());
                    p.replay.states.put(s[0], ModState.read(s[0], fields));
                    ModState.write(s[0], fields, (Object[]) s[1]);
                }
                // A player base may have travelled. The client's last move belongs to its old world.
                if (p.world == from) {
                    p.setPosition(at[0], at[1], at[2]);
                    p.prevX = at[3];
                    p.prevY = at[4];
                    p.prevZ = at[5];
                    p.yaw = look[0];
                    p.pitch = look[1];
                    p.lastYaw = look[2];
                    p.lastPitch = look[3];
                    p.fallDistance = look[4];
                    p.portalTime = look[5];
                    p.lastPortalTime = look[6];
                    p.portalCooldown = cooldown;
                }
            }
        }
        return true;
    }

    private static boolean livingLogged;

    private static void sandboxed(Host host, GuestPlayer p, Runnable call, boolean draws) {
        World world = p.world;
        Random random = world.random;
        ItemStack[][] before = {Stacks.copy(p.inventory.items), Stacks.copy(p.inventory.armor)};
        Map<ItemEntity, Integer> near = items(world, p);
        player = p;
        start = world;
        discarded = 0;
        step = new Random[] {random, null};
        if (p.replay.random == null) {
            p.replay.random = new Random(world.getSeed() ^ p.name.hashCode());
        }
        world.random = p.replay.random;
        ReplayMask.mask(draws, false);
        lazuria.multiplayer.modcode.GainedStats gained = p.guest == null || p.guest.stats == null ? null : p.guest.stats.gained;
        if (gained != null) {
            gained.begin();
        }
        try {
            host.as(p, call);
        } finally {
            ReplayMask.mask(draws, true);
            world.random = random;
            player = null;
            step = null;
            start = null;
            OWNED.clear();
            // a pickup is the host's own work: the item left the world, so it is never undone
            boolean undone = discarded > 0 && near.entrySet().stream().noneMatch(e -> e.getKey().removed || e.getKey().item == null
                    || e.getKey().item.size < e.getValue()) && (!Stacks.same(before[0], p.inventory.items) || !Stacks.same(before[1], p.inventory.armor));
            if (gained != null) {
                gained.end(!undone); // what a gift came with is not gained before the gift is kept
            }
            if (undone) {
                Stacks.restore(before[0], p.inventory.items);
                Stacks.restore(before[1], p.inventory.armor);
                host.log("replay for " + p.name + ": inventory change undone (its world work was discarded)");
            }
        }
    }

    /**
     * The replayed player steps on a block (farmland it tramples): the step is the world's own work, with
     * the world's random, kept, as the official server's player's (rule {@code guest.server-player}).
     */
    public static void stepKept(Object entity, boolean on) {
        if (on && player != null && entity == player && player.world == start && step[1] == null) {
            step[1] = start.random;
            start.random = step[0];
        } else if (!on && entity == player && step != null && step[1] != null) {
            start.random = step[1];
            step[1] = null;
        }
    }

    /**
     * The replayed player touches an entity (an item or an arrow it picks up, a slime): the touch is the
     * world's own work, kept in the official player's order, and the touch after the replay is not run
     * (rule {@code items.pickup-once}).
     */
    public static void collideKept(Object entity, boolean on) {
        if (on && player != null && entity == player) {
            player.replay.collided = true;
        }
        stepKept(entity, on);
    }

    /** Whether {@code p}'s last replay touched the entities around it itself. */
    public static boolean collided(GuestPlayer p) {
        return p.replay.collided;
    }

    /** True when the world must not keep a write: a replay runs and its player is still in its world. */
    public static boolean muted() {
        if (player == null || player.world != start || player.health <= 0 || step[1] != null) {
            return false;
        }
        discarded++;
        return true;
    }

    /** A spawn during a replay: kept when the entity is the player or the player's own. */
    public static boolean spawnMuted(Object entity) {
        if (player == null || entity == player || player.world != start || player.health <= 0 || step[1] != null) {
            return false;
        }
        if (owned(entity)) {
            OWNED.add(entity);
            return false;
        }
        discarded++;
        return true;
    }

    /** A removal during a replay: kept for the player and for what the replay itself spawned. */
    public static boolean removeMuted(Object entity) {
        // an item whose stack the replay's player took is a pickup, the host's own: its removal stays
        return entity != player && !OWNED.contains(entity) && !(entity instanceof ItemEntity
                && (((ItemEntity) entity).item == null || ((ItemEntity) entity).item.size <= 0)) && muted();
    }

    /**
     * A pickup during a replay that the replay discards (an arrow, whose removal is muted): its collect
     * is not sent, the pickup after the replay sends it, once (rule items.pickup-once).
     */
    public static boolean pickupMuted(Object entity) {
        return player != null && player.world == start && player.health > 0 && !OWNED.contains(entity)
                && !(entity instanceof ItemEntity) && step[1] == null;
    }

    /**
     * A hit from an entity on the replayed player (a slime it touches): the replay's touch is not taken,
     * the touch after the replay hits once, as the official player's one touch (rule items.pickup-once).
     */
    public static boolean hitMuted(GuestPlayer p, Object attacker) {
        return attacker != null && player == p && step[1] == null;
    }

    /** A sound during a replay: played for the replayed guest only. */
    public static boolean sound(String name, double x, double y, double z, float volume, float pitch) {
        if (player == null) {
            return false;
        }
        if (name != null) {
            player.guest.send(SyncPacket.sound(name, x, y, z, volume, pitch));
        }
        return true;
    }

    public static boolean entitySound(Object entity, String name, float volume, float pitch) {
        if (player == null || !(entity instanceof Entity)) {
            return false;
        }
        Entity e = (Entity) entity;
        return sound(name, e.x, e.y - e.eyeHeight, e.z, volume, pitch);
    }

    /** Whether an entity belongs to the replayed player: it rides or carries it, or one of its fields holds it. */
    private static boolean owned(Object entity) {
        if (!(entity instanceof Entity)) {
            return false;
        }
        Entity e = (Entity) entity;
        if (e.rider == player || e.vehicle == player) {
            return true;
        }
        for (Class<?> c = e.getClass(); c != null && c != Entity.class; c = c.getSuperclass()) {
            for (Field f : c.getDeclaredFields()) {
                if (Modifier.isStatic(f.getModifiers()) || f.getType().isPrimitive()
                        || !f.getType().isInstance(player)) {
                    continue;
                }
                try {
                    f.setAccessible(true);
                    if (f.get(e) == player) {
                        return true;
                    }
                } catch (IllegalAccessException | RuntimeException error) {
                    // a field the loader cannot read is not the player's
                }
            }
        }
        return false;
    }

    /** The items lying within the player's reach, with their stack sizes; a pickup shrinks or removes one. */
    private static Map<ItemEntity, Integer> items(World world, Entity p) {
        Map<ItemEntity, Integer> out = new IdentityHashMap<>();
        for (Object o : world.getEntities(p, p.shape.grown(4.0, 4.0, 4.0))) {
            if (o instanceof ItemEntity && !((ItemEntity) o).removed && ((ItemEntity) o).item != null) {
                out.put((ItemEntity) o, ((ItemEntity) o).item.size);
            }
        }
        return out;
    }


    private static String cause(Throwable error) {
        Throwable root = error;
        while (root.getCause() != null) {
            root = root.getCause();
        }
        StackTraceElement[] at = root.getStackTrace();
        return root + (at.length > 0 ? " at " + at[0] : "");
    }
}
