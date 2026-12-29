package lazuria.mods.patches.railcraft;

import java.io.DataInputStream;
import java.io.IOException;
import lazuria.api.Adapter;
import lazuria.api.AdapterContext;
import lazuria.api.Archive;
import lazuria.api.Claim;
import lazuria.api.Environment;
import lazuria.mods.patches.GuestMessages;

/**
 * Railcraft 5.4.7b for Minecraft 1.2.5 on a host. Its one reader takes three messages: 0 and 2 are its server's, which say
 * what a machine or a track is, and 1 is a guest's, what the guest set in a machine's or a cart's screen (dimension, whether
 * a block, its place or the cart's number, the settings). A guest may send the last alone, of what it reaches.
 */
public final class RailcraftGuestsPatch implements Adapter {
    private static final String SHA256 = "994bda2ca960fd931482b47858a74a46ebd3fef7684c1213ed1a52846c8f56b6";
    private static final int SCREEN = 1;

    /** Whether the guest reaches what its message sets. */
    public interface Reach {
        boolean to(int dimension, int... place);
    }

    @Override
    public String id() {
        return "mod-patch.railcraft-guests";
    }

    @Override
    public int priority() {
        return 900;
    }

    @Override
    public Claim classify(Archive archive, Environment environment) {
        return Claim.none();
    }

    @Override
    public void configure(AdapterContext context) {
        if (GuestMessages.plays(context, SHA256)) {
            GuestMessages.let(context, "Railcraft", (player, in) -> asks(in, (dimension, at) -> (Boolean) (at.length == 1
                    ? GuestMessages.act("reachesEntity", player, dimension, at[0])
                    : GuestMessages.act("reaches", player, dimension, at[0], at[1], at[2]))));
        }
    }

    public static boolean asks(DataInputStream in, Reach reach) throws IOException {
        if (in.readByte() != SCREEN) {
            return false;
        }
        int dimension = in.readByte();
        return in.readBoolean() ? reach.to(dimension, in.readInt(), in.readInt(), in.readInt()) : reach.to(dimension, in.readInt());
    }
}
