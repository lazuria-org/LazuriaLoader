package lazuria.multiplayer.game.joined;

import net.minecraft.client.Minecraft;
import net.minecraft.client.render.entity.EntityRenderDispatcher;

/**
 * Guest: what draws entities is ready before the first frame of its world (rule {@code guest.first-frames}). The game
 * gives it its textures as it first draws a world's entities, and draws none in a world's first two frames. A guest that
 * comes in on an item picks it up at once, its flight is drawn as a particle in those frames, and a client that had
 * drawn no world yet ended there with a NullPointerException.
 */
final class FirstFrames {
    private FirstFrames() {
    }

    static void ready(Minecraft mc) {
        EntityRenderDispatcher drawing = EntityRenderDispatcher.INSTANCE;
        if (drawing.textureManager == null && mc.player != null) {
            drawing.prepare(mc.world, mc.textureManager, mc.textRenderer, mc.player, mc.options, 1.0F);
        }
    }
}
