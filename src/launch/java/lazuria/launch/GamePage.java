package lazuria.launch;

import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** A text to read and a button that closes the game. All places are in the game's pixels. */
class GamePage {
    /** Takes the answers once the player is done; null when the player closes the game. */
    protected final Consumer<List<Question.Answer>> done;
    private final List<Rectangle> places = new ArrayList<>();
    private final List<Runnable> clicks = new ArrayList<>();
    private final Question text;

    GamePage(Question text, Consumer<List<Question.Answer>> done) {
        this.text = text;
        this.done = done;
    }

    final void paint(Graphics2D on, GameLook look, int width, int height, Point mouse) {
        places.clear();
        clicks.clear();
        draw(on, look, width, height, mouse);
    }

    void draw(Graphics2D on, GameLook look, int width, int height, Point mouse) {
        look.dirt(on, new Rectangle(0, 0, width, height), 64);
        int column = Math.min(width - 40, 340);
        int left = (width - column) / 2;
        int foot = height - 28 - 24 * text.answers.size();
        List<String> title = look.font.wrap(text.title, column);
        List<String> lines = new ArrayList<>();
        for (String line : text.text.split("\n")) {
            lines.addAll(look.font.wrap(line, column));
        }
        List<String> other = text.other.isEmpty() ? new ArrayList<>() : look.font.wrap(text.other, column);
        int rows = title.size() + 1 + lines.size() + (other.isEmpty() ? 0 : 1 + other.size());
        int y = Math.max(10, (foot - 6 - rows * GameFont.LINE) / 2);
        for (String line : title) {
            look.center(on, line, width / 2, y, GameLook.WHITE);
            y += GameFont.LINE;
        }
        y = write(on, look, lines, left, y + GameFont.LINE, GameLook.GREY);
        write(on, look, other, left, y + GameFont.LINE, GameLook.DARK);
        for (Question.Answer answer : text.answers) {
            button(on, look, new Rectangle(left, foot, column, 20), answer.name, mouse, GameLook.State.IDLE,
                    () -> done.accept(java.util.Collections.singletonList(answer)));
            foot += 24;
        }
        button(on, look, new Rectangle(left, height - 28, column, 20), "Quit", mouse, GameLook.State.IDLE,
                () -> done.accept(null));
    }

    private static int write(Graphics2D on, GameLook look, List<String> lines, int left, int y, int colour) {
        for (String line : lines) {
            look.font.draw(on, line, left, y, colour);
            y += GameFont.LINE;
        }
        return y;
    }

    /** Draws a button and notes what a click on it does; one that is off does nothing. */
    final void button(Graphics2D on, GameLook look, Rectangle at, String label, Point mouse, GameLook.State state, Runnable click) {
        look.button(on, at, label, state, state != GameLook.State.OFF && at.contains(mouse));
        if (state != GameLook.State.OFF) {
            place(at, click);
        }
    }

    final void place(Rectangle at, Runnable click) {
        places.add(at);
        clicks.add(click);
    }

    void press(Point mouse) {
        for (int i = 0; i < places.size(); i++) {
            if (places.get(i).contains(mouse)) {
                clicks.get(i).run();
                return;
            }
        }
    }

    void drag(Point mouse) {
    }

    void wheel(int turns) {
    }
}
