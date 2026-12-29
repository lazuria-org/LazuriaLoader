package lazuria.mods.patches.thaumcraft;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;

/**
 * The flames, the bolts and the drops of water of a wand, which are not in the world: the mod draws them where its
 * player's own client runs the wand. The other guests saw a player that pointed at a fire, and a fire that went out. The
 * host tells those near of each use, and their clients run the same wand in that player's hand, which draws them.
 */
public final class ThaumcraftSights {
    private static final int HELD = 0;
    private static final int CLICKED = 1;
    /** The other player whose wand this client shows now. */
    private static volatile Object shown;

    private ThaumcraftSights() {
    }

    /** At the head of a wand's work at each tick of its use. */
    public static void held(Object item, Object player) {
        uses(item, player, HELD);
    }

    /** At the head of a wand's work at a click. */
    public static void clicked(Object item, Object player) {
        uses(item, player, CLICKED);
    }

    private static void uses(Object item, Object player, int way) {
        if (ThaumcraftClient.joined()) {
            return;
        }
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try {
            DataOutputStream out = new DataOutputStream(bytes);
            out.writeByte(Thaumcraft.USES);
            out.writeByte(way);
            out.writeInt((Integer) Thaumcraft.bridge("numberOf", player));
            out.writeInt((Integer) Thaumcraft.bridge("itemNumber", item));
        } catch (IOException error) {
            throw new IllegalStateException(error);
        }
        Thaumcraft.bridge("tellNear", player, Thaumcraft.CHANNEL, bytes.toByteArray());
    }

    /** A guest's client: the host's word of a use; its own player's it ran itself. */
    static void told(DataInputStream in) throws IOException {
        int way = in.readByte();
        Object other = Thaumcraft.bridge("other", in.readInt());
        int item = in.readInt();
        if (other == null) {
            return;
        }
        shown = other;
        try {
            Thaumcraft.bridge("showUse", other, item, way == HELD);
        } finally {
            shown = null;
        }
    }

    /** The player whose wand is being shown, or null; its sound comes from the host. */
    static Object shown() {
        return shown;
    }
}
