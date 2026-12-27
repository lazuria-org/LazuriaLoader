package lazuria.launch;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;

/**
 * Many questions on one screen, as the game lists its worlds: a line and a row of buttons for each, a bar when they do
 * not fit, and a button that starts the game once each has its answer.
 */
final class QuestionList extends GamePage {
    private static final int TOP = 32;
    private static final int FOOT = 64;
    private static final int ROW = 38;
    private final List<Question> questions;
    private final Question.Answer[] chosen;
    private int scroll;
    private int most;
    private Rectangle bar = new Rectangle();

    QuestionList(List<Question> questions, Consumer<List<Question.Answer>> done) {
        super(null, done);
        this.questions = questions;
        this.chosen = new Question.Answer[questions.size()];
    }

    @Override
    void draw(Graphics2D on, GameLook look, int width, int height, Point mouse) {
        Rectangle list = new Rectangle(0, TOP, width, height - TOP - FOOT);
        look.dirt(on, new Rectangle(0, 0, width, height), 64);
        look.dirt(on, list, 32);
        most = Math.max(0, questions.size() * ROW + 4 - list.height);
        scroll = Math.max(0, Math.min(scroll, most));
        int wide = Math.min(width - 30, 380);
        int left = (width - wide) / 2;
        Point inside = list.contains(mouse) ? mouse : new Point(-1, -1);
        String about = "Click the one that should run. Your answers are kept in lazuria.toml, in the game folder.";
        java.awt.Shape before = on.getClip();
        on.clip(list);
        for (int i = 0; i < questions.size(); i++) {
            int y = TOP + 4 + i * ROW - scroll;
            if (y + ROW < TOP || y > height - FOOT) {
                continue;
            }
            Question question = questions.get(i);
            look.font.draw(on, look.font.fit(question.brief, wide), left, y, chosen[i] == null ? GameLook.WHITE : GameLook.DARK);
            int count = question.answers.size();
            int each = Math.min(200, (wide - 4 * (count - 1)) / count);
            for (int j = 0; j < count; j++) {
                Question.Answer answer = question.answers.get(j);
                Rectangle at = new Rectangle(left + j * (each + 4), y + 11, each, 20);
                int row = i;
                button(on, look, at, answer.label, inside, state(answer, chosen[i]), () -> chosen[row] = answer);
                about = at.contains(inside) && !detail(answer).isEmpty() ? detail(answer) : about;
            }
        }
        on.setClip(before);
        edges(on, list);
        bar(on, list, left + wide + 5);
        look.center(on, questions.size() + " choices before the game starts", width / 2, 12, GameLook.WHITE);
        List<String> note = look.font.wrap(about, width - 20);
        for (int i = 0; i < Math.min(2, note.size()); i++) {
            look.center(on, note.get(i), width / 2, height - FOOT + 9 + i * GameFont.LINE, GameLook.GREY);
        }
        long open = open();
        button(on, look, new Rectangle(width / 2 - 154, height - 28, 150, 20), open == 0 ? "Start the Game" : open + " left to choose",
                mouse, open == 0 ? GameLook.State.IDLE : GameLook.State.OFF, () -> {
                    List<Question.Answer> all = new ArrayList<>(Arrays.asList(chosen));
                    all.removeIf(java.util.Objects::isNull);
                    done.accept(all);
                });
        button(on, look, new Rectangle(width / 2 + 4, height - 28, 150, 20), CLOSE, mouse, GameLook.State.IDLE, () -> done.accept(null));
    }

    /** The questions with no answer yet, but those none of whose answers can be taken. */
    private long open() {
        long out = 0;
        for (int i = 0; i < chosen.length; i++) {
            out += chosen[i] == null && questions.get(i).answers.stream().anyMatch(a -> a.refused == null) ? 1 : 0;
        }
        return out;
    }

    /** The shadow the game draws where its lists go under the head and the foot. */
    private static void edges(Graphics2D on, Rectangle list) {
        for (int i = 0; i < 4; i++) {
            on.setColor(new Color(0, 0, 0, 200 - 50 * i));
            on.fillRect(0, list.y + i, list.width, 1);
            on.fillRect(0, list.y + list.height - 1 - i, list.width, 1);
        }
    }

    private void bar(Graphics2D on, Rectangle list, int x) {
        bar = new Rectangle(x, list.y, 6, list.height);
        if (most > 0) {
            int size = Math.max(16, list.height * list.height / (list.height + most));
            int y = list.y + (list.height - size) * scroll / most;
            on.setColor(Color.BLACK);
            on.fill(bar);
            on.setColor(new Color(GameLook.DARK));
            on.fillRect(x, y, 6, size);
            on.setColor(new Color(0xC0C0C0));
            on.fillRect(x, y, 5, size - 1);
        }
    }

    @Override
    void press(Point mouse) {
        boolean list = mouse.y >= bar.y && mouse.y < bar.y + bar.height;
        if (list || mouse.y > bar.y + bar.height + FOOT - 32) { // a row scrolled under the foot takes no click
            super.press(mouse);
        }
        drag(mouse);
    }

    @Override
    void drag(Point mouse) {
        if (most > 0 && new Rectangle(bar.x - 3, bar.y - 20, bar.width + 6, bar.height + 40).contains(mouse)) {
            scroll = most * (mouse.y - bar.y - 8) / Math.max(1, bar.height - 16);
        }
    }

    @Override
    void wheel(int turns) {
        scroll += turns * ROW / 2;
    }
}
