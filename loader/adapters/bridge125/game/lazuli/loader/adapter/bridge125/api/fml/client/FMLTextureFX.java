package lazuli.loader.adapter.bridge125.api.fml.client;

import java.util.logging.Logger;
import lazuli.loader.adapter.bridge125.api.fml.common.FMLCommonHandler;
import net.minecraft.client.render.texture.DynamicTexture;

/**
 * Forge ModLoader's animated sprite whose drawing follows the texture pack's sprite size: a Beta dynamic
 * texture with FML's size fields. Beta's sheets have 16 by 16 sprites whatever the pack, so the sizes stay
 * 16 (and 256 pixels), and {@link #setup()} makes the 16 by 16 picture Beta uploads.
 */
public class FMLTextureFX extends DynamicTexture {
    private static final int SIDE = 16;
    public int tileSizeBase = SIDE;
    public int tileSizeSquare = SIDE * SIDE;
    public int tileSizeMask = SIDE - 1;
    public int tileSizeSquareMask = SIDE * SIDE - 1;
    public boolean errored;
    protected Logger log = FMLCommonHandler.instance().getFMLLogger();

    public FMLTextureFX(int sprite) {
        super(sprite);
    }

    /** FML's answer to a texture pack of another sprite size: Beta's packs keep 16, so only the picture is made anew. */
    public void onTextureDimensionsUpdate(int width, int height) {
        setErrored(false);
        setup();
    }

    public void setErrored(boolean errored) {
        this.errored = errored;
    }

    public boolean getErrored() {
        return errored;
    }

    /** A picture of the sprite's size, four bytes a pixel. */
    public void setup() {
        pixels = new byte[tileSizeSquare << 2];
    }
}
