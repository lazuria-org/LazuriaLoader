package lazuria.multiplayer.game.joined;

import java.lang.ref.WeakReference;
import lazuria.multiplayer.game.modcode.GuestInput;
import lazuria.multiplayer.game.server.Host;
import lazuria.multiplayer.game.server.PlayerDirectory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.network.handler.ClientNetworkHandler;
import net.minecraft.client.options.KeyBinding;
import net.minecraft.client.render.Window;

/**
 * Who is online, drawn while a key is held (rule {@code guest.player-list}): on a guest as its host told it, whatever
 * world each is in, and on a LAN host's own client. A grid as BetaTweaks draws it for its own server, one place each.
 */
public final class PlayerList {
    private static final int TAB = 15;
    /** The name BetaTweaks gives its key, which its own server's list hangs on: the player's choice counts for this one too. */
    private static final String KEY = "List Players";
    private static final int ROWS = 20;
    private static final int WIDEST = 300;
    private static final int HIGH = 9;
    private static WeakReference<ClientNetworkHandler> from = new WeakReference<>(null);
    private static String[] names = {};
    private static int places;

    private PlayerList() {
    }

    static void told(ClientNetworkHandler host, String online, int most) {
        from = new WeakReference<>(host);
        names = online.split(", ");
        places = most;
    }

    /** At the end of a frame's overlay. */
    public static void draw(Minecraft mc) {
        if (mc == null || mc.world == null || mc.screen != null || mc.options.hideGui || !GuestInput.pressed(key(mc))) {
            return;
        }
        Host host = Host.running;
        if (host != null && !host.settings.dedicated()) {
            grid(mc, PlayerDirectory.listNames(host).split(", "), PlayerDirectory.places(host));
        } else if (mc.getNetworkHandler() != null && mc.getNetworkHandler() == from.get()) {
            grid(mc, names, places);
        }
    }

    private static int key(Minecraft mc) {
        for (KeyBinding binding : mc.options.keyBindings) {
            if (KEY.equals(binding.name)) {
                return binding.keyCode;
            }
        }
        return TAB;
    }

    private static void grid(Minecraft mc, String[] online, int most) {
        int cells = Math.min(WIDEST * ROWS, Math.max(most, online.length));
        int columns = (cells + ROWS - 1) / ROWS;
        int rows = (cells + columns - 1) / columns;
        int wide = Math.min(WIDEST / 2, WIDEST / columns);
        int left = (new Window(mc.options, mc.width, mc.height).getWidth() - columns * wide) / 2;
        int top = HIGH + 1;
        mc.gui.fill(left - 1, top - 1, left + columns * wide, top + rows * HIGH, 0x80000000);
        for (int i = 0; i < cells; i++) {
            int x = left + i % columns * wide;
            int y = top + i / columns * HIGH;
            mc.gui.fill(x, y, x + wide - 1, y + HIGH - 1, 0x20ffffff);
            if (i < online.length) {
                mc.textRenderer.drawWithShadow(online[i], x, y, 0xffffff);
            }
        }
    }
}
