package lazuria.launch;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.FilterInputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A joining client asks its host, before any game class loads, which copy of each mod in several ecosystems it
 * runs (docs/resolver/same-mod.md, "The same mod"): the original handshake, then a login whose seed asks for the
 * {@code plan-query} feature (host-contract.md, "Login negotiation"); the host answers with its plan's same-mod
 * lines as the disconnect reason. The host is {@code lazuria.host.server} ({@code host:port}), else the
 * last server of {@code options.txt}. The answer is kept in {@value ResolveSettle#HOST_PLAN}.
 */
final class ResolveAsk {
    /** The system property naming the host a launch asks. */
    static final String SERVER = "lazuria.host.server";
    private static final long SEED = lazuria.launch.LoginFeatures.request(0, lazuria.launch.LoginFeatures.PLAN_QUERY);
    private static final Pattern LINE = Pattern.compile(
            "plan conflict mods\\.same-mod ([\\w.:+-]{1,100}): one mod in [^:]*: the ([\\w.:+-]{1,100}) copy runs");
    /** What a host has for its whole answer: a launch waits for it with no window of its own yet. */
    private static final int WAIT = 15000;

    private ResolveAsk() {
    }

    /** The host's copies, kept in the record; empty when no host is named or none answers (the reason is logged). */
    static Map<String, String> host(Path gameDir) throws IOException {
        Map<String, String> out = new TreeMap<>();
        String address = address(gameDir);
        if (address == null) {
            return out;
        }
        int colon = address.lastIndexOf(':');
        String name = colon > 0 ? address.substring(0, colon) : address;
        int port;
        try {
            port = colon > 0 ? Integer.parseInt(address.substring(colon + 1)) : 25565;
            if (colon == 0 || name.trim().isEmpty() || port < 1 || port > 65535) {
                throw new NumberFormatException();
            }
        } catch (NumberFormatException invalid) {
            System.err.println("[lazuria-loader] mods.same-mod: check the server address " + address
                    + ". Use a host name or host:port with a port from 1 to 65535.");
            return out;
        }
        String answer;
        try {
            answer = wholeAnswer(name, port, WAIT);
        } catch (IOException | RuntimeException unreachable) {
            System.err.println("[lazuria-loader] mods.same-mod: the host " + address + " did not answer: " + unreachable);
            return out;
        }
        if (!answer.startsWith("lazuria-plan")) {
            System.err.println("[lazuria-loader] mods.same-mod: the host " + address + " answered no plan: " + shown(answer));
            return out;
        }
        StringBuilder record = new StringBuilder("# the copies of the mods in several ecosystems the host " + address
                + " runs\n");
        for (String line : answer.split("\n")) {
            Matcher m = LINE.matcher(line);
            if (m.matches()) {
                out.put(m.group(1), m.group(2));
                record.append(m.group(1)).append(' ').append(m.group(2)).append('\n');
            }
        }
        Files.write(gameDir.resolve(ResolveSettle.HOST_PLAN), record.toString().getBytes(StandardCharsets.UTF_8));
        System.err.println("[lazuria-loader] mods.same-mod: the host " + address + " runs " + out);
        return out;
    }

    /** The host's answer to the question, all of it within {@code millis}, however slowly it comes. */
    static String wholeAnswer(String name, int port, int millis) throws IOException {
        long end = System.nanoTime() + millis * 1_000_000L;
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(name, port), Math.min(5000, millis));
            DataOutputStream send = new DataOutputStream(socket.getOutputStream());
            DataInputStream in = new DataInputStream(new FilterInputStream(socket.getInputStream()) {
                @Override
                public int read() throws IOException {
                    rest();
                    return super.read(); // each letter is read by itself: a host that says one a second is no host
                }

                @Override
                public int read(byte[] bytes, int offset, int length) throws IOException {
                    rest(); // Java's readChar comes here from Java 21 on
                    return super.read(bytes, offset, length);
                }

                /** The wait of the next read: what is left of the whole. */
                private void rest() throws IOException {
                    long left = (end - System.nanoTime()) / 1_000_000L;
                    if (left <= 0) {
                        throw new SocketTimeoutException("it did not say all within " + millis + " ms");
                    }
                    socket.setSoTimeout((int) left);
                }
            });
            send.writeByte(2);
            string(send, "Lazuria");
            if (in.readUnsignedByte() != 2) {
                throw new IOException("no handshake");
            }
            string(in);
            send.writeByte(1);
            send.writeInt(14);
            string(send, "Lazuria");
            send.writeLong(SEED);
            send.writeByte(0);
            send.flush();
            return in.readUnsignedByte() == 0xFF ? string(in) : "";
        }
    }

    /** A host's words for the console: on one line and cut short. */
    static String shown(String words) {
        String line = words.replaceAll("\\p{Cntrl}", "?");
        return line.length() > 200 ? line.substring(0, 200) + "..." : line;
    }

    private static String address(Path gameDir) throws IOException {
        String set = System.getProperty(SERVER);
        if (set != null && !set.isEmpty()) {
            return set;
        }
        Path options = gameDir.resolve("options.txt");
        if (Files.isRegularFile(options)) {
            for (String line : lazuria.launch.inputs.SettingsText.lines(options)) {
                if (line.startsWith("lastServer:") && line.length() > "lastServer:".length()) {
                    return line.substring("lastServer:".length()).trim().replace('_', ':');
                }
            }
        }
        return null;
    }

    private static void string(DataOutputStream out, String text) throws IOException {
        out.writeShort(text.length());
        out.writeChars(text);
    }

    private static String string(DataInputStream in) throws IOException {
        int length = in.readUnsignedShort();
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < length; i++) {
            out.append(in.readChar());
        }
        return out.toString();
    }
}
