package lazuria.multiplayer.game.guest;

import lazuria.multiplayer.game.menus.GuestMenus;
import lazuria.multiplayer.game.server.Logins;
import lazuria.multiplayer.game.server.OnlineMode;
import lazuria.multiplayer.game.wire.Payloads;
import lazuria.multiplayer.game.wire.SyncPacket;
import net.minecraft.network.PacketHandler;
import net.minecraft.network.packet.ChatMessagePacket;
import net.minecraft.network.packet.CloseInventoryMenuPacket;
import net.minecraft.network.packet.DisconnectPacket;
import net.minecraft.network.packet.EntityAnimationPacket;
import net.minecraft.network.packet.HandshakePacket;
import net.minecraft.network.packet.InventoryMenuClickSlotPacket;
import net.minecraft.network.packet.InventoryMenuConfirmPacket;
import net.minecraft.network.packet.LoginPacket;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.PlayerHandActionPacket;
import net.minecraft.network.packet.PlayerInteractEntityPacket;
import net.minecraft.network.packet.PlayerMovePacket;
import net.minecraft.network.packet.PlayerMovementActionPacket;
import net.minecraft.network.packet.PlayerRespawnPacket;
import net.minecraft.network.packet.PlayerUsePacket;
import net.minecraft.network.packet.SelectSlotPacket;
import net.minecraft.network.packet.SignUpdatePacket;

/**
 * The host's side of one guest connection. Every handler runs on the game thread, from the host's
 * tick; the guest is untrusted, so each one checks state and range before it acts.
 */
public final class GuestHandler extends PacketHandler {
    private final Guest guest;

    GuestHandler(Guest guest) {
        this.guest = guest;
    }

    /** The guest whose packets this handler takes. */
    public Guest guest() {
        return guest;
    }

    @Override
    public boolean isServer() {
        return true;
    }

    private boolean playing() {
        if (guest.closed || guest.ghost) {
            return false;
        }
        if (guest.player == null) {
            if (guest.authentication == null) guest.kick("Protocol error"); // the official login handler's answer to any other packet
            return false;
        }
        return true;
    }

    @Override
    public void handleHandshake(HandshakePacket packet) {
        if (guest.authentication != null) return;
        if (guest.player == null && !guest.closed) {
            guest.name = packet.key;
            guest.send(new HandshakePacket(OnlineMode.handshake(guest)));
        }
    }

    @Override
    public void handleLogin(LoginPacket packet) {
        if (guest.authentication != null) return;
        if (guest.player == null && !guest.closed) {
            guest.login.named(packet.username);
        }
        if (guest.player == null && !guest.closed && !Logins.answeredPlan(guest, packet)
                && OnlineMode.admit(guest, packet)) {
            guest.host.logins.login(guest, packet);
        }
    }

    @Override
    public void handlePlayerMove(PlayerMovePacket packet) {
        if (playing()) {
            boolean asleep = guest.player.isSleeping();
            GuestMotion.moved(guest, packet);
            if (playing()) {
                guest.stood.at(guest.player.x, lazuria.multiplayer.game.entities.EntityViews.feet(guest.player),
                        guest.player.z);
            }
            // as the official server's move handler ends: the square follows a move it took, not one
            // it refused while a place it sent waits for its echo, nor a sleeping player's (rule players.sleep-move)
            if (playing() && !guest.placement.pending() && !asleep) {
                guest.view.moved();
            }
        }
    }

    @Override
    public void handlePlayerHandAction(PlayerHandActionPacket packet) {
        if (playing()) {
            GuestActions.dig(guest, packet.action, packet.x, packet.y, packet.z, packet.face);
        }
    }

    @Override
    public void handlePlayerUse(PlayerUsePacket packet) {
        if (playing()) {
            GuestActions.use(guest, packet.x, packet.y, packet.z, packet.face, packet.itemInHand);
        }
    }

    @Override
    public void handleSelectSlot(SelectSlotPacket packet) {
        if (playing() && packet.slot >= 0 && packet.slot < 9) {
            guest.player.inventory.selectedSlot = packet.slot;
        }
    }

    @Override
    public void handleChatMessage(ChatMessagePacket packet) {
        if (guest.authentication != null && guest.authentication.chat(packet.message)) return;
        if (playing()) {
            guest.host.console.chat(guest, packet.message);
        }
    }

