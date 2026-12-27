package lazuria.tests.accept.guest.scenario;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;

/** The entities of a scene for {@link NamedGame}: traced, dropped, spawned, pushed and used, in Feather names. */
final class NamedEntities {
    private NamedEntities() {
    }

    static List<byte[]> within(Minecraft mc, int x0, int y0, int z0, int x1, int y1, int z1) {
        List<byte[]> out = new ArrayList<byte[]>();
        for (Object o : mc.world.entities) {
            Entity e = (Entity) o;
            if (e != mc.player && e.x >= x0 && e.x < x1 && e.y >= y0 && e.y < y1 && e.z >= z0 && e.z < z1) {
                NbtCompound data = new NbtCompound();
                if (!e.writeNbt(data)) {
                    data.putString("id", e.getClass().getName());
                    e.writeNbtWithoutId(data);
                }
                out.add(NamedGame.bytes(data));
            }
        }
        return out;
    }

    static void drop(Minecraft mc, double x, double y, double z, ItemStack stack) {
        net.minecraft.entity.ItemEntity item = new net.minecraft.entity.ItemEntity(mc.world, x, y, z, stack);
        item.velocityX = 0.0;
        item.velocityY = 0.0;
        item.velocityZ = 0.0;
        mc.world.addEntity(item);
    }

    static boolean spawn(Minecraft mc, String id, double x, double y, double z) {
        Entity entity = net.minecraft.entity.Entities.createSilently(id, mc.world);
        if (entity == null) {
            return false;
        }
        entity.setPositionAndAngles(x, y, z, 0.0F, 0.0F);
        return mc.world.addEntity(entity);
    }

    static boolean push(Minecraft mc, double x, double y, double z, double vx, double vy, double vz) {
        Entity nearest = nearest(mc, x, y, z);
        if (nearest == null) {
            return false;
        }
        nearest.velocityX += vx;
        nearest.velocityY += vy;
        nearest.velocityZ += vz;
        return true;
    }

    /** The player right-clicks the entity nearest the place (within 3 blocks); false when none is there. */
    static boolean interact(Minecraft mc, double x, double y, double z) {
        Entity nearest = nearest(mc, x, y, z);
        if (nearest == null) {
            return false;
        }
        mc.interactionManager.interactEntity(mc.player, nearest);
        return true;
    }

    /** The player hits the entity nearest the place (within 3 blocks); false when none is there. */
    static boolean attack(Minecraft mc, double x, double y, double z) {
        Entity nearest = nearest(mc, x, y, z);
        if (nearest == null) {
            return false;
        }
        mc.interactionManager.attackEntity(mc.player, nearest);
        return true;
    }

    private static Entity nearest(Minecraft mc, double x, double y, double z) {
        Entity nearest = null;
        for (Object o : mc.world.entities) {
            Entity e = (Entity) o;
            double d = (e.x - x) * (e.x - x) + (e.y - y) * (e.y - y) + (e.z - z) * (e.z - z);
            if (e != mc.player && d < 9.0 && (nearest == null || d < (nearest.x - x) * (nearest.x - x)
                    + (nearest.y - y) * (nearest.y - y) + (nearest.z - z) * (nearest.z - z))) {
                nearest = e;
            }
        }
        return nearest;
    }
}
