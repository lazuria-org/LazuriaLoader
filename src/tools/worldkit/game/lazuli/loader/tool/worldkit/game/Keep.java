package lazuli.loader.tool.worldkit.game;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lazuli.loader.hooks.b173.Access;
import lazuli.loader.tool.worldkit.Node;
import net.minecraft.block.entity.MobSpawnerBlockEntity;
import net.minecraft.entity.Entities;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.monster.MonsterEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

/**
 * Keeps a built museum on show while the world runs ({@code worldkit.keep=LOTS}): b1.7.3 removes a
 * dropped item after 6000 ticks and a mob some time after every player is 32 blocks off, and a saved
 * item keeps at most 32768 ticks of extra life, so every {@code every} ticks, in loaded chunks only,
 * each dropped item of a lot's {@code displays} has its age set back (or is dropped again when gone)
 * and each living entity a pen showed is spawned again when its pen holds none of its kind and the
 * one last seen there was removed inside its whole pen, alive (despawned). A pen whose mob died, left
 * it, or whose walls broke is given up: its drops would pile up, or an exploding mob go on exploding.
 * Every tick, each pen's spawner cage in a loaded chunk has its delay set back to the most it holds,
 * so a cage only ever shows its mob and never spawns one.
 *
 * <p>A pen's mob may make others on its own: More Creeps' landed Floob ship drops 3 to 6 Floobs every
 * 20 to 35 seconds. Single player always has a player, so they despawn once it is 128 blocks off or
 * at random past 32; a host with no guest near has none, so nothing despawns and they fill its
 * world. So each pass also removes a monster of a kind a pen shows, outside every pen of its kind,
 * with no player within 128 blocks: the despawn single player would give it.
 */
final class Keep {
    private final List<int[]> displays = new ArrayList<>();
    private final List<Object[]> mobs = new ArrayList<>();
    private final List<int[]> cages = new ArrayList<>();
    private static final int GLASS = 20;
    /** How far a player despawns a mob at once, in blocks. */
    private static final double FAR = 128;
    /** The entity last seen in each mob's pen. */
    private final Map<Integer, Entity> seen = new HashMap<>();
    /** Pens given up: their mob died, left the pen, or the pen was broken (an exploding mob would go on). */
    private final java.util.Set<Integer> given = new java.util.HashSet<>();
    /** Pens found empty before any mob was seen there: made again only when still empty a pass later. */
    private final java.util.Set<Integer> missing = new java.util.HashSet<>();
    private final int every;
    private long ticks;

    Keep(Path lots, int every) throws IOException {
        for (Node lot : Node.read(lots).list("lots")) {
            for (Node d : lot.list("displays")) {
                displays.add(d.ints(null));
            }
            for (Node e : lot.list("entities")) {
                if (e.has("cage")) {
                    cages.add(e.ints("cage"));
                }
                if (e.flag("living", false) && e.str("status", "").equals("spawned")) {
                    mobs.add(new Object[] {e.str("key", ""), e.ints("pos")});
                }
            }
        }
        this.every = every;
    }

