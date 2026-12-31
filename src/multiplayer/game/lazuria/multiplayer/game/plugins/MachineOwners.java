package lazuria.multiplayer.game.plugins;

import lazuria.core.WeakIdentities;
import net.minecraft.nbt.NbtCompound;

/** Ownership follows the actual tile across saves. Another tile at the same place inherits nothing. */
public final class MachineOwners {
    private static final WeakIdentities<Object, String> OWNERS = new WeakIdentities<>();
    private static final String KEY = "LazuriaMachineOwner";

    private MachineOwners() { }

    static synchronized void placed(Object tile, String player) {
        if (tile != null && player.matches("[A-Za-z0-9_]{1,16}")) OWNERS.put(tile, player);
    }

    static synchronized String owner(Object tile) {
        String owner = OWNERS.get(tile);
        return owner == null ? "" : owner;
    }

    public static synchronized void transfer(Object tile, NbtCompound data, boolean saving) {
        if (saving) {
            String name = owner(tile);
            if (!name.isEmpty()) data.putString(KEY, name);
        } else {
            OWNERS.remove(tile);
            if (data.contains(KEY)) placed(tile, data.getString(KEY));
        }
    }
}
