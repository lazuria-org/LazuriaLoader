package lazuria.multiplayer.console;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

/**
 * A Windows console's way of giving keys: whole lines, or each key as it is pressed, as {@code stty} sets it elsewhere. Java
 * has no call for it, but the way is the console's and not a program's: a PowerShell on the same console sets it.
 */
final class WindowsKeys {
    private static final int LINES = 0x2;
    private static final int ECHO = 0x4;
    /** A click in the window starts a selection, and all that prints there stands still until it ends. */
    private static final int SELECTS = 0x40;
    private static final int EXTENDED = 0x80;
    /** Arrows and the like come as the escapes a terminal sends. */
    private static final int ESCAPES = 0x200;

    private WindowsKeys() {
    }

    /** Each key by itself; the way it was before, or -1 when the console could not be set. */
    static long each() {
        return set("(($m -band -bnot " + (LINES | ECHO | SELECTS) + ") -bor " + (EXTENDED | ESCAPES) + ")");
    }

    static void restore(long mode) {
        set(String.valueOf(mode));
    }

    private static long set(String mode) {
        String call = "Add-Type -Namespace L -Name C -MemberDefinition '"
                + "[DllImport(\"kernel32.dll\")] public static extern IntPtr GetStdHandle(int n);"
                + "[DllImport(\"kernel32.dll\")] public static extern bool GetConsoleMode(IntPtr h, out uint m);"
                + "[DllImport(\"kernel32.dll\")] public static extern bool SetConsoleMode(IntPtr h, uint m);';"
                + "$h=[L.C]::GetStdHandle(-10); $m=[uint32]0; if ([L.C]::GetConsoleMode($h,[ref]$m)) {"
                + "if ([L.C]::SetConsoleMode($h,[uint32]" + mode + ")) { 'was ' + $m } }";
        String coded = Base64.getEncoder().encodeToString(call.getBytes(StandardCharsets.UTF_16LE));
        try {
            Process p = new ProcessBuilder("powershell", "-NoProfile", "-NonInteractive", "-EncodedCommand", coded)
                    .redirectInput(ProcessBuilder.Redirect.INHERIT).redirectErrorStream(true).start();
            java.io.InputStream in = p.getInputStream();
            StringBuilder out = new StringBuilder();
            for (int c; (c = in.read()) >= 0;) {
                out.append((char) c);
            }
            p.waitFor();
            int at = out.indexOf("was ");
            return at < 0 ? -1 : Long.parseLong(out.substring(at + 4).trim().split("\\s")[0]);
        } catch (IOException | NumberFormatException none) {
            return -1;
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
            return -1;
        }
    }
}
