package lazuria.launch;

import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.Point;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.SynchronousQueue;
import java.util.function.Function;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.SwingUtilities;

/**
 * A screen that looks like the game's before the game is there, in a window of its size. It asks the player what the
 * plan cannot decide ({@link Question}), one on its own ({@link GamePage}) or many in a list ({@link QuestionList}).
 */
public final class GameScreen extends JComponent {
    private static final long serialVersionUID = 1L;
    private static final List<Question.Answer> CLOSED = new ArrayList<>();
    private final transient GameLook look;
    private final transient SynchronousQueue<List<Question.Answer>> answered = new SynchronousQueue<>();
    private transient GamePage page = new GamePage(Question.notice("", ""), this::finish);
    private transient Point mouse = new Point(-1, -1);
    private transient JFrame window;

    GameScreen(File game) throws IOException {
        look = new GameLook(game);
        setPreferredSize(new Dimension(854, 480));
        MouseAdapter input = new MouseAdapter() {
            @Override
            public void mouseMoved(MouseEvent event) {
                at(event);
            }

            @Override
            public void mouseDragged(MouseEvent event) {
                page.drag(at(event));
            }

            @Override
            public void mousePressed(MouseEvent event) {
                page.press(at(event));
            }

            @Override
            public void mouseWheelMoved(MouseWheelEvent event) {
                at(event);
                page.wheel(event.getWheelRotation());
            }
        };
        addMouseListener(input);
        addMouseMotionListener(input);
        addMouseWheelListener(input);
    }

    private Point at(MouseEvent event) {
        mouse = new Point(event.getX() / scale(), event.getY() / scale());
        repaint();
        return mouse;
    }

    /**
     * Opens the window; null when there is no one to see it (no screen, a dedicated host, a test that turned it off with
     * {@code -Dlazuria.launch.ask=off}) or no game to draw it with.
     */
    static GameScreen open() {
        File game = JarModFinder.gameJar();
        if (GraphicsEnvironment.isHeadless() || "off".equals(System.getProperty("lazuria.launch.ask"))
                || "dedicated".equals(System.getProperty("lazuria.host.mode")) || game == null) {
            return null;
        }
        try {
            GameScreen out = new GameScreen(game);
            SwingUtilities.invokeAndWait(out::openWindow);
            return out;
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
        } catch (IOException | java.lang.reflect.InvocationTargetException | java.awt.AWTError broken) {
            System.err.println("[lazuria-loader] the screen could not be shown: " + broken);
        }
        return null;
    }

    /** Shows a text until the player closes it; false when there is no one to see it. */
    public static boolean notice(String title, String text) {
        GameScreen screen = open();
        if (screen == null) {
            return false;
        }
        screen.ask(Collections.singletonList(Question.notice(title, text)));
        screen.close();
        return true;
    }

    private void openWindow() {
        window = new JFrame("Minecraft - Lazuria Loader");
        window.setContentPane(this);
        window.setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        window.addWindowListener(new java.awt.event.WindowAdapter() {
            @Override
            public void windowClosing(java.awt.event.WindowEvent event) {
                finish(null);
            }
        });
        window.addKeyListener(new java.awt.event.KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent event) {
                if (event.getKeyCode() == KeyEvent.VK_ESCAPE) {
                    finish(null);
                }
            }
        });
        window.pack();
        window.setLocationRelativeTo(null);
        window.setVisible(true);
        window.toFront();
    }

    void close() {
        SwingUtilities.invokeLater(window::dispose);
    }

    /** Shows the questions and waits for the answers; null when the player closed the game. */
    List<Question.Answer> ask(List<Question> questions) {
        SwingUtilities.invokeLater(() -> show(done -> GamePage.of(questions, done)));
        try {
            List<Question.Answer> answers = answered.take();
            return answers == CLOSED ? null : answers;
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
            return null;
        }
    }

    private void show(Function<java.util.function.Consumer<List<Question.Answer>>, GamePage> next) {
        page = next.apply(this::finish);
        repaint();
    }

    private void finish(List<Question.Answer> answers) {
        answered.offer(answers == null ? CLOSED : answers);
    }

    /** As the game's: the largest whole number that leaves 320 by 240. */
    private int scale() {
        int out = 1;
        while (getWidth() / (out + 1) >= 320 && getHeight() / (out + 1) >= 240) {
            out++;
        }
        return out;
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        Graphics2D on = (Graphics2D) graphics.create();
        int scale = scale();
        on.scale(scale, scale);
        page.paint(on, look, getWidth() / scale + 1, getHeight() / scale + 1, mouse);
        on.dispose();
    }
}
