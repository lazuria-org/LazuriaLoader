package lazuli.loader.adapter.bridge125.api;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import net.minecraft.client.render.texture.DynamicTexture;

/**
 * ModLoader 1.2.5's {@code ModTextureStatic}, relocated: a still picture drawn into one sprite of the
 * terrain ({@code 0}) or item ({@code 1}) sheet, through Beta's dynamic textures. The picture is
 * scaled to the sheet's 16 by 16 sprite; with the 3D anaglyph option it is drawn in the same
 * colours Beta's own dynamic textures use there.
 */
public class ModTextureStatic extends DynamicTexture {
    private static final int SIDE = 16;
    private final int[] argb = new int[SIDE * SIDE];
    private boolean drawnAnaglyph;

    public ModTextureStatic(int sprite, int atlas, BufferedImage image) {
        this(sprite, 1, atlas, image);
    }

    /** {@code size} sprites across and down show the picture, as Beta's {@code replicate}. */
    public ModTextureStatic(int sprite, int size, int atlas, BufferedImage image) {
        super(sprite);
        this.atlas = atlas;
        this.replicate = size;
        BufferedImage scaled = new BufferedImage(SIDE, SIDE, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = scaled.createGraphics();
        g.drawImage(image, 0, 0, SIDE, SIDE, null);
        g.dispose();
        scaled.getRGB(0, 0, SIDE, SIDE, argb, 0, SIDE);
        fill();
    }

    @Override
    public void tick() {
        if (anaglyph != drawnAnaglyph) {
            fill();
        }
    }

    private void fill() {
        drawnAnaglyph = anaglyph;
        for (int i = 0; i < argb.length; i++) {
            int a = argb[i] >>> 24;
            int r = argb[i] >> 16 & 0xFF;
            int g = argb[i] >> 8 & 0xFF;
            int b = argb[i] & 0xFF;
            if (anaglyph) {
                int grey = r * 30;
                int red = (grey + g * 59 + b * 11) / 100;
                int green = (grey + g * 70) / 100;
                b = (grey + b * 70) / 100;
                r = red;
                g = green;
            }
            pixels[i * 4] = (byte) r;
            pixels[i * 4 + 1] = (byte) g;
            pixels[i * 4 + 2] = (byte) b;
            pixels[i * 4 + 3] = (byte) a;
        }
    }
}
