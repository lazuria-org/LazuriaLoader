package lazuria.multiplayer.game.menus;

import java.io.DataInputStream;
import java.io.IOException;
import lazuria.core.Hooks;
import lazuria.multiplayer.HostWire;
import lazuria.multiplayer.game.guest.Guest;
import lazuria.multiplayer.game.guest.GuestPlayer;
import lazuria.multiplayer.game.joined.GuestSync;
import lazuria.multiplayer.game.wire.SyncPacket;
import net.minecraft.client.ClientPlayerInteractionManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.item.ItemStack;

/**
 * A 1.2.5 mod's screen a guest looks at, kept on the host too (rule {@code menus.host-screen}). A single-player mod's
 * screen is part of its machine: a button sets the block entity's setting, a text field its name, and the closing code
 * applies the settings or lets the machine go on. On a guest that code changed the guest's copy alone: a Logistics
 * supplier pipe, which waits while its screen is open, waited for good. The host builds the screen as the guest's
 * action opens it, keeps it, and gives it the guest's clicks, keys and closing, as that guest's action. The slots'
 * clicks stay the menu's own packets.
 */
public final class HostScreens {
    /** Asked with a class name: true when a 1.2.5 mod's. */
    private static final String ERA_CLASS = "hosting.era-class";
    public static final int PRESSED = 0;
    public static final int RELEASED = 1;
    public static final int KEY = 2;
    private static final int CLOSED = 3;
    private static final int ESCAPE = 1;
    /** Guest: the screen whose class the host was told of last. */
    private static Screen told;

    private HostScreens() {
    }

    private static boolean ofMod(Screen screen) {
        return Boolean.TRUE.equals(Hooks.fire(ERA_CLASS, screen.getClass().getName()).result());
    }

    /** Host: a screen the guest's action opened; the one before it closes. */
    static void opened(GuestPlayer p, Screen screen) {
        closed(p.guest);
        if (ofMod(screen)) {
            p.guest.screen = screen;
            run(p.guest, screen, () -> screen.init(p.guest.host.mc, 427, 240)); // the guest's own size comes with its input
        }
    }

    /** Host: the guest's screen is gone: its closing code runs, once. */
    public static void closed(Guest g) {
        Screen screen = g.screen;
        g.screen = null;
        if (screen != null && g.player != null) {
            run(g, screen, screen::removed);
        }
    }

    /** Host: what the guest did in its screen, done in the host's. */
    public static void received(Guest g, DataInputStream in) throws IOException {
        HostWire.ScreenInput input = new HostWire.ScreenInput(in);
        Screen screen = g.screen;
        if (screen == null || g.player == null || !screen.getClass().getName().equals(input.screenClass)) {
            return;
        }
        if (input.kind == CLOSED) {
            closed(g);
            return;
        }
        run(g, screen, () -> {
            if (screen.width != input.width || screen.height != input.height) {
                screen.init(g.host.mc, input.width, input.height);
            }
            if (input.kind == PRESSED) {
                screen.mouseClicked(input.a, input.b, input.c);
            } else if (input.kind == RELEASED) {
                screen.mouseReleased(input.a, input.b, input.c);
            } else if (input.kind == KEY) {
                screen.keyPressed((char) input.a, input.b);
            }
        });
    }

    /** As the guest's action, with its screen open and no click of a slot; a screen's own error fails that alone. */
    private static void run(Guest g, Screen screen, Runnable act) {
        Minecraft mc = g.host.mc;
        String name = screen.getClass().getName();
        g.host.faults.call(name, "the screen " + name, g.host.ticks, () -> {
            ClientPlayerInteractionManager manager = mc.interactionManager;
            Screen shown = mc.screen;
            mc.interactionManager = new NoClicks(mc);
            mc.screen = screen;
            try {
                g.host.as(g.player, act);
            } finally {
                mc.interactionManager = manager;
                mc.screen = shown;
            }
            return Boolean.TRUE;
        });
    }

    /** A slot's click and the menu's closing reach the host as the original packets: not twice. */
    private static final class NoClicks extends ClientPlayerInteractionManager {
        NoClicks(Minecraft mc) {
            super(mc);
        }

        @Override
        public ItemStack clickSlot(int menu, int slot, int button, boolean quickMove, PlayerEntity player) {
            return null;
        }

        @Override
        public void closeMenu(int menu, PlayerEntity player) {
        }
    }

    /** Guest: a click or a key its open screen is about to take; the host hears of it before what it leads to. */
    public static void tell(Screen screen, int kind, int a, int b, int c) {
        Minecraft mc = GuestSync.minecraft;
        if (!GuestSync.joined() || mc == null || mc.getNetworkHandler() == null || kind == KEY && b == ESCAPE
                || !ofMod(screen)) {
            return;
        }
        told = screen;
        send(mc, screen, kind, a, b, c);
    }

    /** Guest: each tick, a mod's screen that opened is remembered, and one that is gone told of. */
    public static void tick(Minecraft mc) {
        if (told != null && mc.screen != told) {
            send(mc, told, CLOSED, 0, 0, 0);
            told = null;
        }
        if (told == null && mc.screen != null && ofMod(mc.screen)) {
            told = mc.screen;
        }
    }

    private static void send(Minecraft mc, Screen screen, int kind, int a, int b, int c) {
        mc.getNetworkHandler().sendPacket(SyncPacket.of(SyncPacket.SCREEN, out -> HostWire.writeScreenInput(out,
                screen.getClass().getName(), kind, new int[] {a, b, c, screen.width, screen.height})));
    }
}
