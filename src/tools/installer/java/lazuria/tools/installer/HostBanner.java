package lazuria.tools.installer;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.Charset;
import java.text.SimpleDateFormat;
import java.util.Date;

/** What a host's jar shows before the game starts: the name in large on a terminal, and its own few lines. */
final class HostBanner {
    private static final String[] NAME = {
        "██╗      █████╗ ███████╗██╗   ██╗██████╗ ██╗ █████╗ ",
        "██║     ██╔══██╗╚══███╔╝██║   ██║██╔══██╗██║██╔══██╗",
        "██║     ███████║  ███╔╝ ██║   ██║██████╔╝██║███████║",
        "██║     ██╔══██║ ███╔╝  ██║   ██║██╔══██╗██║██╔══██║",
        "███████╗██║  ██║███████╗╚██████╔╝██║  ██║██║██║  ██║",
        "╚══════╝╚═╝  ╚═╝╚══════╝ ╚═════╝ ╚═╝  ╚═╝╚═╝╚═╝  ╚═╝"};
    /** From light to deep, the colours of the stone. */
    private static final int[] LAPIS = {75, 69, 33, 27, 26, 25};

    private static PrintStream out = System.out;
    private static boolean terminal;

    private HostBanner() {
    }

    static void open(String pack) {
        terminal = System.console() != null;
        if (!terminal) {
            return;
        }
        if (HostJava.windows()) {
            try { // cmd turns the window's colours on and leaves them so; Java has no call for it
                new ProcessBuilder("cmd", "/c", "").inheritIO().start().waitFor();
            } catch (IOException | InterruptedException none) {
                terminal = false;
            }
        }
        boolean blocks = false;
        try {
            Charset charset = Charset.forName(System.getProperty("stdout.encoding", System.getProperty("sun.stdout.encoding", "UTF-8")));
            out = new PrintStream(System.out, true, charset.name());
            blocks = charset.newEncoder().canEncode(String.join("", NAME));
        } catch (IOException | IllegalArgumentException unknown) {
            // plain signs then
        }
        out.println();
        for (int i = 0; i < NAME.length; i++) {
            String row = blocks ? NAME[i] : NAME[i].replaceAll("[^\u2588 ]", " ").replace('\u2588', '#');
            out.println("  \033[38;5;" + LAPIS[i] + "m" + row + "\033[0m");
        }
        out.println();
        out.println("  \033[1m" + (pack.isEmpty() ? "Lazuria Loader" : pack) + "\033[0m\033[2m   Minecraft Beta 1.7.3\033[0m");
        out.println();
    }

    static void say(String text) {
        out.println(terminal ? "\033[2m" + new SimpleDateFormat("HH:mm:ss").format(new Date()) + " [INFO]\033[0m " + text
                : new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date()) + " [INFO] " + text);
    }

    static void fail(String text) {
        System.out.flush();
        System.err.println(terminal ? "\033[31m" + text + "\033[0m" : text);
    }
}
