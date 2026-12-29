package lazuria.tests.accept.guest.together;

import java.lang.reflect.Field;
import java.util.List;
import java.util.TreeMap;
import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.particle.BlockParticle;
import net.minecraft.client.entity.particle.Particle;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.world.World;

/** What a player sees where a block broke: the bits that fly, and the items on the ground. */
final class Sights {
    private Sights() {
    }

    /**
     * {@code <right> <wrong>}: how many bits of broken blocks fly here, by whether they are of that block and carry its
     * picture for that metadata, as the game gives each bit the picture of the block's bottom.
     */
    static String particles(Minecraft mc, int id, int meta) {
        int right = 0;
        int wrong = 0;
        for (List<?> layer : (List<?>[]) held(mc.particleManager, List[].class)) {
            for (Object bit : layer) {
                if (bit instanceof BlockParticle) {
                    Block of = (Block) held(bit, Block.class);
                    boolean same = of != null && of.id == id && sprite(bit) == of.getSprite(0, meta);
                    right += same ? 1 : 0;
                    wrong += same ? 0 : 1;
                }
            }
        }
        return right + " " + wrong;
    }

    /** The moving texture whose class has that simple name. */
    static Object texture(Minecraft mc, String name) {
        for (Object each : (List<?>) held(mc.textureManager, List.class)) {
            if (each.getClass().getSimpleName().equals(name)) {
                return each;
            }
        }
        throw new IllegalStateException("no texture " + name);
    }

    /** {@code <class>=<count> ...}: the particles here, the game's own as {@code ~}. */
    static String effects(Minecraft mc) {
        TreeMap<String, Integer> out = new TreeMap<>();
        for (List<?> layer : (List<?>[]) held(mc.particleManager, List[].class)) {
            for (Object bit : layer) {
                // the game's own classes have two or three letters here
                out.merge(bit.getClass().getName().length() > 3 ? bit.getClass().getSimpleName() : "~", 1, Integer::sum);
            }
        }
        StringBuilder text = new StringBuilder();
        out.forEach((kind, count) -> text.append(text.length() == 0 ? "" : " ").append(kind).append('=').append(count));
        return text.toString();
    }

    /** The items lying within four blocks, each kind with its count: {@code 4054:2*1 ...}. */
    static String drops(World world, double x, double y, double z) {
        TreeMap<String, Integer> out = new TreeMap<>();
        for (Object each : world.entities) {
            if (each instanceof ItemEntity && ((ItemEntity) each).item != null && !((Entity) each).removed
                    && Math.abs(((Entity) each).x - x) < 4 && Math.abs(((Entity) each).y - y) < 4
                    && Math.abs(((Entity) each).z - z) < 4) {
                net.minecraft.item.ItemStack item = ((ItemEntity) each).item;
                out.merge(item.id + ":" + item.getMetadata(), item.size, Integer::sum);
            }
        }
        return out.toString();
    }

    private static int sprite(Object bit) {
        for (Field field : Particle.class.getDeclaredFields()) {
            if (field.getType() == int.class) { // its first number is its picture
                return (Integer) value(field, bit);
            }
        }
        throw new IllegalStateException("a particle has no picture");
    }

    private static Object held(Object holder, Class<?> kind) {
        for (Field field : holder.getClass().getDeclaredFields()) {
            if (field.getType() == kind) {
                return value(field, holder);
            }
        }
        for (Field field : holder.getClass().getSuperclass().getDeclaredFields()) {
            if (field.getType() == kind) {
                return value(field, holder);
            }
        }
        throw new IllegalStateException(holder.getClass() + " holds no " + kind);
    }

    private static Object value(Field field, Object holder) {
        try {
            field.setAccessible(true);
            return field.get(holder);
        } catch (IllegalAccessException error) {
            throw new IllegalStateException(error);
        }
    }
}
