package lazuria.multiplayer.game.server;

import net.minecraft.client.options.GameOptions;
import net.minecraft.client.sound.SoundEngine;

/**
 * A dedicated host's sound: none (rule {@code dedicated.no-sound}). It has no audio device, and the game's sound system
 * starts when its options ask for sound, as a new folder's do, and failed as the world opened. It never starts here,
 * whatever the options say, so they stay the player's.
 */
final class SilentSound extends SoundEngine {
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
