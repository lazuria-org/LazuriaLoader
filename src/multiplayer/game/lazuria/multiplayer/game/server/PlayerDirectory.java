package lazuria.multiplayer.game.server;

import lazuria.launch.LoginFeatures;
import lazuria.multiplayer.game.guest.Guest;
import lazuria.multiplayer.game.guest.GuestPlayer;

/** Players as the official server's player manager finds them: the guests and a LAN host's own player. */
public final class PlayerDirectory {
    private PlayerDirectory() {
    }

    /** A line every op sees: ops among the guests, and the host's own player, which keeps every right. */
    public static void toOps(Host host, String message) {
        net.minecraft.network.packet.ChatMessagePacket packet = new net.minecraft.network.packet.ChatMessagePacket(message);
        for (Guest g : host.playing()) {
            if (host.lists.op(g.name) || !host.settings.dedicated() && host.settings.guestCommands) {
                g.send(packet);
            }
        }
        host.localChat(message);
    }

    /** The official {@code listNames}: the host's own player first on a LAN host, then the guests. */
    public static String listNames(Host host) {
        StringBuilder names = new StringBuilder();
        if (host.hidden == null && host.mc.player != null) {
            names.append(host.mc.player.name);
        }
        for (Guest g : host.playing()) {
            names.append(names.length() == 0 ? "" : ", ").append(g.name);
        }
        return names.toString();
    }

    /** Tells each guest whose client asked for it who is online, once anyone came or went (rule {@code guest.player-list}). */
    static void tick(Host host) {
        String names = listNames(host);
        for (Guest g : host.playing()) {
            if (!names.equals(g.roster) && LoginFeatures.asked(g.features, LoginFeatures.PLAYER_LIST)) {
                g.roster = names;
                g.send(lazuria.multiplayer.game.wire.SyncPacket.roster(names, host.settings.maxPlayers));
            }
        }
    }

    /** How many players the host takes, for a LAN host's own list. */
    public static int places(Host host) {
        return host.settings.maxPlayers;
    }

    /** A player by name, as {@code PlayerManager.get}: a guest, or the LAN host's own player. */
    public static net.minecraft.entity.mob.player.PlayerEntity player(Host host, String name) {
        for (Guest g : host.playing()) {
            if (g.name.equalsIgnoreCase(name)) {
                return g.player;
            }
        }
        boolean own = host.hidden == null && host.mc.player != null && host.mc.player.name.equalsIgnoreCase(name);
        return own ? host.mc.player : null;
    }

    /** Moves a player; a guest is told its new place as the official server's {@code teleport} tells it. */
    public static void teleport(net.minecraft.entity.mob.player.PlayerEntity p, double x, double feet, double z, float yaw, float pitch) {
        p.setPositionAndAngles(x, feet, z, yaw, pitch);
        if (p instanceof GuestPlayer) {
            ((GuestPlayer) p).guest.place();
        }
    }
}
