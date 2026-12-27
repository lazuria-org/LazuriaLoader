package lazuli.loader.adapter.bridge125.api.era;

import net.minecraft.entity.Entity;
import net.minecraft.entity.ai.pathing.Path;
import net.minecraft.entity.ai.pathing.PathNode;
import net.minecraft.util.math.Vec3d;

/**
 * 1.2.5's {@code PathEntity} members that Beta's path lacks, which 1.2.5's path navigation (translated from the
 * player's JAR for a mod mob that enables 1.2.5 AI) reads: a node by index, the last node, the current index and
 * length (read and set), a node's place for an entity, and whether two paths or a path's end and a place agree. Each
 * works on Beta's own path: its node array and its two ints, the length and the current index, in that order, which
 * Beta keeps private (read by reflection, by type and order).
 */
public final class Paths {
    private static final java.lang.reflect.Field[] FIELDS = fields();
    /** 1.2.5's {@code Block.getBlocksMovement(world, x, y, z)}, as a mod block overrides it. */
    private static final Overrides WALKS = new Overrides("m_93785535", net.minecraft.world.WorldView.class, int.class,
            int.class, int.class);

    private Paths() {
    }

    private static java.lang.reflect.Field[] fields() {
        java.lang.reflect.Field[] out = new java.lang.reflect.Field[3];
        int ints = 1;
        for (java.lang.reflect.Field field : Path.class.getDeclaredFields()) {
            if (java.lang.reflect.Modifier.isStatic(field.getModifiers())) {
                continue;
            }
            field.setAccessible(true);
            if (field.getType() == PathNode[].class) {
                out[0] = field;
            } else if (field.getType() == int.class && ints < 3) {
                out[ints++] = field;
            }
        }
        return out;
    }

    private static Object get(Path path, int which) {
        try {
            return FIELDS[which].get(path);
        } catch (IllegalAccessException error) {
            throw new IllegalStateException("1.2.5 bridge: Beta's path", error);
        }
    }

    private static void set(Path path, int which, int value) {
        try {
            FIELDS[which].setInt(path, value);
        } catch (IllegalAccessException error) {
            throw new IllegalStateException("1.2.5 bridge: Beta's path", error);
        }
    }

    private static PathNode[] nodes(Path path) {
        return (PathNode[]) get(path, 0);
    }

    /** {@code getPathPointFromIndex}. */
    public static PathNode node(Path path, int index) {
        return nodes(path)[index];
    }

    /** {@code getFinalPathPoint}: the last node, or null for an empty path. */
    public static PathNode last(Path path) {
        int length = length(path);
        return length > 0 ? nodes(path)[length - 1] : null;
    }

    /** {@code getCurrentPathLength}. */
    public static int length(Path path) {
        return (Integer) get(path, 1);
    }

    /** {@code setCurrentPathLength}. */
    public static void length(Path path, int length) {
        set(path, 1, length);
    }

    /** {@code getCurrentPathIndex}. */
    public static int index(Path path) {
        return (Integer) get(path, 2);
    }

    /** {@code setCurrentPathIndex}. */
    public static void index(Path path, int index) {
        set(path, 2, index);
    }

    /** {@code getPosition(entity)}: the current node's place for the entity, as Beta's path gives it. */
    public static Vec3d position(Path path, Entity entity) {
        return path.getPos(entity);
    }

    /** {@code getVectorFromIndex(entity, index)}: the node's place, centred for the entity's width as 1.2.5 does. */
    public static Vec3d position(Path path, Entity entity, int index) {
        PathNode node = nodes(path)[index];
        double centre = (int) (entity.width + 1.0F) * 0.5D;
        return Vec3d.fromPool(node.x + centre, node.y, node.z + centre);
    }

    /** {@code isSamePath}: as long, with the same nodes' places. */
    public static boolean same(Path path, Path other) {
        PathNode[] mine = nodes(path);
        PathNode[] theirs = other == null ? null : nodes(other);
        if (theirs == null || theirs.length != mine.length) {
            return false;
        }
        for (int i = 0; i < mine.length; i++) {
            PathNode a = mine[i];
            PathNode b = theirs[i];
            if (a.x != b.x || a.y != b.y || a.z != b.z) {
                return false;
            }
        }
        return true;
    }

    /** {@code isDestinationSame(place)}: the last node stands at the place's x and z, as 1.2.5 compares them. */
    public static boolean endsAt(Path path, Vec3d place) {
        PathNode end = last(path);
        return end != null && end.x == (int) place.x && end.z == (int) place.z;
    }

    /**
     * 1.2.5's {@code Block.getBlocksMovement(world, x, y, z)}, which its path navigation asks: a mod block's own
     * answer (an open gate lets a mob through), else true where the material does not block movement, as 1.2.5's.
     */
    public static boolean walkThrough(net.minecraft.block.Block block, net.minecraft.world.WorldView world, int x,
            int y, int z) {
        java.lang.reflect.Method own = WALKS.of(block);
        return own != null ? (Boolean) Overrides.call(own, block, world, x, y, z) : !block.material.blocksMovement();
    }

    /** A mod block's {@code super.getBlocksMovement}: 1.2.5's own answer, by the material. */
    public static boolean walkThroughSuper(net.minecraft.block.Block block, net.minecraft.world.WorldView world, int x,
            int y, int z) {
        return !block.material.blocksMovement();
    }
}
