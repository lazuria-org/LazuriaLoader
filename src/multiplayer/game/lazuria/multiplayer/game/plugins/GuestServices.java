package lazuria.multiplayer.game.plugins;

import java.util.List;
import lazuria.core.KeptOut;
import lazuria.multiplayer.game.guest.GuestPlayer;
import lazuria.multiplayer.game.server.PlayerDirectory;
import lazuria.multiplayer.game.world.ChunkResidency;
import lazuria.multiplayer.plugins.api.ServerPlugin.Grant;
import lazuria.multiplayer.plugins.api.ServerPlugin.Position;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

/** The only game-side operations needed for native travel and starter supplies. */
final class GuestServices {
    private GuestServices() { }

    private static boolean ready(GuestPlayer player) {
        return !player.removed && player.health > 0 && !player.isSleeping() && player.menu == player.playerMenu
                && player.inventory.getCursorItem() == null;
    }

    private static boolean clear(World world, int x, int y, int z) {
        return y > 0 && y <= 126 && world.isSolidBlock(x, y - 1, z) && world.getBlock(x, y - 1, z) != 81
                && world.getBlock(x, y, z) == 0 && world.getBlock(x, y + 1, z) == 0;
    }

    /** A Beta world spawn can carry a nominal Y. Only consider the surface of nearby loaded columns. */
    static Position spawn(World world) {
        net.minecraft.util.math.Vec3i at = world.getSpawnPoint();
        int dim = world.dimension.id;
        Position original = new Position(dim, at.x, at.y, at.z);
        if (dim != 0 || world.isChunkLoaded(at.x, 64, at.z) && clear(world, at.x, at.y, at.z)) return original;
        for (int ring = 0; ring <= 4; ring++) {
            for (int dx = -ring; dx <= ring; dx++) {
                for (int dz = -ring; dz <= ring; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != ring) continue;
                    int x = at.x + dx, z = at.z + dz;
                    if (!world.isChunkLoaded(x, 64, z)) continue;
                    int y = 128;
                    while (y > 0 && world.getBlock(x, y - 1, z) == 0) y--;
                    if (clear(world, x, y, z)) return new Position(dim, x, y, z);
                }
            }
        }
        return original;
    }

    static boolean travel(GuestPlayer player, Position at) {
        World world = player.world;
        if (!ready(player) || player.vehicle != null || at == null || at.dimension != world.dimension.id
                || at.y < 1 || at.y > 126 || Math.abs((long) at.x) >= 30000000L
                || Math.abs((long) at.z) >= 30000000L) return false;
        return ChunkResidency.checkColumn(world, at.x, at.z, () -> {
            if (!clear(world, at.x, at.y, at.z)) return false;
            player.velocityX = player.velocityY = player.velocityZ = 0;
            player.fallDistance = 0;
            PlayerDirectory.teleport(player, at.x + 0.5, at.y, at.z + 0.5, player.yaw, player.pitch);
            player.guest.view.moved();
            return true;
        });
    }

    /** Validate and stage every stack before publishing any slot. Never spill or merge into tagged stacks. */
    static boolean deliver(GuestPlayer player, List<Grant> grants) {
        if (!ready(player) || grants.isEmpty() || grants.size() > 36) return false;
        ItemStack[] main = player.inventory.items;
        int[] slots = new int[grants.size()];
        int free = 0;
        for (int i = 0; i < Math.min(36, main.length) && free < slots.length; i++) {
            if (main[i] == null) slots[free++] = i;
        }
        if (free < slots.length) return false;
        ItemStack[] stacks = new ItemStack[slots.length];
        for (int i = 0; i < stacks.length; i++) {
            Grant spec = grants.get(i);
            if (spec == null || spec.id >= Item.BY_ID.length || Item.BY_ID[spec.id] == null
                    || KeptOut.contains(spec.id)) return false;
            ItemStack stack = new ItemStack(spec.id, spec.count, 0);
            if (stack.size > stack.getMaxSize() || stack.size > player.inventory.getMaxStackSize()) return false;
            stacks[i] = stack;
        }
        for (int slot : slots) if (main[slot] != null) return false;
        for (int i = 0; i < slots.length; i++) main[slots[i]] = stacks[i];
        player.inventory.markDirty();
        player.sendContent(player.playerMenu);
        return true;
    }
}
