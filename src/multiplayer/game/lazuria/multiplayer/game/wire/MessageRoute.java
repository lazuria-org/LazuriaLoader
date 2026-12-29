package lazuria.multiplayer.game.wire;

import lazuria.multiplayer.game.guest.Guest;
import lazuria.multiplayer.game.guest.GuestHandler;
import lazuria.multiplayer.game.guest.GuestPlayer;
import lazuria.multiplayer.game.server.Host;
import lazuria.multiplayer.game.server.Realms;
import lazuria.multiplayer.modcode.ModMessages;
import net.minecraft.entity.Entity;
import net.minecraft.network.packet.Packet;

/**
 * The host's side of StationAPI's and Glass Networking's mod messages (rule {@code net.mod-messages},
 * {@link ModMessages}): a message to a guest's player goes on the guest's connection, one to an entity's
 * watchers on each watching guest's, as StationAPI's server sends them; a guest's message runs on the host as
 * single player runs its own, with the guest as the game's player. A handler that throws fails only that
 * message ({@code ModFaults}).
 */
public final class MessageRoute implements ModMessages.Route {
    private final Host host;

    public MessageRoute(Host host) {
        this.host = host;
    }

    @Override
    public boolean toPlayer(Object player, Object message) {
        if (!(player instanceof GuestPlayer)) {
            return false;
        }
        GuestPlayer p = (GuestPlayer) player;
        if (p.guest.player == p) {
            p.guest.send((Packet) message);
        }
        return true;
    }

    @Override
    public boolean toWatchers(Object entity, Object message) {
        if (!(entity instanceof Entity)) {
            return false;
        }
        Entity e = (Entity) entity;
        Realms.Realm realm = host.realms.of(e.world);
        if (realm != null) {
            realm.entities.toWatchers(e, (Packet) message, e instanceof GuestPlayer);
        }
        // a dedicated host has no player of its own; a LAN host's own player still hears it as in single player
        return host.hidden != null;
    }

    @Override
    public boolean guests(Object handler) {
        return handler instanceof GuestHandler;
    }

    @Override
    public boolean received(Object message, Object handler) {
        if (!(handler instanceof GuestHandler)) {
            return false;
        }
        Guest g = ((GuestHandler) handler).guest();
        if (g.player == null || g.loggedOut) {
            return true;
        }
        host.faults.message("the handler of the mod message " + message.getClass().getName(),
                () -> host.as(g.player, () -> ((Packet) message).handle(null)));
        return true;
    }
}
