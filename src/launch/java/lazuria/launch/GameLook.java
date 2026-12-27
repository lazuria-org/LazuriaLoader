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
    private final java.util.Map<String, BufferedImage> pictures = new java.util.HashMap<>();
    private final java.util.function.Function<String, BufferedImage> icon;

    /** How a button looks: it cannot be clicked, it can, it is the one chosen. */
    enum State { OFF, IDLE, CHOSEN }

    /** {@code mods}: the game folder the answers' archives are in. */
    GameLook(File game, java.nio.file.Path mods) throws IOException {
        icon = archive -> {
            BufferedImage own = archive.isEmpty() || mods == null ? null : ModIcon.of(mods.resolve(archive));
            return own != null ? own : new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
        };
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

    /**
     * A card for an answer: the mod's picture, or its first letter on a color of its own, its name and one line. The one
     * chosen has a green edge and a tick; the others of its question fade.
     */
    void card(Graphics2D on, Rectangle at, Question.Answer answer, State state, boolean mouse, boolean faded) {
        on.setColor(new Color(0, 0, 0, state == State.CHOSEN || mouse ? 170 : 120));
        on.fill(at);
        on.setColor(new Color(state == State.CHOSEN ? 0x80FF20 : mouse ? 0xFFFFFF : 0x4A4A4A));
        on.drawRect(at.x, at.y, at.width - 1, at.height - 1);
        BufferedImage picture = pictures.computeIfAbsent(answer.archive, k -> icon.apply(k));
        if (picture.getWidth() > 1) {
            on.drawImage(picture, at.x + 5, at.y + 5, 20, 20, null);
        } else {
            on.setColor(Color.getHSBColor((answer.name.hashCode() & 0xFF) / 256F, 0.45F, 0.5F));
            on.fillRect(at.x + 5, at.y + 5, 20, 20);
            center(on, answer.name.isEmpty() ? "?" : answer.name.substring(0, 1).toUpperCase(java.util.Locale.ROOT), at.x + 16, at.y + 11, WHITE);
        }
        int room = at.width - 34 - (state == State.CHOSEN ? 12 : 0);
        font.draw(on, font.fit(answer.name, room), at.x + 30, at.y + 6, faded ? DARK : WHITE);
        font.draw(on, font.fit(answer.note, at.width - 34), at.x + 30, at.y + 17, state == State.OFF ? 0xFF5555 : faded ? 0x606060 : DARK);
        if (state == State.CHOSEN) {
            on.setColor(new Color(0x80FF20));
            for (int i = 0; i < 7; i++) { // a tick: two steps down, four up
                on.fillRect(at.x + at.width - 13 + i, at.y + 9 + (i < 2 ? i : 4 - i), 1, 2);
            }
        }
        if (faded) {
            on.setColor(new Color(0, 0, 0, 110));
            on.fillRect(at.x + 5, at.y + 5, 20, 20);
        }
    }

    /** A button of at most 400 by 20: the two ends of the game's own, side by side. */
    void button(Graphics2D on, Rectangle at, String label, State state, boolean mouse) {
        int row = 46 + 20 * (state == State.OFF ? 0 : state == State.CHOSEN || mouse ? 2 : 1);
        int half = at.width / 2;
        on.drawImage(widgets, at.x, at.y, at.x + half, at.y + 20, 0, row, half, row + 20, null);
        on.drawImage(widgets, at.x + half, at.y, at.x + at.width, at.y + 20, 200 - (at.width - half), row, 200, row + 20, null);
        String text = state == State.CHOSEN ? "> " + font.fit(label, at.width - 34) + " <" : font.fit(label, at.width - 10);
        center(on, text, at.x + half, at.y + 6, state == State.OFF ? GREY : state == State.CHOSEN || mouse ? 0xFFFFA0 : 0xE0E0E0);
    }
}
