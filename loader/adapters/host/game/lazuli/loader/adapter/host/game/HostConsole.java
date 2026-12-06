package lazuli.loader.adapter.host.game;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ConcurrentLinkedQueue;
import net.minecraft.network.packet.ChatMessagePacket;

/**
 * Chat and commands. A dedicated host reads commands from standard input; guests that are ops use
 * them from chat with a slash. Commands run on the game thread, in the host's tick.
 */
final class HostConsole {
    private final Host host;
    private final HostCommands commands;
    private final ConcurrentLinkedQueue<String> input = new ConcurrentLinkedQueue<>();

    HostConsole(Host host) {
        this.host = host;
        this.commands = new HostCommands(host, this);
        if (host.settings.dedicated()) {
            Thread reader = new Thread(this::read, "Host console");
            reader.setDaemon(true);
            reader.start();
        }
    }

    private void read() {
        try (BufferedReader in = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8))) {
            for (String line; (line = in.readLine()) != null;) {
                input.add(line);
            }
        } catch (IOException error) {
            System.out.println("[host] console closed: " + error);
        }
    }

    void process() {
        for (String line; (line = input.poll()) != null;) {
            if (!line.trim().isEmpty()) {
                commands.run(null, line.trim());
            }
        }
    }

    void chat(Guest from, String message) {
        if (message.length() > 100) {
            from.kick("Chat message too long");
            return;
        }
        String text = message.trim();
        if (text.startsWith("/")) {
            host.log(from.name + " issued server command: " + text);
            commands.run(from, text.substring(1));
            return;
        }
        for (char c : text.toCharArray()) {
            if (c == '§' || c < ' ') {
                from.kick("Illegal characters in chat");
                return;
            }
        }
        broadcast("<" + from.name + "> " + text);
    }

    void broadcast(String message) {
        host.log(message);
        ChatMessagePacket packet = new ChatMessagePacket(message);
        for (Guest g : host.playing()) {
            g.send(packet);
        }
        if (host.hidden == null && host.mc.gui != null) {
            host.mc.gui.addChatMessage(message);
        }
    }

    /** A reply to a guest's command, or a console line. */
    void reply(Guest to, String message) {
        if (to == null) {
            System.out.println(message);
        } else {
            to.send(new ChatMessagePacket("§7" + message));
        }
    }
}
