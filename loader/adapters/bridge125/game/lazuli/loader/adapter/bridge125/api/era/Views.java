package lazuli.loader.adapter.bridge125.api.era;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.particle.Particle;
import net.minecraft.client.options.GameOptions;
import net.minecraft.client.render.TextRenderer;

/**
 * 1.2.5's client view members Beta lacks or keeps in another shape: the field of view setting, the camera's
 * perspective as a number, the font's line height, the enchanting table's font and a particle's colour.
 */
public final class Views {
    /** 1.2.5's line height of its font, which a 1.2.5 screen spaces its lines by. */
    private static final int FONT_HEIGHT = 9;
    /** The enchanting font's sheet, put on the class path from the player's 1.2.5 JAR. */
    private static final String ALTERNATE = "/lazuli/bridge125/v125/alternate.png";
    private static float fov;
    private static TextRenderer enchanting;
    private static List<Field> colour;

    private Views() {
    }

    /**
     * 1.2.5's {@code GameSettings.fovSetting}: 0 (normal) until a mod sets it. Beta has no such setting and draws
     * at its own field of view, so a mod's value is kept and read back.
     */
    public static synchronized float fov(GameOptions options) {
        return fov;
    }

    public static synchronized void fov(GameOptions options, float value) {
        fov = value;
    }

    /** 1.2.5's {@code thirdPersonView}: Beta's third person flag, as 0 (first person) or 1. */
    public static int perspective(GameOptions options) {
        return options.perspective ? 1 : 0;
    }

    public static void perspective(GameOptions options, int view) {
        options.perspective = view != 0;
    }

    /** 1.2.5's {@code FontRenderer.FONT_HEIGHT}. */
    public static int fontHeight(TextRenderer font) {
        return FONT_HEIGHT;
    }

    /** 1.2.5's {@code Minecraft.standardGalacticFontRenderer}: Beta's font drawn from 1.2.5's enchanting sheet. */
    public static synchronized TextRenderer enchantingFont(Minecraft game) {
        if (enchanting == null) {
            enchanting = new TextRenderer(game.options, ALTERNATE, game.textureManager);
        }
        return enchanting;
    }

    /** 1.2.5's {@code EntityFX.setRBGColorF(red, green, blue)}: Beta's particle keeps its colour protected. */
    public static void setColor(Particle particle, float red, float green, float blue) {
        List<Field> fields = colour();
        try {
            fields.get(0).setFloat(particle, red);
            fields.get(1).setFloat(particle, green);
            fields.get(2).setFloat(particle, blue);
        } catch (IllegalAccessException error) {
            throw new IllegalStateException("1.2.5 bridge: a particle's colour", error);
        }
    }

    public static void setColorSuper(Particle particle, float red, float green, float blue) {
        setColor(particle, red, green, blue);
    }

    /** Beta's particle declares its red, green and blue last among its instance floats. */
    private static synchronized List<Field> colour() {
        if (colour == null) {
            List<Field> floats = new ArrayList<>();
            for (Field field : Particle.class.getDeclaredFields()) {
                if (field.getType() == float.class && !java.lang.reflect.Modifier.isStatic(field.getModifiers())) {
                    field.setAccessible(true);
                    floats.add(field);
                }
            }
            colour = new ArrayList<>(floats.subList(floats.size() - 3, floats.size()));
        }
        return colour;
    }

    /** 1.2.5's {@code EntityFX.getParticleTextureIndex()}: Beta keeps the sprite protected. */
    public static int sprite(Particle particle) {
        return (Integer) lazuli.loader.hooks.b173.Access.particle_sprite(particle);
    }

    public static int spriteSuper(Particle particle) {
        return sprite(particle);
    }
}
