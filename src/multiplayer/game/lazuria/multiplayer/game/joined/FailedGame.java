package lazuria.multiplayer.game.joined;

import lazuria.api.AdapterContext;
import lazuria.multiplayer.modcode.GameFailure;
import net.minecraft.client.Minecraft;
import net.minecraft.client.world.MultiplayerWorld;
import net.minecraft.network.packet.DisconnectPacket;

/** This client's game failed in its loop: its host is told why before the connection ends (rule {@code guest.failure-told}). */
public final class FailedGame {
    /** The time the connection's own thread has to write it: the game may end its process right behind this. */
    private static final long WRITTEN = 300;

    private FailedGame() {
    }

    public static void listen(AdapterContext context) {
        context.events().on(GameFailure.EVENT, 0, e -> tell((Minecraft) e.arg(0), (Throwable) e.arg(1)));
    }

    private static void tell(Minecraft mc, Throwable error) {
        if (!(mc.world instanceof MultiplayerWorld) || mc.getNetworkHandler() == null) {
            return;
        }
        mc.getNetworkHandler().sendPacketAndDisconnect(new DisconnectPacket(GameFailure.words(error, HostPlans::mod)));
        try {
            Thread.sleep(WRITTEN);
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
        }
    }
}
