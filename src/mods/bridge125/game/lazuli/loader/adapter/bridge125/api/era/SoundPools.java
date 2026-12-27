package lazuli.loader.adapter.bridge125.api.era;

import java.io.File;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URL;
import net.minecraft.client.sound.Sound;
import net.minecraft.client.sound.SoundEngine;

/**
 * Forge 1.2.5's sound members a mod's sound handler calls when the sounds load: the sound engine's pool of
 * sounds ({@code SoundManager.getSoundsPool()}) and a sound added to it from a URL ({@code SoundPool.addSound(name,
 * url)}), as a mod adds the sounds inside its own archive.
 */
public final class SoundPools {
    private SoundPools() {
    }

    /** Forge's {@code getSoundsPool()}: the pool Beta's sound effects are picked from. */
    public static net.minecraft.client.sound.Sounds pool(SoundEngine engine) {
        return (net.minecraft.client.sound.Sounds) lazuli.loader.hooks.b173.Access.sound_engine_sounds(engine);
    }

    /**
     * Forge's {@code addSound(name, url)}: Beta's pool adds a sound from a file, named by its path as Beta names
     * its own; the URL stands in as that file's place, so a sound inside a mod's archive plays from there.
     */
    public static Sound add(net.minecraft.client.sound.Sounds pool, String name, URL url) {
        final URI place;
        try {
            place = url.toURI();
        } catch (URISyntaxException error) {
            throw new IllegalStateException("1.2.5 bridge: the sound " + name + " at " + url, error);
        }
        return pool.load(name, new File(name) {
            private static final long serialVersionUID = 1L;

            @Override
            public URI toURI() {
                return place;
            }
        });
    }
}
