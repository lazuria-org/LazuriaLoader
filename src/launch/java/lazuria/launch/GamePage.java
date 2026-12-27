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
        List<String> lines = look.font.wrap(text.text, column);
        int y = Math.max(10, (height - 54 - lines.size() * GameFont.LINE) / 2);
        look.center(on, text.title, width / 2, y, GameLook.WHITE);
        for (String line : lines) {
            look.font.draw(on, line, (width - column) / 2, y + 20, GameLook.GREY);
            y += GameFont.LINE;
        }
        button(on, look, new Rectangle((width - column) / 2, height - 28, column, 20), "Quit", mouse, GameLook.State.IDLE,
                () -> done.accept(null));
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
