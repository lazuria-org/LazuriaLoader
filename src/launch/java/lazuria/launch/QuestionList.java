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
 * The questions on one screen: for each a line that says what the mods share and a card for each answer, side by side,
 * in one column that the head and the buttons keep to. It scrolls when the questions do not fit, and the game starts
 * once each has its answer.
 */
final class QuestionList extends GamePage {
    private static final int TOP = 44;
    private static final int FOOT = 52;
    private static final int ROW = 50;
    private static final int GAP = 4;
    private final List<Question> questions;
    private final Question.Answer[] chosen;
    private final Runnable folder;
    private int scroll;
    private int most;
    private Rectangle bar = new Rectangle();

    /** {@code folder} opens the mods folder; null when it cannot be opened. */
    QuestionList(List<Question> questions, Runnable folder, Consumer<List<Question.Answer>> done) {
        super(null, done);
        this.questions = questions;
        this.folder = folder;
        this.chosen = new Question.Answer[questions.size()];
    }

    @Override
    void draw(Graphics2D on, GameLook look, int width, int height, Point mouse) {
        Rectangle list = new Rectangle(0, TOP, width, height - TOP - FOOT);
        look.dirt(on, new Rectangle(0, 0, width, height), 64);
        look.dirt(on, list, 32);
        int column = Math.min(width - 40, 340) / 6 * 6;
        int left = (width - column) / 2;
        int tall = questions.size() * ROW + 6;
        most = Math.max(0, tall - list.height);
        scroll = Math.max(0, Math.min(scroll, most));
        int first = TOP + (most > 0 ? 6 - scroll : (list.height - tall) / 2 + 6);
        Point inside = list.contains(mouse) ? mouse : new Point(-1, -1);
        String note = "Your picks are kept in lazuria.toml.";
        java.awt.Shape before = on.getClip();
        on.clip(list);
        for (int i = 0; i < questions.size(); i++) {
            int y = first + i * ROW;
            if (y + ROW < TOP || y > height - FOOT) {
                continue;
            }
            Question question = questions.get(i);
            look.font.draw(on, look.font.fit(question.text, column), left, y, GameLook.GREY);
            int count = question.answers.size();
            for (int j = 0; j < count; j++) {
                Question.Answer answer = question.answers.get(j);
                int from = left + j * (column + GAP) / count;
                Rectangle card = new Rectangle(from, y + 11, left + (j + 1) * (column + GAP) / count - GAP - from, 30);
                int row = i;
                card(on, look, card, answer, inside, chosen[i], () -> chosen[row] = answer);
                note = !card.contains(inside) ? note : answer.refused != null ? answer.refused : question.other;
            }
        }
        on.setClip(before);
        edges(on, list);
        bar(on, list, left + column + 6);
        look.center(on, questions.size() == 1 ? "Two mods clash" : "Some mods clash", width / 2, 12, GameLook.WHITE);
        look.center(on, questions.size() == 1 ? "Pick the one to keep" : "Pick the one to keep in each row",
                width / 2, 26, GameLook.DARK);
        look.center(on, look.font.fit(note, column), width / 2, height - FOOT + 9, GameLook.DARK);
        foot(on, look, new Rectangle(left, height - 28, column, 20), mouse);
    }

    /** Three buttons of one width under the column: start, open the folder, close. */
    private void foot(Graphics2D on, GameLook look, Rectangle column, Point mouse) {
        int wide = (column.width - 2 * GAP) / 3;
        long open = open();
        button(on, look, new Rectangle(column.x, column.y, wide, 20), open == 0 ? "Play" : open + " to pick", mouse,
                open == 0 ? GameLook.State.IDLE : GameLook.State.OFF, () -> {
                    List<Question.Answer> all = new ArrayList<>(Arrays.asList(chosen));
                    all.removeIf(java.util.Objects::isNull);
                    done.accept(all);
                });
        button(on, look, new Rectangle(column.x + wide + GAP, column.y, column.width - 2 * (wide + GAP), 20), "Mods Folder", mouse,
                folder == null ? GameLook.State.OFF : GameLook.State.IDLE, folder);
        button(on, look, new Rectangle(column.x + column.width - wide, column.y, wide, 20), "Quit", mouse, GameLook.State.IDLE,
                () -> done.accept(null));
    }

    private void card(Graphics2D on, GameLook look, Rectangle at, Question.Answer answer, Point mouse, Question.Answer picked, Runnable click) {
        GameLook.State state = answer.refused != null ? GameLook.State.OFF : answer == picked ? GameLook.State.CHOSEN : GameLook.State.IDLE;
        boolean faded = state == GameLook.State.OFF || picked != null && answer != picked;
        look.card(on, at, answer, state, state != GameLook.State.OFF && at.contains(mouse), faded);
        if (state != GameLook.State.OFF) {
            place(at, click);
        }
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
