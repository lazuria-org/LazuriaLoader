package lazuria.launch.screen;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.PrintStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.Date;
import java.util.Deque;
import java.util.function.Consumer;

/**
 * A dedicated host's screen. All that the game and its mods print goes to {@code console.log}, the last start's to
 * {@code console-before.log}; what an owner needs goes to the screen ({@link ScreenLines}): in colour on a terminal, as
 * the official server's lines elsewhere. {@code -Dlazuria.host.console=raw} leaves everything on the screen.
 */
public final class ServerScreen {
    /** Set here, read by the host's own terminal in the game's class loader: the true output, and who takes the lines. */
    public static final String PROPERTY = "lazuria.host.screen";
    private static final String FILE = "console.log";
    private static final int LAST = 14;
    /** LegacyFix's log opens the process's own output, past every stream set here, unless it has a handler already. */
    private static final java.util.logging.Logger DIRECT = java.util.logging.Logger.getLogger("LF");
    private static final long MOST = 64L << 20;

    private final PrintStream real;
    private final boolean terminal;
    private final boolean blocks;
    private final ScreenLines lines;
    private final Path file;
    private final Deque<String> last = new ArrayDeque<>();
    private volatile PrintStream target;
    private OutputStream log;
    private long written;
    private String port = "25565";
    private boolean open;
    private boolean ended;

    private ServerScreen(Path dir, PrintStream real, boolean terminal, boolean blocks) throws IOException {
        this.real = real;
        this.target = real;
        this.terminal = terminal;
        this.blocks = blocks;
        this.lines = new ScreenLines(!terminal);
        this.file = dir.resolve(FILE);
        begin();
    }

    /** Takes over the output of a host that starts in {@code dir}. */
    public static void open(Path dir) {
        if ("raw".equals(System.getProperty("lazuria.host.console"))) {
            return;
        }
        boolean terminal = System.console() != null;
        Charset charset = StandardCharsets.UTF_8;
        try {
            charset = Charset.forName(System.getProperty("stdout.encoding", System.getProperty("sun.stdout.encoding", "UTF-8")));
        } catch (IllegalArgumentException unknown) {
            // UTF-8 then
        }
        try {
            PrintStream real = new PrintStream(System.out, true, charset.name());
            ServerScreen screen = new ServerScreen(dir, real, terminal, charset.newEncoder().canEncode('\u2588'));
            System.getProperties().put(PROPERTY, new Object[] {real, (Consumer<PrintStream>) taker -> screen.target = taker});
            System.setOut(new PrintStream(screen.new Lines(), true, "UTF-8"));
            System.setErr(new PrintStream(screen.new Lines(), true, "UTF-8"));
            DIRECT.setUseParentHandlers(false);
            DIRECT.addHandler(new Printed());
            Runtime.getRuntime().addShutdownHook(new Thread(screen::close, "Server screen"));
        } catch (IOException error) {
            System.err.println("[host] cannot write " + FILE + ", so everything stays on the screen: " + error);
        }
    }

    private void begin() throws IOException {
        if (Files.exists(file)) {
            Files.move(file, file.resolveSibling("console-before.log"), StandardCopyOption.REPLACE_EXISTING);
        }
        log = Files.newOutputStream(file);
        written = 0;
    }

    private synchronized void take(String line) {
        keep(line);
        if (last.size() == LAST) {
            last.removeFirst();
        }
        last.addLast(line);
        for (ScreenLines.Shown shown : lines.of(line)) {
            show(shown);
        }
        if (line.startsWith("[host] crashed")) {
            tail();
        }
        ended |= line.equals("[host] Stopped") || line.equals("[host] The host ends.")
                || line.startsWith("[lazuria-loader] Cannot start");
        if (line.startsWith("[host] Done: ")) {
            port = line.substring(line.lastIndexOf(':') + 1);
        } else if (line.startsWith("[host] Done (") && terminal) {
            print("");
            print("  Join at  " + bright("localhost:" + port) + "   Everything the mods print is in " + FILE);
            print("");
        }
    }

