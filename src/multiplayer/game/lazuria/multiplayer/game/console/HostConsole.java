package lazuria.multiplayer.game.console;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;
import lazuria.multiplayer.console.ConsoleTerminal;
import lazuria.multiplayer.game.guest.Guest;
import lazuria.multiplayer.game.server.Host;
import lazuria.multiplayer.rules.PlainText;
import net.minecraft.network.packet.ChatMessagePacket;

/**
 * Chat and commands. A dedicated host reads console commands from standard input; players type
 * commands in chat with a slash ({@link HostCommands}). On a LAN host the host's own chat is the
 * console: its lines reach every guest. Everything runs on the game thread, in the host's tick.
 */
public final class HostConsole {
    private final Host host;
    public final HostCommands commands;
    private final ConcurrentLinkedQueue<String> input = new ConcurrentLinkedQueue<>();
    private final Rcon rcon;
    /** Online players' names, for the terminal's tab completion (read off the game thread). */
    private volatile List<String> players = new ArrayList<>();

    public HostConsole(Host host) {
        this.host = host;
        this.commands = new HostCommands(host);
        if (host.settings.dedicated()) {
            Thread reader = new Thread(this::read, "Host console");
            reader.setDaemon(true);
            reader.start();
        }
        this.rcon = Rcon.start(host);
    }

    /** Operator terminal only. Hashing and packing never run on the game thread. */
    private void submit(String line) {
        String tool = System.getProperty("lazuria.host.tools");
        String action = line.trim().toLowerCase(java.util.Locale.ROOT);
        if (tool == null || !(action.equals("modlist") || action.equals("exportpack"))) {
            input.add(line);
            return;
        }
        try {
            String program = java.nio.file.Paths.get(System.getProperty("java.home"), "bin", "java").toString();
            ProcessBuilder builder = new ProcessBuilder(program, "-jar", tool, action);
            builder.directory(host.settings.gameDir.toFile());
            builder.environment().remove("LAZURIA_TLS_PASSWORD");
            int status = builder.redirectOutput(ProcessBuilder.Redirect.INHERIT)
                    .redirectError(ProcessBuilder.Redirect.INHERIT).start().waitFor();
            if (status != 0) System.err.println("[host] " + action + " failed.");
        } catch (IOException error) {
            System.err.println("[host] Cannot run " + action + " " + error.getMessage());
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
        }
    }

    private void read() {
        ConsoleTerminal terminal = ConsoleTerminal.open();
        if (terminal != null) {
            try {
                terminal.read(this::submit, () -> HostCommands.BUILT_IN, () -> players);
            } catch (IOException error) {
                System.out.println("[host] console closed: " + error);
            }
            return;
        }
        try (BufferedReader in = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8))) {
            for (String line; (line = in.readLine()) != null;) {
                submit(line);
            }
        } catch (IOException error) {
            System.out.println("[host] console closed: " + error);
        }
    }

    /** Commands players issued this tick, run with the console's at the end of the tick. */
    private final java.util.Queue<Runnable> queued = new java.util.ArrayDeque<>();

    void later(Runnable command) {
        queued.add(command);
    }

    public void process() {
        for (Runnable command; (command = queued.poll()) != null;) {
            command.run();
        }
        if (host.ticks % 20 == 0) {
            List<String> names = new ArrayList<>();
            for (Guest g : host.playing()) {
                names.add(g.name);
            }
            players = names;
        }
        for (String line; (line = input.poll()) != null;) {
            if (!line.trim().isEmpty() && (host.accounts == null || !host.accounts.console(line.trim()))) {
                commands.console(line.trim());
            }
        }
        for (Rcon.Request r; rcon != null && (r = rcon.requests.poll()) != null;) {
            String line = r.line.trim();
            synchronized (r.reply) {
                host.capture = r.reply;
                try {
                    if (!line.isEmpty()) {
                        commands.console(line.startsWith("/") ? line.substring(1) : line);
                    }
                } finally {
                    host.capture = null;
                }
            }
            r.done.countDown();
        }
    }

    public void close() {
        if (rcon != null) {
            rcon.close();
        }
    }

    public static boolean validChat(String text) {
        return PlainText.inFont(text, net.minecraft.SharedConstants.VALID_CHAT_CHARACTERS);
    }

    /** A guest's chat packet, checked as the official server checks it. */
    public void chat(Guest from, String message) {
        if (message.length() > 100) {
            from.kick("Chat message too long");
            return;
        }
        String text = message.trim();
        if (!validChat(text)) {
            from.kick("Illegal characters in chat");
            return;
        }
        if (text.startsWith("/")) {
            commands.player(CommandSource.guest(host, from), text);
            return;
        }
        broadcast("<" + from.name + "> " + text);
    }

    /**
     * The host's own player chats: a command is routed (true when the host answered it); a line
     * reaches every guest on a LAN host.
     */
    public boolean localChat(String text) {
        if (text.startsWith("/")) {
            return commands.player(CommandSource.local(host), text);
        }
        if (host.net == null) {
            return false;
        }
        broadcast("<" + host.mc.player.name + "> " + text);
        return true;
    }

    public void broadcast(String message) {
        broadcast(message, true);
    }

    /** A chat line to every guest and the host's own screen; logged unless the caller logged it. */
    public void broadcast(String message, boolean log) {
        broadcast(message, log, null);
    }

    /** A chat line to every guest but one (a joining player, which the official server tells nothing). */
    public void broadcast(String message, boolean log, Guest except) {
        if (log) {
            host.log(message);
        }
        ChatMessagePacket packet = new ChatMessagePacket(message);
        for (Guest g : host.playing()) {
            if (g != except) {
                g.send(packet);
            }
        }
        host.localChat(message);
    }
}
