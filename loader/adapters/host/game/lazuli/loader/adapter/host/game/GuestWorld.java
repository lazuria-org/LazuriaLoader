package lazuli.loader.adapter.host.game;

import java.io.DataInputStream;
import java.io.IOException;
import lazuli.loader.spi.Severity;
import net.minecraft.client.world.MultiplayerWorld;

/**
 * A joined client's world belongs to the host, as the original multiplayer client's does. The
 * original client changes blocks only from the server's packets, and from its own player's actions,
 * which it predicts and resets 80 ticks later unless the server confirms them; its blocks and block
 * entities leave the rest to the server ({@code World.isMultiplayer}). Mods written for single player
 * do not: their block entities, neighbour updates and tick hooks change blocks on the guest's copy
 * too, which then fights the host's (a lamp lit on the host and unlit here every tick, a machine
 * state recomputed from neighbours the host never resends). So on a joined client a block changes
 * only from a packet, during the local player's own mining or use (the original prediction, reset as
 * the original resets it) or during a block event the host sent (pistons move their blocks on the
 * client too); every other change is refused. The host's positional sounds and its requests to
 * redraw a block arrive here too ({@link SyncPacket#SOUND}, {@link SyncPacket#REDRAW}).
 */
final class GuestWorld {
    /** Depth of the local player's actions and of block events now running. */
    private static int predicting;
    private static int refused;
    private static long lastReport;
    private static String first;

    private GuestWorld() {
    }

    static void predicting(boolean begin) {
        predicting = Math.max(0, predicting + (begin ? 1 : -1));
    }

    static boolean predicting() {
        return predicting > 0;
    }

    /** True when the change must not happen: a joined world, outside a prediction. */
    static boolean refuse(Object world, int x, int y, int z) {
        if (predicting > 0 || !GuestSync.joined() || !(world instanceof MultiplayerWorld)) {
            return false;
        }
        if (refused++ == 0) {
            MultiplayerWorld w = (MultiplayerWorld) world;
            first = w.getBlock(x, y, z) + ":" + w.getBlockMetadata(x, y, z) + " at " + x + " " + y + " " + z;
        }
        return true;
    }

    /** Each tick: an action that threw left no depth behind; a count of what was refused, once a minute. */
    static void tick(long ticks) {
        predicting = 0;
        if (refused > 0 && ticks - lastReport >= 1200 && GuestSync.settings != null) {
            lastReport = ticks;
            GuestSync.settings.diagnostics.log(Severity.INFO, "kept the host's blocks: refused " + refused
                    + " local block changes in the last minute (first " + first + ")");
            refused = 0;
        }
    }

    /** A sound the host played at a place near this guest. */
    static void sound(MultiplayerWorld world, DataInputStream in) throws IOException {
        String name = in.readUTF();
        double x = in.readInt() / 8.0;
        double y = in.readInt() / 8.0;
        double z = in.readInt() / 8.0;
        world.playSound(x, y, z, name, in.readFloat(), in.readFloat());
    }

    /** A block the host's code asked to redraw (its block entity's state changed, not its block). */
    static void redraw(MultiplayerWorld world, DataInputStream in) throws IOException {
        int x = in.readInt();
        int y = in.readShort();
        int z = in.readInt();
        world.notifyRegionChanged(x, y, z, x, y, z);
    }
}
