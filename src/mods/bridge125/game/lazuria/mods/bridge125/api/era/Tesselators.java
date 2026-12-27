package lazuria.mods.bridge125.api.era;

import lazuria.hooks.b173.Access;
import net.minecraft.client.render.vertex.Tesselator;

/**
 * 1.2.5's {@code Tesselator} members Beta declares differently or lacks. 1.2.5 draws a vertex's light
 * from a light map coordinate ({@code setBrightness}) apart from its colour; Beta has no light map,
 * so a 1.2.5 class's colour is drawn times the light's colour factor ({@link Lights#factor}),
 * whichever of the two it sets first. A 1.2.5 class's {@code begin} drops the light: with none set
 * its colours go to Beta as they are.
 */
public final class Tesselators {
    private static float light = 1.0F;
    private static final float[] RGBA = {1.0F, 1.0F, 1.0F, 1.0F};
    private static boolean colored;

    private Tesselators() {
    }

    /**
     * {@code end()}: Beta draws the buffer and returns nothing; 1.2.5 also returns the size of the
     * drawn buffer in bytes (four per int of vertex data), read before the draw clears it.
     */
    public static int end(Tesselator tesselator) {
        int ints = (Integer) Access.tesselator_index(tesselator);
        tesselator.end();
        return ints * 4;
    }

    /** 1.2.5's {@code setBrightness(packed)}: the light the next vertices are drawn with. */
    public static void brightness(Tesselator tesselator, int packed) {
        light = Lights.factor(packed);
        if (colored) {
            apply(tesselator);
        }
    }

    /**
     * 1.2.5's {@code setNormal(x, y, z)}. Beta packs the three as signed bytes: a full x overflows to its opposite, and
     * a negative one covers those after it, so a surface facing that way is dark (a RedPower timer's torches).
     */
    public static void normal(Tesselator tesselator, float x, float y, float z) {
        tesselator.normal(x, y, z);
        int packed = packed(x, y, z);
        if (x != 0 || (packed & 0x808080) != 0) {
            Access.tesselator_normals_set(tesselator, packed);
        }
    }

    static int packed(float x, float y, float z) {
        return (byte) (int) (x * 127.0F) & 255 | ((byte) (int) (y * 127.0F) & 255) << 8 | ((byte) (int) (z * 127.0F) & 255) << 16;
    }

    public static void begin(Tesselator tesselator) {
        light = 1.0F;
        colored = false;
        tesselator.begin();
    }

    public static void begin(Tesselator tesselator, int mode) {
        light = 1.0F;
        colored = false;
        tesselator.begin(mode);
    }

    public static void color(Tesselator tesselator, float r, float g, float b) {
        color(tesselator, r, g, b, 1.0F);
    }

    public static void color(Tesselator tesselator, float r, float g, float b, float a) {
        keep(r, g, b, a);
        if (light == 1.0F) {
            tesselator.color(r, g, b, a);
        } else {
            apply(tesselator);
        }
    }

    public static void color(Tesselator tesselator, int r, int g, int b) {
        color(tesselator, r, g, b, 255);
    }

    public static void color(Tesselator tesselator, int r, int g, int b, int a) {
        keep(r / 255.0F, g / 255.0F, b / 255.0F, a / 255.0F);
        if (light == 1.0F) {
            tesselator.color(r, g, b, a);
        } else {
            apply(tesselator);
        }
    }

    public static void color(Tesselator tesselator, int rgb) {
        color(tesselator, rgb >> 16 & 0xFF, rgb >> 8 & 0xFF, rgb & 0xFF);
    }

    public static void color(Tesselator tesselator, int rgb, int a) {
        color(tesselator, rgb >> 16 & 0xFF, rgb >> 8 & 0xFF, rgb & 0xFF, a);
    }

    private static void keep(float r, float g, float b, float a) {
        RGBA[0] = r;
        RGBA[1] = g;
        RGBA[2] = b;
        RGBA[3] = a;
        colored = true;
    }

    private static void apply(Tesselator tesselator) {
        tesselator.color(RGBA[0] * light, RGBA[1] * light, RGBA[2] * light, RGBA[3]);
    }
}