    private void keep(String line) {
        try {
            byte[] bytes = (line + "\n").getBytes(StandardCharsets.UTF_8);
            log.write(bytes);
            written += bytes.length;
            if (written > MOST) { // a mod that prints every tick must not fill the disk
                log.close();
                begin();
            }
        } catch (IOException full) {
            // the disk is full: the screen still tells what matters
        }
    }

    private void show(ScreenLines.Shown shown) {
        if (shown.kind == ScreenLines.Kind.PROGRESS) {
            if (terminal && target == real) {
                String text = shown.percent < 0 ? shown.text : shown.text + "  " + bar(shown.percent) + " " + shown.percent + "%";
                real.print("\r\033[K" + time() + tag("INFO", "2") + (text.length() > 90 ? text.substring(0, 87) + "..." : text));
                real.flush();
                open = true;
            }
            return;
        }
        if (!terminal) {
            String level = shown.kind == ScreenLines.Kind.WARNING ? "WARNING" : shown.kind == ScreenLines.Kind.ERROR ? "SEVERE"
                    : "INFO";
            print(new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date()) + " [" + level + "] " + shown.text);
        } else if (shown.kind == ScreenLines.Kind.WARNING) {
            print(time() + tag("WARN", "33") + "\033[33m" + shown.text + "\033[0m");
        } else if (shown.kind == ScreenLines.Kind.ERROR) {
            print(time() + tag("ERROR", "1;31") + "\033[31m" + shown.text + "\033[0m");
        } else {
            print(time() + tag("INFO", "2") + (shown.kind == ScreenLines.Kind.GOOD ? "\033[32m" + shown.text + "\033[0m"
                    : shown.text));
        }
    }

    private void print(String line) {
        if (open) {
            real.print("\r\033[K");
            open = false;
        }
        target.println(line);
    }

    private static String time() {
        return "\033[2m" + new SimpleDateFormat("HH:mm:ss").format(new Date()) + "\033[0m ";
    }

    private static String tag(String level, String colour) {
        return "\033[" + colour + "m[" + level + "]\033[0m ";
    }

    private static String bright(String text) {
        return "\033[1;36m" + text + "\033[0m";
    }

    private String bar(int percent) {
        StringBuilder out = new StringBuilder(terminal ? "\033[38;5;33m" : "");
        for (int i = 0; i < 24; i++) {
            out.append(i * 100 < percent * 24 ? blocks ? '\u2588' : '#' : blocks ? '\u2591' : '-');
        }
        return out.append("\033[0m").toString();
    }

    /** The last lines as they came: for an end nobody asked for. */
    private void tail() {
        print("");
        for (String line : last) {
            print("  " + line);
        }
        print("");
        print("All of it is in " + file);
    }

    private synchronized void close() {
        boolean trace = false;
        for (String line : last) {
            trace |= line.trim().startsWith("at ") || line.contains("Exception");
        }
        if (!ended && (trace || !lines.up())) {
            show(new ScreenLines.Shown(ScreenLines.Kind.ERROR, lines.up() ? "The server ended on an error. Its last lines:"
                    : "The server ended before it was ready. Its last lines:", -1));
            tail();
        }
        real.flush();
    }

    /** A log's lines, printed as any other. */
    private static final class Printed extends java.util.logging.Handler {
        @Override
        public void publish(java.util.logging.LogRecord record) {
            System.out.println("[" + record.getLoggerName() + "/" + record.getLevel() + "] " + record.getMessage());
        }

        @Override
        public void flush() {
            System.out.flush();
        }

        @Override
        public void close() {
            flush();
        }
    }

    /** Whole lines of what one stream is given. */
    private final class Lines extends OutputStream {
        private final ByteArrayOutputStream pending = new ByteArrayOutputStream();

        @Override
        public synchronized void write(int b) {
            if (b == '\n') {
                String line = new String(pending.toByteArray(), StandardCharsets.UTF_8);
                pending.reset();
                take(line.endsWith("\r") ? line.substring(0, line.length() - 1) : line);
            } else {
                pending.write(b);
            }
        }
    }
}
