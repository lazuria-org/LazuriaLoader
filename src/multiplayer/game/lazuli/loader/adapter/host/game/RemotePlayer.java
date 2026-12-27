package lazuli.loader.adapter.host.game;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Session;
import net.minecraft.client.entity.mob.player.ClientPlayerEntity;
import net.minecraft.client.entity.mob.player.Input;
import net.minecraft.entity.Entity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;

/**
 * Another player in a guest's world, as the client's own player class with the network player's
 * behaviour: feet at its y, no input, positions interpolated over the steps the packets give, held
 * item and armor from equipment packets, damage left to the host. Its ticks are the original
 * multiplayer client's network player's: the arm swing runs and ends, bob and tilt follow its velocity.
 */
final class RemotePlayer extends ClientPlayerEntity {
    private int lerpSteps;
    private double lerpX;
    private double lerpY;
    private double lerpZ;
    private double lerpYaw;
    private double lerpPitch;

    RemotePlayer(Minecraft minecraft, World world, String name) {
        super(minecraft, world, new Session(name, "-"), world.dimension.id);
        this.input = new Input();
        this.name = name;
        this.noClip = true;
        this.ignoreCameraFrustum = true;
        this.eyeHeight = 0.0f;
        this.stepHeight = 0.0f;
        this.sleepingCameraOffsetY = 0.25f;
        this.viewDistanceScaling = 10.0;
    }

    @Override
    public void setEyeHeight() {
        eyeHeight = 0.0f;
    }

    @Override
    public boolean takeDamage(Entity attacker, int amount) {
        return true;
    }

    @Override
    public void lerpPositionAndAngles(double x, double y, double z, float yaw, float pitch, int steps) {
        lerpX = x;
        lerpY = y;
        lerpZ = z;
        lerpYaw = yaw;
        lerpPitch = pitch;
        lerpSteps = steps;
    }

    @Override
    public void tick() {
        eyeHeightSneakOffset = 0.0f;
        sleepingCameraOffsetY = 0.0f;
        super.tick();
        lastWalkAnimationSpeed = walkAnimationSpeed;
        double dx = x - lastX;
        double dz = z - lastZ;
        float speed = Math.min(1.0f, MathHelper.sqrt(dx * dx + dz * dz) * 4.0f);
        walkAnimationSpeed += (speed - walkAnimationSpeed) * 0.4f;
        walkAnimationProgress += walkAnimationSpeed;
    }

    @Override
    public void aiTick() {
    }

    /**
     * The network player's living tick: the swing first (the player class's own AI tick, inlined so
     * the client player's input and the mods that hook it stay out), then the steps the packets
     * give, then bob and tilt.
     */
    @Override
    public void mobTick() {
        if (swingArm) {
            if (++swingArmTicks >= 8) {
                swingArmTicks = 0;
                swingArm = false;
            }
        } else {
            swingArmTicks = 0;
        }
        attackAnimationProgress = swingArmTicks / 8.0f;
        if (lerpSteps > 0) {
            double nx = x + (lerpX - x) / lerpSteps;
            double ny = y + (lerpY - y) / lerpSteps;
            double nz = z + (lerpZ - z) / lerpSteps;
            double turn = lerpYaw - yaw;
            while (turn < -180.0) {
                turn += 360.0;
            }
            while (turn >= 180.0) {
                turn -= 360.0;
            }
            yaw = (float) (yaw + turn / lerpSteps);
            pitch = (float) (pitch + (lerpPitch - pitch) / lerpSteps);
            lerpSteps--;
            setPosition(nx, ny, nz);
            setRotation(yaw, pitch);
        }
        lastBob = bob;
        float speed = MathHelper.sqrt(velocityX * velocityX + velocityZ * velocityZ);
        float lean = (float) Math.atan(-velocityY * 0.20000000298023224) * 15.0f;
        if (speed > 0.1f) {
            speed = 0.1f;
        }
        if (!onGround || health <= 0) {
            speed = 0.0f;
        }
        if (onGround || health <= 0) {
            lean = 0.0f;
        }
        bob += (speed - bob) * 0.4f;
        tilt += (lean - tilt) * 0.8f;
    }

    @Override
    public void setEquipment(int slot, int item, int metadata) {
        ItemStack stack = item < 0 ? null : new ItemStack(item, 1, metadata);
        if (slot == 0) {
            inventory.items[inventory.selectedSlot] = stack;
        } else if (slot <= 4) {
            inventory.armor[slot - 1] = stack;
        }
    }

    @Override
    public boolean isSneaking() {
        return getFlag(1);
    }

    @Override
    public void addRespawnParticles() {
    }

    @Override
    public void closeMenu() {
    }
}