    void tick(World world) {
        for (int[] c : cages) {
            if (world.isChunkLoaded(c[0], c[1], c[2]) && world.getBlockEntity(c[0], c[1], c[2]) instanceof MobSpawnerBlockEntity) {
                ((MobSpawnerBlockEntity) world.getBlockEntity(c[0], c[1], c[2])).delay = Short.MAX_VALUE;
            }
        }
        if (++ticks % every != 0) {
            return;
        }
        Map<Long, ItemEntity> items = new HashMap<>();
        for (Object o : world.entities) {
            if (o instanceof ItemEntity && !((ItemEntity) o).removed) {
                ItemEntity e = (ItemEntity) o;
                items.put(cell((int) Math.floor(e.x), (int) Math.floor(e.y), (int) Math.floor(e.z)), e);
            }
        }
        for (int[] d : displays) {
            if (!world.isChunkLoaded(d[0], d[1], d[2]) || d[3] <= 0 || d[3] >= Item.BY_ID.length || Item.BY_ID[d[3]] == null) {
                continue;
            }
            ItemEntity e = items.get(cell(d[0], d[1], d[2]));
            if (e == null) {
                e = new ItemEntity(world, d[0] + 0.5, d[1], d[2] + 0.5, new ItemStack(d[3], 1, d[4]));
                e.velocityX = 0;
                e.velocityY = 0;
                e.velocityZ = 0;
                world.addEntity(e);
            }
            e.age = Short.MIN_VALUE;
        }
        Map<?, ?> types = (Map<?, ?>) Access.entities_by_key(null);
        strays(world, types);
        for (int i = 0; i < mobs.size(); i++) {
            Object[] m = mobs.get(i);
            int[] p = (int[]) m[1];
            Object type = types.get(m[0]);
            Entity last = seen.get(i);
            if (!(type instanceof Class) || !world.isChunkLoaded(p[0], p[1], p[2]) || given.contains(i)) {
                continue;
            }
            Entity here = penned(world, (Class<?>) type, p);
            if (here != null) {
                seen.put(i, here);
                continue;
            }
            if (last == null && missing.add(i)) {
                continue;
            }
            if (last != null && (!last.removed || last instanceof MobEntity && ((MobEntity) last).health <= 0
                    || !inside(last, p) || !walled(world, p))) {
                given.add(i);
                continue;
            }
            try {
                Entity e = Entities.createSilently((String) m[0], world);
                if (e != null) {
                    e.setPositionAndAngles(p[0] + 0.5, p[1], p[2] + 0.5, 0F, 0F);
                    world.addEntity(e);
                    seen.put(i, e);
                }
            } catch (RuntimeException | LinkageError error) {
                // a mob that cannot be made again stays shown by its cage
            }
        }
    }

    /** Removes the monsters of a penned kind outside its pens with no player within {@link #FAR} blocks. */
    private void strays(World world, Map<?, ?> types) {
        Map<Class<?>, List<int[]>> pens = new HashMap<>();
        for (Object[] m : mobs) {
            Object type = types.get(m[0]);
            if (type instanceof Class) {
                pens.computeIfAbsent((Class<?>) type, k -> new ArrayList<>()).add((int[]) m[1]);
            }
        }
        for (Object o : world.entities) {
            List<int[]> at = pens.get(o.getClass());
            Entity e = (Entity) o;
            if (at == null || !(o instanceof MonsterEntity) || e.removed || world.getNearestPlayer(e, FAR) != null) {
                continue;
            }
            boolean home = false;
            for (int[] p : at) {
                home |= inside(e, p);
            }
            if (!home) {
                e.remove();
            }
        }
    }

    /** Whether every glass block of the pen's walls around {@code p} is still there. */
    private static boolean walled(World world, int[] p) {
        for (int a = -2; a <= 2; a++) {
            for (int y = 0; y < 3; y++) {
                if (world.getBlock(p[0] + a, p[1] + y, p[2] - 2) != GLASS || world.getBlock(p[0] + a, p[1] + y, p[2] + 2) != GLASS
                        || world.getBlock(p[0] - 2, p[1] + y, p[2] + a) != GLASS || world.getBlock(p[0] + 2, p[1] + y, p[2] + a) != GLASS) {
                    return false;
                }
            }
        }
        return true;
    }

    private static boolean inside(Entity e, int[] p) {
        return Math.abs(e.x - p[0] - 0.5) < 2 && Math.abs(e.z - p[2] - 0.5) < 2 && e.y >= p[1] - 1 && e.y < p[1] + 4;
    }

    /** The entity of {@code type} in the pen around {@code p} (its 3x3 inside, 3 high), or {@code null}. */
    private static Entity penned(World world, Class<?> type, int[] p) {
        for (Object o : world.entities) {
            Entity e = (Entity) o;
            if (type.isInstance(e) && !e.removed && inside(e, p)) {
                return e;
            }
        }
        return null;
    }

    private static long cell(int x, int y, int z) {
        return ((long) x & 0x3FFFFFF) << 38 | ((long) z & 0x3FFFFFF) << 12 | (y & 0xFFF);
    }
}
