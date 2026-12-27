package lazuli.loader.adapter.bridge125.api.era;

import net.minecraft.client.render.model.ModelPart;

/**
 * 1.2.5's model part members Beta's part lacks. A part a 1.2.5 class builds is the bridge's
 * {@link ModelPiece}, which has them; a part Beta built (one of a Beta model's) has one box drawn
 * from a 64x32 texture, and asking it for 1.2.5's members stops the game, naming the part.
 */
public final class Pieces {
    private Pieces() {
    }

    public static ModelPart setTextureSize(ModelPart part, int width, int height) {
        return piece(part).setTextureSize(width, height);
    }

    public static ModelPart setTextureOffset(ModelPart part, int u, int v) {
        return piece(part).setTextureOffset(u, v);
    }

    public static ModelPart addBox(ModelPart part, float x, float y, float z, int w, int h, int d) {
        piece(part).addBox(x, y, z, w, h, d);
        return part;
    }

    public static void addChild(ModelPart part, ModelPart child) {
        piece(part).addChild(child);
    }

    /** 1.2.5's {@code addBox(name, x, y, z, w, h, d)}: a box at the model's texture offset for that name. */
    public static ModelPart addBox(ModelPart part, String name, float x, float y, float z, int w, int h, int d) {
        return piece(part).addBox(name, x, y, z, w, h, d);
    }

    /** 1.2.5's {@code cubeList}, 1.2.5's own boxes. */
    public static java.util.List<Object> boxes(ModelPart part) {
        return piece(part).cubes();
    }

    /** 1.2.5's {@code childModels}, {@code null} until a child is added. */
    public static java.util.List<ModelPart> children(ModelPart part) {
        return piece(part).children();
    }

    /** 1.2.5's {@code boxName}. */
    public static String name(ModelPart part) {
        return piece(part).name();
    }

    /** 1.2.5's {@code textureWidth} and {@code textureHeight}: a Beta part's texture is 64x32. */
    public static float textureWidth(ModelPart part) {
        return part instanceof ModelPiece ? ((ModelPiece) part).textureWidth() : 64;
    }

    public static float textureHeight(ModelPart part) {
        return part instanceof ModelPiece ? ((ModelPiece) part).textureHeight() : 32;
    }

    private static final ThreadLocal<float[]> QUAD = new ThreadLocal<>();

    /** 1.2.5's {@code TexturedQuad(..., width, height)}: the texture size its corners are scaled to once built. */
    public static void quadSize(float width, float height) {
        QUAD.set(new float[] {width, height});
    }

    /** Beta's {@code Polygon} took the corners for a 64x32 texture: they are scaled to the size given. */
    public static void quadMade(Object quad) {
        float[] size = QUAD.get();
        QUAD.remove();
        for (net.minecraft.client.render.model.Vertex corner : ((net.minecraft.client.render.model.Polygon) quad)
                .vertices) {
            corner.u = corner.u * 64.0F / size[0];
            corner.v = corner.v * 32.0F / size[1];
        }
    }

    private static ModelPiece piece(ModelPart part) {
        if (part instanceof ModelPiece) {
            return (ModelPiece) part;
        }
        throw new IllegalStateException("1.2.5 bridge: " + part + " is a Beta 1.7.3 model part, which holds one box"
                + " drawn from a 64x32 texture; it has no 1.2.5 part members");
    }
}
