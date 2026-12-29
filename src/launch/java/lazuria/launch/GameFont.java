package lazuria.launch;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;

/** The game's own letters, read from the player's JAR: 16 by 16 cells of 8 pixels, each letter as wide as it is drawn. */
final class GameFont {
    static final int LINE = 10;
    private final BufferedImage sheet;
    private final String letters;
    private final int[] widths = new int[256];

    /** {@code letters}: what the game's {@code font.txt} names from cell 32 on. */
    GameFont(BufferedImage sheet, String letters) {
        this.sheet = sheet;
        this.letters = letters;
        for (int cell = 0; cell < 256; cell++) {
            int last = 7;
            while (last >= 0 && empty(cell, last)) {
                last--;
            }
            widths[cell] = cell == 32 ? 4 : last + 2;
        }
    }

    private boolean empty(int cell, int column) {
        for (int row = 0; row < 8; row++) {
            if (sheet.getRGB(cell % 16 * 8 + column, cell / 16 * 8 + row) >>> 24 != 0) {
                return false;
            }
        }
        return true;
    }

    private int cell(char letter) {
        int at = letters.indexOf(letter);
        return at < 0 ? '?' : at + 32;
    }

    int width(String text) {
        int out = 0;
        for (char letter : text.toCharArray()) {
            out += widths[cell(letter)];
        }
        return out;
    }

    /** Draws a line with the game's shadow, a quarter as bright, one pixel down and right. */
    void draw(Graphics2D on, String text, int x, int y, int color) {
        line(on, text, x + 1, y + 1, (color & 0xFCFCFC) >> 2);
        line(on, text, x, y, color);
    }

    private void line(Graphics2D on, String text, int x, int y, int color) {
        int at = x;
        for (char letter : text.toCharArray()) {
            int cell = cell(letter);
            on.drawImage(tinted(cell, color), at, y, null);
            at += widths[cell];
        }
    }

    private BufferedImage tinted(int cell, int color) {
        BufferedImage out = new BufferedImage(8, 8, BufferedImage.TYPE_INT_ARGB);
        for (int i = 0; i < 64; i++) {
            int pixel = sheet.getRGB(cell % 16 * 8 + i % 8, cell / 16 * 8 + i / 8);
            out.setRGB(i % 8, i / 8, pixel & 0xFF000000 | color);
        }
        return out;
    }

    /** Breaks a text into lines no wider than given; a line end stays one. */
    List<String> wrap(String text, int width) {
        List<String> out = new ArrayList<>();
        for (String part : text.split("\n", -1)) {
            String line = "";
            for (String word : part.split(" ")) {
                String longer = line.isEmpty() ? word : line + " " + word;
                if (!line.isEmpty() && width(longer) > width) {
                    out.add(line);
                    longer = word;
                }
                while (longer.length() > 1 && width(longer) > width) {
                    int cut = 1;
                    while (cut < longer.length() && width(longer.substring(0, cut + 1)) <= width) {
                        cut++;
                    }
                    out.add(longer.substring(0, cut));
                    longer = longer.substring(cut);
                }
                line = longer;
            }
            out.add(line);
        }
        return out;
    }

    /** The text, cut with dots when it is wider than given. */
    String fit(String text, int width) {
        String out = text;
        while (width(out) > width) {
            out = out.replaceFirst(".(\\.\\.\\.)?$", "").replaceFirst("\\.+$", "") + "...";
        }
        return out;
    }
}
