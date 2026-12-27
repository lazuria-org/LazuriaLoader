package lazuria.mods.bridge125.api;

import java.awt.image.BufferedImage;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.client.render.texture.DynamicTexture;
import net.minecraft.client.render.texture.TextureManager;

/**
 * {@code ModLoader.addOverride(sheet, picture)}: a picture of a mod's own in a free place of the game's terrain or item
 * sheet, whose number the mod gives its block or item. With Beta's ModLoader in the game it keeps the places, for the
 * classic mods too; alone, a place is free when the game's sheet draws nothing there.
 */
public final class SpriteOverrides {
    private static final Set<String> TAKEN = new HashSet<>();

    private SpriteOverrides() {
    }

    /** A picture that stands still: the game draws it into the sheet as it does the clock's and the water's. */
    private static final class Still extends DynamicTexture {
        Still(int sprite, int sheet, BufferedImage picture) {
            super(sprite);
            atlas = sheet;
            for (int i = 0; i < 256; i++) {
                int color = picture.getRGB(i % 16 * picture.getWidth() / 16, i / 16 * picture.getHeight() / 16);
                pixels[i * 4] = (byte) (color >> 16);
                pixels[i * 4 + 1] = (byte) (color >> 8);
                pixels[i * 4 + 2] = (byte) color;
                pixels[i * 4 + 3] = (byte) (color >>> 24);
            }
        }
    }

    public static synchronized int add(String sheet, String picture) {
        try {
            return (Integer) Class.forName("ModLoader").getMethod("addOverride", String.class, String.class)
                    .invoke(null, sheet, picture);
        } catch (ClassNotFoundException none) {
            try {
                return place(sheet, picture);
            } catch (Exception error) {
                throw new IllegalStateException("1.2.5 bridge: the picture " + picture + " in " + sheet, error);
            }
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("1.2.5 bridge: the picture " + picture + " in " + sheet, error);
        }
    }

    private static int place(String sheet, String picture) throws Exception {
        TextureManager textures = ModLoader.getMinecraftInstance().textureManager;
        BufferedImage all = ModLoader.loadImage(textures, sheet);
        int size = all.getWidth() / 16;
        for (int sprite = 255; sprite >= 0; sprite--) {
            if (!TAKEN.contains(sheet + sprite) && empty(all, sprite % 16 * size, sprite / 16 * size, size)) {
                TAKEN.add(sheet + sprite);
                textures.addDynamicTexture(new Still(sprite, sheet.equals("/terrain.png") ? 0 : 1, ModLoader.loadImage(textures, picture)));
                return sprite;
            }
        }
        throw new IllegalStateException("1.2.5 bridge: " + sheet + " has no free place for " + picture);
    }

    private static boolean empty(BufferedImage sheet, int x, int y, int size) {
        for (int i = 0; i < size * size; i++) {
            if (sheet.getRGB(x + i % size, y + i / size) >>> 24 != 0) {
                return false;
            }
        }
        return true;
    }
}
