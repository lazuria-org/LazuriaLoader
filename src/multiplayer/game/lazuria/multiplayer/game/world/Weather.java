package lazuria.multiplayer.game.world;

import java.util.Map;
import java.util.WeakHashMap;
import lazuria.multiplayer.game.guest.Guest;
import lazuria.multiplayer.game.server.Host;
import net.minecraft.network.packet.GameEventPacket;
import net.minecraft.world.World;

/**
 * Rain that starts or stops, as the official server's weather tick tells it: when a world's rain
 * turns on or off in its tick, every player hears it, whatever world it is in (rule weather.changes).
 * A guest that logs in hears the rain of its own world with its login.
 */
public final class Weather {
    private static final Map<World, Boolean> RAINING = new WeakHashMap<>();

    private Weather() {
    }

    /** After {@code world}'s tick: a rain that turned on or off goes to every playing guest. */
    public static void ticked(Host host, World world) {
        boolean now = world.isRaining();
        Boolean before = RAINING.put(world, now);
        if (before == null || before == now) {
            return;
        }
        for (Guest g : host.playing()) {
            GameEventPacket event = new GameEventPacket();
            event.event = now ? 1 : 2;
            g.send(event);
        }
    }
}
