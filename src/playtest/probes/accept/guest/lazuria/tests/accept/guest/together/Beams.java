package lazuria.tests.accept.guest.together;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.TreeMap;
import lazuria.multiplayer.game.modcode.SideSplit;
import net.minecraft.client.render.entity.EntityRenderDispatcher;
import net.minecraft.entity.Entities;
import net.minecraft.entity.Entity;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.world.World;

/** The mods' entities the game has no name for, as one side has them: each by its number, with its class and state. */
final class Beams {
    private Beams() {
    }

    static String of(World world) {
        StringBuilder out = new StringBuilder();
        for (java.util.Map.Entry<Integer, String> each : byNumber(world).entrySet()) {
            out.append(each.getKey()).append(' ').append(each.getValue()).append('\n');
        }
        return out.toString();
    }

    static TreeMap<Integer, String> byNumber(World world) {
        TreeMap<Integer, String> out = new TreeMap<>();
        for (Object each : world.entities) {
            Entity e = (Entity) each;
            if (!(e instanceof PlayerEntity) && !e.removed && Entities.getKey(e) == null) {
                out.merge(e.networkId, state(e), (a, b) -> a + " TWICE " + b);
            }
        }
        return out;
    }

    private static String state(Entity e) {
        StringBuilder out = new StringBuilder(e.getClass().getSimpleName());
        for (Class<?> c = e.getClass(); SideSplit.modClass(c); c = c.getSuperclass()) {
            for (Field f : c.getDeclaredFields()) {
                // the beam's own renderer counts displayStage
                if (Modifier.isStatic(f.getModifiers()) || f.getName().equals("displayStage")
                        || !f.getType().isPrimitive() && f.getType() != String.class) {
                    continue;
                }
                try {
                    f.setAccessible(true);
                    out.append(' ').append(f.getName()).append('=').append(f.get(e));
                } catch (IllegalAccessException error) {
                    throw new IllegalStateException(error);
                }
            }
        }
        // the game sends a place in steps of 1/32 block, so a box may be that much off
        return out + " box=" + near(e.shape.minX) + near(e.shape.minY) + near(e.shape.minZ) + near(e.shape.maxX)
                + near(e.shape.maxY) + near(e.shape.maxZ);
    }

    private static String near(double at) {
        return " " + (int) Math.floor(at * 32.0 + 0.01) / 32.0;
    }

    /** Draws each as the client's frame does; what the first that cannot be drawn throws. */
    static String draw(World world) {
        for (Object each : world.entities) {
            Entity e = (Entity) each;
            if (!(e instanceof PlayerEntity) && Entities.getKey(e) == null) {
                try {
                    EntityRenderDispatcher.INSTANCE.render(e, 1.0F);
                } catch (RuntimeException | LinkageError error) {
                    return e.getClass().getSimpleName() + ": " + error + " at " + error.getStackTrace()[0];
                }
            }
        }
        return "drawn";
    }
}
