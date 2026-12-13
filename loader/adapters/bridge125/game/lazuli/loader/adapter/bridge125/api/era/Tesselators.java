package lazuli.loader.adapter.bridge125.api.era;

import lazuli.loader.hooks.b173.Access;
import net.minecraft.client.render.vertex.Tesselator;

/** 1.2.5's {@code Tesselator} members Beta declares differently. */
public final class Tesselators {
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
}
