package lazuria.multiplayer.game.menus;

import java.io.DataInputStream;
import java.io.IOException;
import lazuria.multiplayer.HostWire;
import lazuria.multiplayer.game.guest.Guest;
import lazuria.multiplayer.game.wire.SyncPacket;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.network.packet.InventoryMenuDataPacket;
import net.minecraft.network.packet.Packet;

/**
 * A menu's number for a guest (rule {@code menus.wide-data}). The original packet writes it as a short; a mod written
 * for single player gives its menu an int there (an IC2 BatBox's 40000 EU, which a guest read as -25536), so a
 * number a short does not hold goes on the side channel, whole.
 */
public final class MenuData {
    private MenuData() {
    }

    public static Packet of(int window, int id, int value) {
        if (value != (short) value) {
            return SyncPacket.of(SyncPacket.MENU_DATA, out -> HostWire.writeMenuData(out, window, id, value));
        }
        InventoryMenuDataPacket packet = new InventoryMenuDataPacket();
        packet.menuId = window;
        packet.dataId = id;
        packet.value = value;
        return packet;
    }

    /** Guest: into its open menu, when it is still that window, as the original packet's handler writes it. */
    public static void received(PlayerEntity player, DataInputStream in) throws IOException {
        int window = in.readInt();
        int id = in.readInt();
        int value = in.readInt();
        if (player != null && player.menu != null && player.menu.networkId == window) {
            player.menu.setData(id, value);
        }
    }
}
