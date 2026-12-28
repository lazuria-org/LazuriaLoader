package lazuria.multiplayer.game.joined;

import lazuria.multiplayer.game.menus.HostScreens;
import lazuria.multiplayer.rules.HeldLines;
import net.minecraft.client.Minecraft;

/**
 * Guest: the chat lines its own copy of a mod's screen says, which wait for the host's (rule {@code menus.screen-lines},
 * {@link HeldLines}).
 */
public final class ScreenLines {
    private static final HeldLines LINES = new HeldLines();
    private static int ticks;
    private static boolean showing;

    private ScreenLines() {
    }

    /** A line comes into this client's chat: true when it waits, and is not shown now. */
    public static boolean waits(String line) {
        if (showing || !GuestSync.joined()) {
            return false;
        }
        if (HostScreens.taking()) {
            LINES.said(line, ticks);
            return true;
        }
        LINES.heard(line);
        return false;
    }

    static void tick(Minecraft mc) {
        ticks++;
        for (String line : LINES.due(ticks)) {
            showing = true;
            try {
                mc.gui.addChatMessage(line);
            } finally {
                showing = false;
            }
        }
    }

    static void clear() {
        LINES.clear();
    }
}
