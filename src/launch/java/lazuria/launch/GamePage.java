package lazuria.launch;

import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;

/** One question, or a text to read: a button under the text for each answer. All places are in the game's pixels. */
class GamePage {
    static final String CLOSE = "Close the Game";
    /** Takes the answers once the player is done; null when the player closes the game. */
    protected final Consumer<List<Question.Answer>> done;
    private final List<Rectangle> places = new ArrayList<>();
    private final List<Runnable> clicks = new ArrayList<>();
    private final Question question;

    GamePage(Question question, Consumer<List<Question.Answer>> done) {
        this.question = question;
        this.done = done;
    }

    /** The page for some questions: one alone has the screen, more are a list. */
    static GamePage of(List<Question> questions, Consumer<List<Question.Answer>> done) {
        return questions.size() == 1 ? new GamePage(questions.get(0), done) : new QuestionList(questions, done);
    }

    final void paint(Graphics2D on, GameLook look, int width, int height, Point mouse) {
        places.clear();
        clicks.clear();
        draw(on, look, width, height, mouse);
    }

    void draw(Graphics2D on, GameLook look, int width, int height, Point mouse) {
        look.dirt(on, new Rectangle(0, 0, width, height), 64);
        boolean asks = !question.answers.isEmpty();
        int column = Math.min(width - 40, 360);
        List<String> text = look.font.wrap(question.text, column);
        int tall = 20 + text.size() * GameFont.LINE + (asks ? 8 + question.answers.size() * 36 : 0);
        int y = Math.max(10, (height - 34 - tall) / 2);
        look.center(on, question.title, width / 2, y, GameLook.WHITE);
        y += 20;
        for (String line : text) {
            if (asks) {
                look.center(on, line, width / 2, y, GameLook.GREY);
            } else {
                look.font.draw(on, line, (width - column) / 2, y, GameLook.GREY);
            }
            y += GameFont.LINE;
        }
        y += 8;
        for (Question.Answer answer : question.answers) {
            button(on, look, new Rectangle(width / 2 - 100, y, 200, 20), answer.label, mouse, state(answer, null),
                    () -> done.accept(Collections.singletonList(answer)));
            look.center(on, look.font.fit(detail(answer), width - 20), width / 2, y + 22, answer.refused == null ? GameLook.DARK : 0xFF5555);
            y += 36;
        }
        button(on, look, new Rectangle(width / 2 - 100, height - 28, 200, 20), CLOSE, mouse, GameLook.State.IDLE, () -> done.accept(null));
    }

    static String detail(Question.Answer answer) {
        return answer.refused == null ? answer.detail : "Cannot be chosen: " + answer.refused;
    }

    static GameLook.State state(Question.Answer answer, Question.Answer chosen) {
        return answer.refused != null ? GameLook.State.OFF : answer == chosen ? GameLook.State.CHOSEN : GameLook.State.IDLE;
    }

    /** Draws a button and notes what a click on it does; one that is off does nothing. */
    final void button(Graphics2D on, GameLook look, Rectangle at, String label, Point mouse, GameLook.State state, Runnable click) {
        look.button(on, at, label, state, state != GameLook.State.OFF && at.contains(mouse));
        if (state != GameLook.State.OFF) {
            places.add(at);
            clicks.add(click);
        }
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
