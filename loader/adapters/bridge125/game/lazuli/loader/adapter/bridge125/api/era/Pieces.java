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

    private static ModelPiece piece(ModelPart part) {
        if (part instanceof ModelPiece) {
            return (ModelPiece) part;
        }
        throw new IllegalStateException("1.2.5 bridge: " + part + " is a Beta 1.7.3 model part, which holds one box"
                + " drawn from a 64x32 texture; it has no 1.2.5 part members");
    }
}
