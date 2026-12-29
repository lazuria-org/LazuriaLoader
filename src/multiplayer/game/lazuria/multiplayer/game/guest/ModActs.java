package lazuria.multiplayer.game.guest;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import lazuria.multiplayer.game.modcode.SideSplit;
import lazuria.multiplayer.game.server.Host;
import lazuria.multiplayer.game.world.ChangedBlocks;
import lazuria.multiplayer.modcode.ActFaults;
import net.minecraft.item.ItemStack;

/**
 * A guest whose act a mod's code failed in ({@link ActFaults}): it stays, and sees again what the host has, for its
 * client has shown the act as done.
 */
public final class ModActs {
    private static final Map<String, Boolean> MODS = new ConcurrentHashMap<>();
    private final ActFaults faults;

    public ModActs(Host host) {
        // A bound log method keeps the host, even after the last guest has left.
        faults = new ActFaults(host::log, ModActs::mod);
    }

    static boolean left(Guest g, Throwable error) {
        if (g.player == null || g.loggedOut) {
            return false;
        }
        if (!g.host.acts.faults.left(g.name, Guest.class.getName(), error)) {
            return false;
        }
        int[] used = g.lastUse;
        g.lastUse = Use.NONE;
        g.player.quantityOnly = false;
        ItemStack[] items = g.player.inventory.items;
        int slot = g.player.inventory.selectedSlot;
        items[slot] = items[slot] != null && items[slot].size <= 0 ? null : items[slot];
        if (used[0] == Use.BLOCK) {
            about(g, used[1], used[2], used[3]);
        }
        about(g, g.digX, g.digY, g.digZ);
        g.player.sendContent(g.player.menu);
        return true;
    }

    private static void about(Guest g, int x, int y, int z) {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (y + dy >= 0 && y + dy < 128 && g.player.world.isChunkLoaded(x + dx, y + dy, z + dz)) {
                        g.sendBlocks(ChangedBlocks.block(g.player.world, x + dx, y + dy, z + dz));
                    }
                }
            }
        }
    }

    private static boolean mod(String name) {
        return MODS.computeIfAbsent(name, type -> {
            try {
                return SideSplit.modClass(Class.forName(type, false, ModActs.class.getClassLoader()));
            } catch (ClassNotFoundException | LinkageError unknown) {
                return false;
            }
        });
    }
}
