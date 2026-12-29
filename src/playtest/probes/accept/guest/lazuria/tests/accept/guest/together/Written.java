package lazuria.tests.accept.guest.together;

import net.minecraft.client.Minecraft;
import net.minecraft.client.render.TextRenderer;

/** The words a client's frame writes. */
final class Written extends TextRenderer {
    private final StringBuilder words = new StringBuilder();

    private Written(Minecraft mc) {
        super(mc.options, "/font/default.png", mc.textureManager);
    }

    @Override
    public void drawWithShadow(String text, int x, int y, int color) {
        words.append(words.length() == 0 ? "" : "|").append(text);
    }

    static String frame(Minecraft mc) {
        TextRenderer own = mc.textRenderer;
        Written written = new Written(mc);
        mc.textRenderer = written;
        try {
            mc.gameRenderer.render(1.0F);
        } finally {
            mc.textRenderer = own;
        }
        return written.words.toString();
    }
}
