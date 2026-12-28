package lazuria.multiplayer.game.menus;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import lazuria.multiplayer.HostWire;
import lazuria.multiplayer.game.guest.Guest;
import lazuria.multiplayer.game.wire.SyncPacket;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.inventory.menu.InventoryMenu;
import net.minecraft.inventory.slot.InventorySlot;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtIo;
import net.minecraft.network.packet.InventoryMenuContentPacket;
import net.minecraft.network.packet.InventoryMenuSlotContentPacket;

/**
 * What a guest's stacks carry beyond their item, count and damage (rule {@code menus.stack-data}): the original slot
 * and window packets hold those three alone, so a 1.2.5 stack's tag (a bee's genes, a backpack's content) never reached
 * the guest, whose client named, drew and opened an empty one. Whatever a stack saves besides the three follows the
 * packet on the side channel, as the save data itself, whichever mod keeps it there.
 */
public final class StackData {
    private StackData() {
    }

    /** Sends a slot, then what its stack carries. */
    public static void send(Guest g, InventoryMenuSlotContentPacket packet) {
        g.send(packet);
        behind(g, packet.menuId, packet.slot, packet.item);
    }

    /** Sends a whole window, then what its stacks carry. */
    static void send(Guest g, InventoryMenuContentPacket packet) {
        g.send(packet);
        behind(g, packet.menuId, 0, packet.items);
    }

    /**
     * Sends what a slot's stack carries, the stack itself being what the guest has: its own act changed the data on the
     * host alone. Forestry's beealyzer and backpacks write what is laid in them into the item in hand only there.
     */
    public static void alone(Guest g, int window, int slot, ItemStack stack) {
        behind(g, window, slot, stack);
    }

    private static void behind(Guest g, int window, int first, ItemStack... stacks) {
        Map<Integer, byte[]> slots = new LinkedHashMap<>();
        for (int i = 0; i < stacks.length; i++) {
            byte[] data = of(stacks[i]);
            if (data != null) {
                slots.put(first + i, data);
            }
        }
        if (!slots.isEmpty()) {
            g.send(SyncPacket.of(SyncPacket.STACK_DATA, out -> HostWire.writeStackData(out, window, slots)));
        }
    }

    /** The window of an item on the ground: its slot is the entity's number. */
    private static final int GROUND = -2;

    /** Sends what an item on the ground carries, behind the packet that shows it to the guest. */
    public static void ground(Guest g, net.minecraft.entity.ItemEntity item) {
        behind(g, GROUND, item.networkId, item.item);
    }

    /**
     * The save data of a stack that saves more than the game's three numbers, else null. StationAPI's own data is
     * left to StationAPI, whose packets carry it.
     */
    static byte[] of(ItemStack stack) {
        if (stack == null) {
            return null;
        }
        NbtCompound data = new NbtCompound();
        stack.writeNbt(data);
        for (Object o : data.getValues()) {
            String name = ((NbtElement) o).getName();
            if (!name.equals("id") && !name.equals("Count") && !name.equals("Damage") && !name.startsWith("stationapi:")) {
                return SyncPacket.nbt(data);
            }
        }
        return null;
    }

    /** Guest: into the stacks the packet before it put there; a window closed meanwhile has none. */
    public static void received(PlayerEntity player, DataInputStream in) throws IOException {
        int window = in.readInt();
        Map<Integer, byte[]> slots = HostWire.readStackData(in);
        if (player == null) {
            return;
        }
        InventoryMenu menu = window == 0 ? player.playerMenu : player.menu != null && player.menu.networkId == window
                ? player.menu : null;
        for (Map.Entry<Integer, byte[]> slot : slots.entrySet()) {
            int at = slot.getKey();
            net.minecraft.entity.Entity entity = window == GROUND ? ((net.minecraft.client.world.MultiplayerWorld)
                    player.world).getEntity(at) : null;
            ItemStack stack = entity instanceof net.minecraft.entity.ItemEntity
                    ? ((net.minecraft.entity.ItemEntity) entity).item : window == -1 ? player.inventory.getCursorItem()
                    : menu == null || at < 0 || at >= menu.slots.size() ? null : ((InventorySlot) menu.slots.get(at)).getItem();
            NbtCompound data = NbtIo.read(new DataInputStream(new ByteArrayInputStream(slot.getValue())));
            if (stack != null && stack.id == data.getShort("id")) {
                stack.readNbt(data);
            }
        }
    }
}
