package lazuli.loader.adapter.host.game;

import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.network.packet.GameEventPacket;
import net.minecraft.world.World;

/**
 * Rain that starts or stops, as the official server's weather tick tells it: when a world's rain
 * turns on or off in its tick, every player hears it, whatever world it is in (rule weather.changes).
 * A guest that logs in hears the rain of its own world with its login.
 */
final class Weather {
    private static final Map<World, Boolean> RAINING = new WeakHashMap<>();

    private Weather() {
    }

    /** After {@code world}'s tick: a rain that turned on or off goes to every playing guest. */
    static void ticked(Host host, World world) {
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
