package lazuli.loader.adapter.bridge125.api.forge;

import net.minecraft.client.sound.Sound;
import net.minecraft.client.sound.SoundEngine;
import net.minecraft.entity.Entity;

/**
 * Forge 1.2.5's sound handler ({@link MinecraftForgeClient#registerSoundHandler}): told when the sounds load, so a
 * mod adds its own. The bridge asks none of the play methods, and refuses a handler that answers one itself.
 */
public interface ISoundHandler {
    void onSetupAudio(SoundEngine soundManager);

    void onLoadSoundSettings(SoundEngine soundManager);

    Sound onPlayBackgroundMusic(SoundEngine soundManager, Sound entry);

    Sound onPlayStreaming(SoundEngine soundManager, Sound entry, String soundName, float x, float y, float z);

    Sound onPlaySound(SoundEngine soundManager, Sound entry, String soundName, float x, float y, float z,
            float volume, float pitch);

    Sound onPlaySoundEffect(SoundEngine soundManager, Sound entry, String soundName, float volume, float pitch);

    String onPlaySoundAtEntity(Entity entity, String soundName, float volume, float pitch);
}
