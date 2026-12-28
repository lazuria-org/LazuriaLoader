package lazuria.multiplayer.game.server;

import lazuria.hooks.b173.Access;
import net.minecraft.client.Minecraft;
import net.minecraft.client.TickTimer;
import net.minecraft.client.options.GameOptions;
import net.minecraft.client.sound.SoundEngine;
import net.minecraft.entity.mob.MobEntity;

/**
 * A dedicated host's sound: none (rule {@code dedicated.no-sound}). It has no audio device, and the game's sound system
 * starts when its options ask for sound, as a new folder's do, and failed as the world opened. It never starts here,
 * whatever the options say, so they stay the player's.
 *
 * <p>The game asks for the sounds of each frame before it draws it. A host draws nothing, and drew it without a pause:
 * one processor core was busy with no one playing. It rests there until its next tick is due (rule {@code dedicated.rest}).
 */
final class SilentSound extends SoundEngine {
    private final Minecraft game;

    SilentSound(Minecraft game) {
        this.game = game;
    }

    @Override
    public void update(MobEntity listener, float partialTick) {
        TickTimer timer = (TickTimer) Access.minecraft_timer(game);
        long left = restUntilTick(partialTick, timer.tps * timer.tpsScale);
        if (left > 0) {
            try {
                Thread.sleep(left);
            } catch (InterruptedException error) {
                Thread.currentThread().interrupt();
            }
        }
    }

    /** The milliseconds to the next tick, one less, {@code part} of the way from the last one. */
    static long restUntilTick(float part, float ticksPerSecond) {
        return ticksPerSecond <= 0.0F ? 0 : Math.max(0, Math.min(50, (long) ((1.0F - part) * 1000.0F / ticksPerSecond) - 1));
    }

    @Override
    public void load(GameOptions options) {
    }

    @Override
    public void volumeChanged() {
    }

    @Override
    public void close() {
    }

    @Override
    public void tickMusic() {
    }
}
