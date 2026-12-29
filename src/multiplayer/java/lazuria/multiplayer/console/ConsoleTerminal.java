package lazuria.multiplayer.console;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.PrintStream;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * The dedicated host's console on a terminal: a {@code > } prompt with line editing, history (up and
 * down) and tab completion ({@link LineEditor}). The terminal is put in character mode with
 * {@code stty} ({@link WindowsKeys} on Windows) and given back at exit; log lines print above the prompt, which is drawn again under
 * them. Off a terminal (input from a pipe or a panel, or no {@code stty}) the console reads plain
 * lines, as the official server does.
 */
public final class ConsoleTerminal {
    private static volatile String saved;
    private static volatile long keys = -1;
    private final LineEditor editor = new LineEditor();
    private final PrintStream out;
    private final Object lock = new Object();

    private ConsoleTerminal(PrintStream out) {
        this.out = out;
    }

    /** Character mode when standard input and output are a terminal; null otherwise. */
    public static ConsoleTerminal open() {
        if (System.console() == null) {
            return null;
        }
        if (System.getProperty("os.name", "").startsWith("Windows")) {
            keys = WindowsKeys.each();
            if (keys < 0) {
                return null;
            }
        } else {
            String settings = stty("-g");
            if (settings == null || stty("-icanon -echo min 1") == null) {
                return null;
            }
            saved = settings.trim();
        }
        Runtime.getRuntime().addShutdownHook(new Thread(ConsoleTerminal::restore, "Console restore"));
        Object[] screen = (Object[]) System.getProperties().get("lazuria.host.screen"); // launch's ServerScreen
        ConsoleTerminal terminal = new ConsoleTerminal(screen == null ? System.out : (PrintStream) screen[0]);
        if (screen == null) {
            System.setOut(new PrintStream(terminal.new Above(), true));
            System.setErr(new PrintStream(terminal.new Above(), true));
        } else {
            above(screen[1], new PrintStream(terminal.new Above(), true));
        }
        terminal.draw();
        return terminal;
    }

    /** What the screen shows goes above the prompt; what mods print by themselves goes to its file. */
    @SuppressWarnings("unchecked")
    private static void above(Object screen, PrintStream lines) {
        ((Consumer<PrintStream>) screen).accept(lines);
    }

    /** Gives the terminal back its line mode (also before a halt, which runs no shutdown hook). */
    public static void restore() {
        long mode = keys;
        keys = -1;
        if (mode >= 0) {
            WindowsKeys.restore(mode);
        }
        String settings = saved;
        saved = null;
        if (settings != null) {
            stty(settings);
        }
    }

    private static String stty(String args) {
        try {
            Process p = new ProcessBuilder("sh", "-c", "stty " + args + " < /dev/tty").redirectErrorStream(true).start();
            byte[] output = readAll(p.getInputStream());
            return p.waitFor() == 0 ? new String(output, StandardCharsets.UTF_8) : null;
        } catch (IOException error) {
            return null;
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            return null;
        }
    }

    private static byte[] readAll(java.io.InputStream in) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        byte[] chunk = new byte[256];
        for (int n; (n = in.read(chunk)) > 0;) {
            buffer.write(chunk, 0, n);
        }
        return buffer.toByteArray();
    }

    /** Reads keys until input ends; each entered line goes to {@code lines}. */
    public void read(Consumer<String> lines, Supplier<Collection<String>> commands, Supplier<Collection<String>> players)
            throws IOException {
        Reader in = new InputStreamReader(System.in, keys < 0 ? StandardCharsets.UTF_8 : java.nio.charset.Charset.forName(
                System.getProperty("stdout.encoding", System.getProperty("sun.stdout.encoding", "UTF-8"))));
        for (int c; (c = in.read()) >= 0;) {
            synchronized (lock) {
                if (c == '\r' || c == '\n') {
                    String line = editor.submit();
                    out.print("\r\033[K> " + line + "\n");
                    lines.accept(line);
                } else if (c == '\t') {
                    List<String> shown = editor.complete(commands.get(), players.get());
                    if (!shown.isEmpty()) {
                        out.print("\r\033[K" + String.join("  ", shown) + "\n");
                    }
                } else if (c == 27) {
                    escape(in);
                } else {
                    key(c);
                }
                draw();
            }
        }
    }

    private void key(int c) {
        if (c == 127 || c == 8) {
            editor.backspace();
        } else if (c == 1) {
            editor.home();
        } else if (c == 5) {
            editor.end();
        } else if (c == 21) {
            editor.clear();
        } else if (c >= ' ') {
            editor.insert((char) c);
        }
    }

    /** Arrows, Home, End and Delete, in their {@code ESC [} and {@code ESC O} forms. */
    private void escape(Reader in) throws IOException {
        int kind = in.read();
        int code = in.read();
        if (kind != '[' && kind != 'O') {
            return;
        }
        if (code == 'A') {
            editor.up();
        } else if (code == 'B') {
            editor.down();
        } else if (code == 'C') {
            editor.right();
        } else if (code == 'D') {
            editor.left();
        } else if (code == 'H' || code == '1' && in.read() == '~') {
            editor.home();
        } else if (code == 'F' || code == '4' && in.read() == '~') {
            editor.end();
        } else if (code == '3' && in.read() == '~') {
            editor.delete();
        }
    }

    private void draw() {
        int back = editor.line().length() - editor.cursor();
        out.print("\r\033[K> " + editor.line() + (back > 0 ? "\033[" + back + "D" : ""));
        out.flush();
    }

    /** Output that prints whole lines above the prompt, then draws the prompt again. */
    private final class Above extends OutputStream {
        private final ByteArrayOutputStream pending = new ByteArrayOutputStream();

        @Override
        public void write(int b) {
            synchronized (lock) {
                pending.write(b);
                if (b == '\n') {
                    out.print("\r\033[K" + new String(pending.toByteArray(), StandardCharsets.UTF_8));
                    pending.reset();
                    draw();
                }
            }
        }
    }
}
