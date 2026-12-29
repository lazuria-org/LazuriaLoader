package lazuria.multiplayer.game.joined;

import lazuria.multiplayer.game.menus.HostScreens;
import lazuria.multiplayer.rules.HeldLines;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MultiplayerInteractionManager;

/**
 * Guest: the chat lines its own copy of a mod's screen says, or a mod's code as this player uses what it holds, which
 * wait for the host's (rule {@code menus.screen-lines}, {@link HeldLines}).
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
        if (HostScreens.taking() || using()) {
            LINES.said(line, ticks);
            return true;
        }
        LINES.heard(line);
        return false;
    }

    /** Whether the line is said in this player's use of a block, an item or an entity, which the host runs too. */
    private static boolean using() {
        for (StackTraceElement caller : new Throwable().getStackTrace()) {
            if (caller.getClassName().equals(MultiplayerInteractionManager.class.getName())) {
                return true;
            }
        }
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
