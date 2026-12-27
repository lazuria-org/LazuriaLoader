package lazuria.launch;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipFile;
import javax.imageio.ImageIO;

/** The dirt, the buttons and the letters of the game, read from the player's own JAR and drawn as the game draws them. */
final class GameLook {
    static final int WHITE = 0xFFFFFF;
    static final int GREY = 0xA0A0A0;
    static final int DARK = 0x808080;
    final GameFont font;
    private final BufferedImage dirt;
    private final BufferedImage widgets;

    /** How a button looks: it cannot be clicked, it can, it is the one chosen. */
    enum State { OFF, IDLE, CHOSEN }

    GameLook(File game) throws IOException {
        try (ZipFile jar = new ZipFile(game)) {
            dirt = image(jar, "gui/background.png");
            widgets = image(jar, "gui/gui.png");
            StringBuilder letters = new StringBuilder();
            byte[] names = Resolve.text(jar, jar.getEntry("font.txt")).getBytes(StandardCharsets.ISO_8859_1);
            for (String line : new String(names, StandardCharsets.UTF_8).split("\r?\n")) {
                letters.append(line.startsWith("#") ? "" : line);
            }
            font = new GameFont(image(jar, "font/default.png"), letters.toString());
        }
    }

    private static BufferedImage image(ZipFile jar, String name) throws IOException {
        if (jar.getEntry(name) == null) {
            throw new IOException(name + " is not in " + jar.getName());
        }
        BufferedImage read = ImageIO.read(jar.getInputStream(jar.getEntry(name)));
        BufferedImage out = new BufferedImage(read.getWidth(), read.getHeight(), BufferedImage.TYPE_INT_ARGB);
        out.createGraphics().drawImage(read, 0, 0, null);
        return out;
    }

    /** Fills a part of the screen with dirt, {@code light} of 255 as bright as it is. */
    void dirt(Graphics2D on, Rectangle part, int light) {
        java.awt.Shape before = on.getClip();
        on.clip(part);
        for (int x = 0; x < part.x + part.width; x += 32) {
            for (int y = 0; y < part.y + part.height; y += 32) {
                on.drawImage(dirt, x, y, 32, 32, null);
            }
        }
        on.setColor(new Color(0, 0, 0, 255 - light));
        on.fill(part);
        on.setClip(before);
    }

    void center(Graphics2D on, String line, int middle, int y, int color) {
        font.draw(on, line, middle - font.width(line) / 2, y, color);
    }

    /** A button of at most 200 by 20: the two ends of the game's own, side by side. */
    void button(Graphics2D on, Rectangle at, String label, State state, boolean mouse) {
        int row = 46 + 20 * (state == State.OFF ? 0 : state == State.CHOSEN || mouse ? 2 : 1);
        int half = at.width / 2;
        on.drawImage(widgets, at.x, at.y, at.x + half, at.y + 20, 0, row, half, row + 20, null);
        on.drawImage(widgets, at.x + half, at.y, at.x + at.width, at.y + 20, 200 - (at.width - half), row, 200, row + 20, null);
        String text = state == State.CHOSEN ? "> " + font.fit(label, at.width - 34) + " <" : font.fit(label, at.width - 10);
        center(on, text, at.x + half, at.y + 6, state == State.OFF ? GREY : state == State.CHOSEN || mouse ? 0xFFFFA0 : 0xE0E0E0);
    }
}
