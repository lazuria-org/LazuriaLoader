package lazuria.multiplayer.game.guest;

import java.util.ArrayList;
import java.util.List;
import lazuria.multiplayer.game.modcode.SideSplit;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.Box;

/**
 * The solid entities of mods a guest stands on or beside (rule {@code motion.mod-bodies}): a flying ship's deck. A
 * client has the place the host gave such a body some ticks ago, and its player stands on that one.
 */
final class ModBodies {
    private ModBodies() {
    }

    /** Whether one is in the box. */
    static boolean modBodyIn(GuestPlayer p, Box box) {
        return !of(p, box).isEmpty();
    }

    /** Whether the player's box is free of blocks, and of every other entity's. */
    static boolean clearBesideModBodies(GuestPlayer p) {
        Box inner = p.shape.copy().contract(0.0625, 0.0625, 0.0625);
        List<?> boxes = p.world.getCollisions(p, inner);
        List<Box> bodies = boxes.isEmpty() ? new ArrayList<>() : of(p, inner.copy().grown(0.25, 0.25, 0.25));
        return boxes.stream().allMatch(box -> bodies.stream().anyMatch(body -> same((Box) box, body)));
    }

    /** An entity may work its box out anew each time it is asked. */
    private static boolean same(Box a, Box b) {
        return a.minX == b.minX && a.minY == b.minY && a.minZ == b.minZ && a.maxX == b.maxX && a.maxY == b.maxY
                && a.maxZ == b.maxZ;
    }

    private static List<Box> of(GuestPlayer p, Box box) {
        List<Box> out = new ArrayList<>();
        for (Object near : p.world.getEntities(p, box)) {
            Box solid = SideSplit.modClass(near.getClass()) ? ((Entity) near).getCollisionShape() : null;
            if (solid != null) {
                out.add(solid);
            }
        }
        return out;
    }
}
