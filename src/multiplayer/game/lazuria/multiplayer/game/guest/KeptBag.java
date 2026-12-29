package lazuria.multiplayer.game.guest;

import java.util.List;
import lazuria.multiplayer.rules.KeptThings;
import net.minecraft.entity.mob.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtList;

/**
 * What a dead guest keeps with Single Player Commands' keep-items (rule {@code players.kept-things}). The mod holds one bag
 * for its one player, in memory, and fills the next player it makes from it. A guest's bag is its own: in its file from
 * its death on, so that it is there after the guest left dead or the host stopped, and back in its inventory once, as
 * it lives again, whatever the mod's switch says by then. The mod's code asks here ({@code KeptItemsPatch}); a player
 * that is no guest has the mod's own way.
 */
public final class KeptBag {
    private static final String TAG = "lazuria:kept";

    private KeptBag() {
    }

    /** The bag the mod's death code fills. */
    public static Object filled(Object own, Object player) {
        if (!(player instanceof GuestPlayer) || ((GuestPlayer) player).guest == null) {
            return own;
        }
        Guest guest = ((GuestPlayer) player).guest;
        if (guest.kept == null) {
            guest.kept = new PlayerInventory(null);
        }
        return guest.kept;
    }

    /** The bag the mod's code for a new player empties: none for a guest, which gets its things from the host. */
    public static Object emptied(Object own, Object player) {
        return player instanceof GuestPlayer ? null : own;
    }

    /** What the mod's field holds once a new bag is put there: for a guest's player what it held. */
    public static Object put(Object bag, Object player, Object own) {
        return player instanceof GuestPlayer ? own : bag;
    }

    /** A guest is about to die: what it was still to have back, if some mod gave it its life, goes the way of the rest. */
    static void dies(GuestPlayer player) {
        back(player);
    }

    /** It died, and its file says at once what it keeps: a host that ends now has it still. */
    static void died(GuestPlayer player) {
        if (holds(player.guest)) {
            player.guest.host.files.save(player);
        } else {
            player.guest.kept = null;
        }
    }

    private static boolean holds(Guest guest) {
        return guest.kept != null && !(KeptThings.none(guest.kept.items) && KeptThings.none(guest.kept.armor));
    }

    /**
     * A guest is in the world, just joined or alive again: it has its things back if it lives, and its client is told of its
     * inventory. From here on its file has them in its pack, and none to come.
     */
    public static void begins(GuestPlayer player) {
        boolean had = player.health > 0 && back(player);
        player.listen(player.playerMenu);
        if (had) {
            player.guest.host.files.save(player);
        }
    }

    /** The guest has its things back, once; true when there were any. */
    private static boolean back(GuestPlayer player) {
        Guest guest = player.guest;
        if (!holds(guest)) {
            return false;
        }
        PlayerInventory kept = guest.kept;
        guest.kept = null;
        List<ItemStack> left = KeptThings.back(player.inventory.items, kept.items);
        left.addAll(KeptThings.back(player.inventory.armor, kept.armor));
        for (ItemStack stack : left) {
            if (!player.inventory.addItem(stack)) {
                player.dropItem(stack, false);
            }
        }
        return true;
    }

    /** The guest's file is written. */
    public static void write(Guest guest, NbtCompound file) {
        if (holds(guest)) {
            NbtCompound bag = new NbtCompound();
            bag.put("Inventory", guest.kept.writeNbt(new NbtList()));
            file.put(TAG, bag);
        }
    }

    /** The guest's file is read, as it joins. */
    public static void read(Guest guest, NbtCompound file) {
        guest.kept = null;
        if (file.contains(TAG)) {
            guest.kept = new PlayerInventory(null);
            guest.kept.readNbt(file.getCompound(TAG).getList("Inventory"));
        }
    }
}
