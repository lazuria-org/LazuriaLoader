package lazuli.loader.adapter.host.game;

import java.util.Arrays;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.MapItem;
import net.minecraft.network.packet.MapDataPacket;
import net.minecraft.world.map.SavedMapData;
import net.minecraft.world.map.SavedMapData__Decoration;
import net.minecraft.world.map.SavedMapData__Holder;

/**
 * The map updates a guest gets, as the official server's player sends them in its own tick, after its living update and before its chunks
 * (rule {@code items.maps}). The client's game draws a held map into its saved data and keeps a holder
 * per player with each column's dirty rows, a column cursor and a cooldown, but has no code that turns
 * a holder into packet bytes, since single player draws from the data directly. For each map in the
 * guest's inventory, while at most two chunks wait to go out to it, one update goes out: the map's
 * markers when the cooldown has run out and they changed since the last ones sent, else the next dirty
 * column found in up to ten steps of eleven columns, with its dirty rows' colors.
 */
final class GuestMaps {
    private static final int COLUMNS = 128;
    private static final int COOLDOWN = 4;
    private static final int STEPS = 10;
    private static final int STRIDE = 11;
    /**
     * Per holder, the official holder's cursor, cooldown and last marker bytes: the client's holder keeps
     * the first two private and unused, and has no field for the third.
     */
    private static final Map<SavedMapData__Holder, int[]> CURSORS = new WeakHashMap<>();
    private static final Map<SavedMapData__Holder, byte[]> SENT_MARKERS = new WeakHashMap<>();

    private GuestMaps() {
    }

    /** One update per map the guest carries, behind at most two waiting chunks. */
    static void sendCarriedMaps(GuestPlayer p) {
        for (int slot = 0; slot < p.inventory.getSize(); slot++) {
            ItemStack stack = p.inventory.getItem(slot);
            if (stack == null || !(Item.BY_ID[stack.id] instanceof MapItem) || p.guest.view.waiting() > 2) {
                continue;
            }
            SavedMapData data = ((MapItem) Item.BY_ID[stack.id]).getSavedMapData(stack, p.world);
            SavedMapData__Holder holder = holderOf(data, p);
            byte[] update = holder == null ? null : update(data, holder);
            if (update != null) {
                MapDataPacket packet = new MapDataPacket();
                packet.type = (short) Item.MAP.id;
                packet.id = (short) stack.getMetadata();
                packet.data = update;
                p.guest.send(packet);
            }
        }
    }

    private static SavedMapData__Holder holderOf(SavedMapData data, GuestPlayer p) {
        for (Object o : data.holders) {
            SavedMapData__Holder h = (SavedMapData__Holder) o;
            if (h.player == p) {
                return h;
            }
        }
        return null;
    }

    private static byte[] update(SavedMapData data, SavedMapData__Holder h) {
        int[] at = CURSORS.computeIfAbsent(h, k -> new int[2]); // {column cursor, cooldown}
        if (--at[1] < 0) {
            at[1] = COOLDOWN;
            byte[] markers = markers(data);
            byte[] last = SENT_MARKERS.get(h);
            if (last == null || !Arrays.equals(last, markers)) {
                SENT_MARKERS.put(h, markers);
                return markers;
            }
        }
        for (int step = 0; step < STEPS; step++) {
            int column = at[0] * STRIDE % COLUMNS;
            at[0]++;
            int top = h.dirtyMinY[column];
            if (top < 0) {
                continue;
            }
            int rows = h.dirtyMaxY[column] - top + 1;
            byte[] strip = new byte[rows + 3];
            strip[1] = (byte) column;
            strip[2] = (byte) top;
            for (int row = 0; row < rows; row++) {
                strip[row + 3] = data.colors[(top + row) * COLUMNS + column];
            }
            h.dirtyMinY[column] = -1;
            h.dirtyMaxY[column] = -1;
            return strip;
        }
        return null;
    }

    /** Type 1: each marker as its type with its rotation in the high nibble, then its x and z. */
    private static byte[] markers(SavedMapData data) {
        byte[] out = new byte[data.decorations.size() * 3 + 1];
        out[0] = 1;
        for (int i = 0; i < data.decorations.size(); i++) {
            SavedMapData__Decoration d = (SavedMapData__Decoration) data.decorations.get(i);
            out[i * 3 + 1] = (byte) (d.type + (d.rotation & 15) * 16);
            out[i * 3 + 2] = d.x;
            out[i * 3 + 3] = d.z;
        }
        return out;
    }
}
