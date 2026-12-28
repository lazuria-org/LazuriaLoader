package lazuria.tests.accept.guest.together;

import java.util.zip.CRC32;
import net.minecraft.client.entity.mob.player.ClientPlayerEntity;
import net.minecraft.inventory.slot.InventorySlot;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;

/**
 * What a player's stacks hold beyond their item, count and damage (a bee's genes, a backpack's content, a supplier
 * pipe's order), which the trace does not write: each such stack of the inventory ({@code I<slot>}), the cursor
 * ({@code C}) and the open menu ({@code M<slot>}) by the hash of its save data, one line for a player.
 */
final class Tags {
    private Tags() {
    }

    static String of(ClientPlayerEntity player) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < player.inventory.items.length; i++) {
            add(out, "I" + i, player.inventory.items[i]);
        }
        add(out, "C", player.inventory.getCursorItem());
        for (int i = 0; player.menu != player.playerMenu && i < player.menu.slots.size(); i++) {
            add(out, "M" + i, ((InventorySlot) player.menu.slots.get(i)).getItem());
        }
        return out.toString().trim();
    }

    /** The first stack whose data is another on the guest: its place, its item, the host's data and the guest's; or null. */
    static String differ(ClientPlayerEntity player, String host, String guest) {
        java.util.List<String> shown = java.util.Arrays.asList(guest.split(" "));
        java.util.List<String> held = java.util.Arrays.asList(host.split(" "));
        for (int i = 0; i < 2; i++) {
            for (String one : i == 0 ? held : shown) {
                if (!one.isEmpty() && !(i == 0 ? shown : held).contains(one)) {
                    String place = one.substring(0, one.indexOf('='));
                    ItemStack stack = place.equals("C") ? player.inventory.getCursorItem() : place.charAt(0) == 'I'
                            ? player.inventory.items[Integer.parseInt(place.substring(1))] : null;
                    return "stack-data " + one + (i == 0 ? " on the host" : " on the guest alone") + ", "
                            + HostedGame.text(HostedGame.triple(stack)) + " " + (stack == null ? "" : new String(saved(stack),
                            java.nio.charset.StandardCharsets.ISO_8859_1).replaceAll("[^ -~]+", "."));
                }
            }
        }
        return null;
    }

    private static void add(StringBuilder out, String place, ItemStack stack) {
        String data = stack == null ? "" : data(stack);
        if (!data.isEmpty()) {
            out.append(place).append('=').append(data).append(' ');
        }
    }

    /** Each item on the ground with data of its own, by its entity's number. */
    static String ground(net.minecraft.world.World world) {
        java.util.TreeMap<Integer, String> out = new java.util.TreeMap<>();
        for (Object o : world.entities) {
            if (o instanceof net.minecraft.entity.ItemEntity && !((net.minecraft.entity.ItemEntity) o).removed) {
                String data = data(((net.minecraft.entity.ItemEntity) o).item);
                if (!data.isEmpty()) {
                    out.put(((net.minecraft.entity.ItemEntity) o).networkId, data);
                }
            }
        }
        return out.toString();
    }

    /** The hash of a stack's save data when it holds more than item, count and damage, else {@code ""}. */
    static String data(ItemStack stack) {
        byte[] plain = saved(new ItemStack(stack.id, stack.size, stack.getMetadata()));
        byte[] whole = saved(stack);
        if (java.util.Arrays.equals(plain, whole)) {
            return "";
        }
        CRC32 crc = new CRC32();
        crc.update(whole);
        return Long.toHexString(crc.getValue());
    }

    static byte[] saved(ItemStack stack) {
        NbtCompound data = new NbtCompound();
        stack.writeNbt(data);
        java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
        net.minecraft.nbt.NbtElement.serialize(data, new java.io.DataOutputStream(bytes));
        return bytes.toByteArray();
    }
}
