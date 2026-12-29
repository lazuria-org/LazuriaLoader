package lazuria.tests.accept.guest.together;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.Socket;
import lazuria.multiplayer.game.guest.Guest;
import lazuria.multiplayer.game.guest.GuestPlayer;
import lazuria.multiplayer.game.server.Host;
import lazuria.multiplayer.game.server.Realms;

/**
 * The host's hold on one guest's client: a line asked of it over a socket of their own ({@link JoinedSide} answers it
 * on its game thread), beside the game's connection. While the guest is in the world each question carries the count
 * of packets the host queued for it, and each answer the count the guest queued, so both have handled all the other
 * sent: what happens is the game's own, in the same order every time.
 */
final class Mate {
    final String name;
    private final Host host;
    private final DataInputStream in;
    private final DataOutputStream out;
    private CountedQueues counted;
    private Guest guest;
    /** Whether the guest's client is in a world, as of its last tick. */
    private boolean present;

    Mate(Host host, Socket socket) throws IOException {
        socket.setTcpNoDelay(true);
        this.host = host;
        in = new DataInputStream(socket.getInputStream());
        out = new DataOutputStream(new java.io.BufferedOutputStream(socket.getOutputStream()));
        name = in.readUTF();
    }

    GuestPlayer player() {
        if (guest == null || !guest.playing()) {
            throw new Lost(name + " is not in the world" + (guest == null ? "" : ": " + guest.leaveReason));
        }
        return guest.player;
    }

    /** The mod's screen the host keeps for this guest, or null: also once it left. */
    net.minecraft.client.gui.screen.Screen hostScreen() {
        return guest == null ? null : guest.screen;
    }

    /** The guest left, or was kicked, while the case still needs it. */
    static final class Lost extends IllegalStateException {
        private static final long serialVersionUID = 1L;

        Lost(String message) {
            super(message);
        }
    }

    /** The guest's connection once its player is in the world, counted from here on; false while it is not. */
    boolean joined() {
        for (Guest g : host.playing()) {
            if (g.name.equals(name) && g != guest) {
                quiet();
                ask("quiet");
                quiet();
                guest = g;
                counted = new CountedQueues(g.connection);
                ask("count");
                return true;
            }
        }
        return false;
    }

    /** Long enough for both writer threads to send what is queued, and both readers to read it. */
    private static void quiet() {
        try {
            Thread.sleep(400);
        } catch (InterruptedException error) {
            throw new IllegalStateException(error);
        }
    }

    /** One tick of the guest's client, in the world or not. */
    void tick() {
        present = ask("tick").equals("in");
    }

    /** Whether the guest is in the world on both sides: the client is some ticks after its login. */
    boolean arrived() {
        return present && joined();
    }

    /** The guest's client disconnects, as its menu's button does. */
    void leave() {
        ask("leave");
        left();
    }

    /** The guest's client goes without closing what it has open, as when its line is cut. */
    void cut() {
        ask("cut");
        left();
    }

    /** The guest left on its own ({@code leave}): nothing is counted until it joins again. */
    void left() {
        counted = null;
    }

    /** What the host logs as the reason it left. */
    String why() {
        return guest.leaveReason;
    }

    boolean gone() {
        return guest == null || !guest.playing();
    }

    /** One line asked of the guest, with no game packet handled before or after it. */
    String ask(String line) {
        try {
            out.writeLong(counted == null ? -1 : counted.sent());
            out.writeUTF(line);
            out.flush();
            long sent = in.readLong();
            String answer = in.readUTF();
            if (answer.startsWith("!")) {
                throw new IllegalStateException(name + " " + line + ": " + answer.substring(1));
            }
            if (counted != null && sent >= 0) {
                counted.await(sent);
            }
            return answer;
        } catch (IOException error) {
            throw new Lost(name + "'s client is gone (" + line + "): " + error);
        }
    }

    /** What changed on the host goes out, the guest handles it and acts, and the host handles what it sent. */
    String act(String line) {
        player();
        send();
        String answer = ask(line);
        handle();
        player();
        return answer;
    }

    /** The host handles what the guest sent so far. */
    void handle() {
        while (counted.unhandled() && guest.playing()) {
            guest.tickConnection();
        }
    }

    /** The host's changes so far, queued for its guests as the end of its tick queues them. */
    void send() {
        for (Realms.Realm realm : host.realms.all()) {
            realm.changes.flush();
        }
        guest.connection.interrupt();
    }
}
