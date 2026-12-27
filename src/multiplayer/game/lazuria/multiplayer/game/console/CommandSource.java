package lazuria.multiplayer.game.console;

import lazuria.multiplayer.game.guest.Guest;
import lazuria.multiplayer.game.server.Host;
import net.minecraft.network.packet.ChatMessagePacket;

/**
 * Who typed a command: the console ({@code CONSOLE}), the host's own player (single player or the
 * LAN host), or a guest. Replies go where the official server sends them: the log for the console,
 * a grey chat line for a player.
 */
public final class CommandSource {
    final Host host;
    /** The guest who typed it, or {@code null}. */
    final Guest guest;
    /** The host's own player typed it. */
    final boolean local;

    private CommandSource(Host host, Guest guest, boolean local) {
        this.host = host;
        this.guest = guest;
        this.local = local;
    }

    static CommandSource console(Host host) {
        return new CommandSource(host, null, false);
    }

    static CommandSource local(Host host) {
        return new CommandSource(host, null, true);
    }

    public static CommandSource guest(Host host, Guest guest) {
        return new CommandSource(host, guest, false);
    }

    String name() {
        if (guest != null) {
            return guest.name;
        }
        return local ? host.mc.session.username : "CONSOLE";
    }

    /** {@code CommandSource.sendMessage} of the official server. */
    void send(String message) {
        if (guest != null) {
            guest.send(new ChatMessagePacket("§7" + message));
        } else if (local) {
            host.localChat("§7" + message);
        } else {
            host.log(message);
        }
    }

    /**
     * May this source run commands only ops run? The console and the host's own player always; a
     * guest on a dedicated host when it is op, on a LAN host when guests may run commands.
     */
    boolean op() {
        if (guest == null) {
            return true;
        }
        return host.settings.dedicated() ? host.lists.op(guest.name) : host.settings.guestCommands;
    }
}
