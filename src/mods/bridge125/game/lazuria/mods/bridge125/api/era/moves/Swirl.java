package lazuria.mods.bridge125.api.era.moves;

import java.util.Random;
import lazuria.mods.bridge125.api.ModLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.particle.Particle;
import net.minecraft.client.render.vertex.Tesselator;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.world.World;

/**
 * The swirl a mob with an effect gives off in half of its ticks, as 1.2.5's do. It drifts up from the mob for up to two
 * seconds and, as every particle, touches the blocks it passes: a poisoned pig's keep Thaumcraft's taint seed beside it
 * bursting. Beta has no picture of one, so it is not drawn. A dedicated host has none, nor has 1.2.5's server.
 */
public final class Swirl extends Particle {
    /** 1.2.5 shows a particle no farther from the camera than this. */
    private static final double SEEN = 16;

    private Swirl(World world, double x, double y, double z) {
        super(world, x, y, z, 0, 0, 0);
        velocityX *= 0.1F;
        velocityY *= 0.2F;
        velocityZ *= 0.1F;
        lifetime = (int) (8 / (Math.random() * 0.8 + 0.2));
        noClip = false;
    }

    /** One of the mob, if the camera is near enough. */
    public static void from(MobEntity mob) {
        Random random = mob.random;
        double x = mob.x + (random.nextDouble() - 0.5) * mob.width;
        double y = mob.y + random.nextDouble() * mob.height - mob.eyeHeight;
        double z = mob.z + (random.nextDouble() - 0.5) * mob.width;
        Minecraft game = ModLoader.getMinecraftInstance();
        if (game != null && game.particleManager != null && game.camera != null && game.world == mob.world
                && game.camera.squaredDistanceTo(x, y, z) <= SEEN * SEEN) {
            game.particleManager.add(new Swirl(mob.world, x, y, z));
        }
    }

    @Override
    public void tick() {
        lastX = x;
        lastY = y;
        lastZ = z;
        if (age++ >= lifetime) {
            remove();
        }
        velocityY += 0.004;
        move(velocityX, velocityY, velocityZ);
        double drag = 0.96F * (onGround ? 0.7F : 1);
        double held = y == lastY ? 1.1 : 1; // under a ceiling it spreads
        velocityX *= held * drag;
        velocityY *= 0.96F;
        velocityZ *= held * drag;
    }

    @Override
    public void render(Tesselator tesselator, float partialTick, float yawX, float pitch, float yawZ, float x, float z) {
        // nothing of it is seen
    }
}
