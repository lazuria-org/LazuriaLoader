package lazuli.loader.adapter.bridge125.api.era;

import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.render.model.Model;
import net.minecraft.entity.Entity;

/**
 * 1.2.5's {@code ModelBase.render(entity, ...)} on Beta, whose {@code Model.render} takes no entity.
 * The entity being drawn is recorded where Beta's entity render dispatcher starts drawing one (the
 * loader's patch, {@code RenderSites}) and where a 1.2.5 class draws a model with an entity. A mod
 * model's 1.2.5 {@code render} is reached through the Beta {@code render} the loader adds to its class
 * ({@code OverrideAdapters}), which passes it the recorded entity. 1.2.5's model texture size
 * ({@code textureWidth}, {@code textureHeight}) is kept per model.
 */
public final class EntityModels {
    private static final Map<Model, int[]> SIZES = new WeakHashMap<>();
    private static Entity drawing;

    private EntityModels() {
    }

    /** The entity being drawn, or {@code null} (a block entity's model, an item). */
    public static Entity entity() {
        return drawing;
    }

    /** Beta's dispatcher starts drawing {@code entity}. */
    public static void drawing(Entity entity) {
        drawing = entity;
    }

    /** 1.2.5's {@code render(entity, ...)} on a model: Beta's {@code render}, with the entity recorded. */
    public static void render(Model model, Entity entity, float walk, float speed, float bob, float yaw, float pitch,
            float scale) {
        Entity before = drawing;
        drawing = entity;
        try {
            model.render(walk, speed, bob, yaw, pitch, scale);
        } finally {
            drawing = before;
        }
    }

    /** {@code super.render(entity, ...)} reaching 1.2.5's {@code ModelBase}, which draws nothing. */
    public static void renderSuper(Model model, Entity entity, float walk, float speed, float bob, float yaw,
            float pitch, float scale) {
    }

    /** 1.2.5's {@code ModelBase.textureWidth}, 64 until set. */
    public static int textureWidth(Model model) {
        return size(model)[0];
    }

    public static void textureWidth(Model model, int width) {
        size(model)[0] = width;
    }

    /** 1.2.5's {@code ModelBase.textureHeight}, 32 until set. */
    public static int textureHeight(Model model) {
        return size(model)[1];
    }

    public static void textureHeight(Model model, int height) {
        size(model)[1] = height;
    }

    private static final Map<Model, Map<String, int[]>> OFFSETS = new WeakHashMap<>();

    /** 1.2.5's {@code ModelBase.setTextureOffset(name, u, v)}: where a named box's texture starts. */
    public static synchronized void setTextureOffset(Model model, String name, int u, int v) {
        OFFSETS.computeIfAbsent(model, key -> new java.util.HashMap<>()).put(name, new int[] {u, v});
    }

    /** The texture offset the model keeps for a named box; a name it has none for stops the game, naming it. */
    public static synchronized int[] textureOffset(Model model, String name) {
        Map<String, int[]> kept = model == null ? null : OFFSETS.get(model);
        int[] offset = kept == null ? null : kept.get(name);
        if (offset == null) {
            throw new IllegalStateException("1.2.5 bridge: the model " + model + " has no texture offset for " + name);
        }
        return offset;
    }

    private static int[] size(Model model) {
        return SIZES.computeIfAbsent(model, key -> new int[] {64, 32});
    }
}