    @Override
    public void handleEntityAnimation(EntityAnimationPacket packet) {
        if (playing() && packet.action == 1) {
            guest.player.swingArm(); // shown to its watchers only when it was not swinging yet (rule players.swing)
        }
    }

    @Override
    public void handlePlayerMovementAction(PlayerMovementActionPacket packet) {
        if (playing()) {
            GuestMotion.action(guest, packet.action);
        }
    }

    @Override
    public void handleInteractEntity(PlayerInteractEntityPacket packet) {
        if (playing()) {
            GuestActions.interact(guest, packet.targetId, packet.action);
        }
    }

    @Override
    public void handlePlayerRespawn(PlayerRespawnPacket packet) {
        if (playing() && guest.player.health <= 0) {
            guest.host.logins.respawn(guest);
        }
    }

    @Override
    public void handleInventoryMenuClickSlot(InventoryMenuClickSlotPacket packet) {
        if (playing()) {
            GuestMenus.click(guest, packet);
        }
    }

    @Override
    public void handleCloseInventoryMenu(CloseInventoryMenuPacket packet) {
        if (playing()) {
            GuestMenus.close(guest);
        }
    }

    @Override
    public void handleInventoryMenuConfirm(InventoryMenuConfirmPacket packet) {
        Short action = playing() ? guest.refused.get(guest.player.menu) : null;
        if (action != null && (packet.menuId == guest.player.menu.networkId
                || GuestMenus.pending(guest, packet.menuId, guest.player.menu)) && packet.interactionId == action) {
            guest.refused.remove(guest.player.menu);
        }
    }

    @Override
    public void handleSignBlockEntityUpdate(SignUpdatePacket packet) {
        if (playing()) {
            GuestActions.sign(guest, packet.x, packet.y, packet.z, packet.lines);
        }
    }

    @Override
    public void handleDisconnect(DisconnectPacket packet) {
        if (guest.player == null) {
            if (guest.authentication != null) { guest.quitting = true; return; }
            playing(); // a quit before the login is one more packet the official login handler refuses
            return;
        }
        String failed = lazuria.multiplayer.modcode.GameFailure.told(packet.reason); // rule guest.failure-told
        if (failed != null && !guest.quitting) {
            guest.leaveReason = failed;
        }
        // as the official server: the packets already read this tick still run, then the leave (rule guests.quit)
        guest.quitting = true;
    }

    @Override
    public void onDisconnect(String reason, Object[] args) {
        if (!guest.gone && !guest.quitting) {
            // as a quit: the official server's error handling tells every player, the leaving one too, then
            // logs the player out, with the connection's own reason (after a kick: the client's end of stream)
            guest.quitting = true;
            guest.leaveReason = reason;
        }
    }

    /** The host side channel from a guest: the menu its client has open. */
    public void sideChannel(int kind, java.io.DataInputStream in) throws java.io.IOException {
        if (guest.player == null && guest.host.accounts != null) return;
        if (guest.vanilla) throw new java.io.IOException("host-sync not negotiated");
        if (kind == SyncPacket.DECLARE && guest.player != null) {
            lazuria.multiplayer.HostWire.Declare declare = new lazuria.multiplayer.HostWire.Declare(in);
            guest.declaredMenu = declare.menuClass;
            guest.declaredSlots = declare.slots;
            net.minecraft.inventory.menu.InventoryMenu menu = guest.player.menu;
            if (menu.getClass().getName().equals(declare.menuClass) && declare.slots > menu.slots.size()) {
                // its clicks past the host's slots would end its connection (rule menus.click-range)
                guest.note(guest.name + "'s " + declare.menuClass + " has " + declare.slots + " slots, the host's "
                        + menu.slots.size());
            }
        } else if (kind == SyncPacket.SCREEN) {
            lazuria.multiplayer.game.menus.HostScreens.received(guest, in);
        } else if (kind == SyncPacket.PAYLOAD) {
            Payloads.fromGuest(guest, in);
        }
    }

    @Override
    public void handleUnknownPacket(Packet packet) {
        guest.note("ignored " + packet.getClass().getName() + " from " + guest.name);
    }
}
