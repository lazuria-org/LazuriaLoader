package lazuli.loader.adapter.bridge125.api.forge.adaptors;

import lazuli.loader.adapter.bridge125.api.forge.ISoundHandler;
import net.minecraft.client.sound.Sound;
import net.minecraft.client.sound.SoundEngine;
import net.minecraft.entity.Entity;

/** Forge 1.2.5's sound handler that changes nothing: each sound plays as asked. */
public class SoundHandlerAdaptor implements ISoundHandler {
    @Override
    public void onSetupAudio(SoundEngine soundManager) {
    }

    @Override
    public void onLoadSoundSettings(SoundEngine soundManager) {
    }

    @Override
    public Sound onPlayBackgroundMusic(SoundEngine soundManager, Sound entry) {
        return entry;
    }

    @Override
    public Sound onPlayStreaming(SoundEngine soundManager, Sound entry, String soundName, float x, float y, float z) {
        return entry;
    }

    @Override
    public Sound onPlaySound(SoundEngine soundManager, Sound entry, String soundName, float x, float y, float z,
            float volume, float pitch) {
        return entry;
    }

    @Override
    public Sound onPlaySoundEffect(SoundEngine soundManager, Sound entry, String soundName, float volume, float pitch) {
        return entry;
    }

    @Override
    public String onPlaySoundAtEntity(Entity entity, String soundName, float volume, float pitch) {
        return soundName;
    }
}
