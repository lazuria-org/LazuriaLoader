package lazuria.multiplayer.game.menus;

import java.io.DataInputStream;
import java.io.IOException;
import lazuria.core.Hooks;
import lazuria.multiplayer.HostWire;
import lazuria.multiplayer.game.guest.Guest;
import lazuria.multiplayer.game.guest.GuestPlayer;
import lazuria.multiplayer.game.guest.Use;
import lazuria.multiplayer.game.joined.GuestSync;
import lazuria.multiplayer.game.modcode.GuestInput;
import lazuria.multiplayer.game.modcode.ReplayMask;
import lazuria.multiplayer.game.wire.SyncPacket;
import lazuria.multiplayer.rules.HeldKeys;
import lazuria.multiplayer.rules.ScreenActs;
import lazuria.multiplayer.rules.SharedScreen;
import lazuria.multiplayer.rules.UseRange;
import net.minecraft.client.ClientPlayerInteractionManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.item.ItemStack;

/**
 * A 1.2.5 or classic mod's screen a guest looks at, kept on the host too (rule {@code menus.host-screen}). Such a mod's
 * screen is part of its machine: a button sets the block entity's setting, a text field its name, and the closing code
 * applies the settings or lets the machine go on. On a guest that code changed the guest's copy alone: a Logistics
 * supplier pipe, which waits while its screen is open, waited for good. The host builds the screen as the guest's
 * action opens it, keeps it, and gives it the guest's clicks, keys and closing, as that guest's action. The slots'
 * clicks stay the menu's own packets. A message the guest's screen sends during an input the host replayed is dropped
 * ({@link ScreenActs}): RedPower's display pushed each typed key twice.
 */
public final class HostScreens {
    /** Asked with a class name: true when a 1.2.5 mod's. */
    private static final String ERA_CLASS = "hosting.era-class";
    /** Asked with a class name: true when a classic mod's, not one of the game's that it replaced. */
    private static final String CLASSIC_CLASS = "hosting.classic-class";
    public static final int PRESSED = 0;
    public static final int RELEASED = 1;
    public static final int KEY = 2;
    private static final int CLOSED = 3;
    private static final int MARK = 4;
    private static final int WHEEL = 5;
    private static final int HELD = 6;
    private static final int ESCAPE = 1;
    /** Guest: the number of the last input told of, and of the one running now (0: none). */
    private static int inputs;
    private static int running;
    /** Guest: the held keys the host last heard of, and the connection it heard of them on. */
    private static int told;
    private static Object toldOn;

    public static void left() {
        toldOn = null;
    }
    /** Host: the turn of a guest's wheel its screen has not asked for yet, and whether it is being given. */
    private static int wheel;
    private static boolean wheeling;

    private HostScreens() {
    }

    /** Guest: the open screen when the host has it too, and what runs when the host has a part in its opening. */
    private static final SharedScreen SHARED = new SharedScreen();
    private static final java.util.Set<String> CAUSES = new java.util.HashSet<>(java.util.Arrays.asList(
            net.minecraft.client.MultiplayerInteractionManager.class.getName(), net.minecraft.network.Connection.class.getName()));

    /** Guest: a screen is about to open. */
    public static void opens(Screen screen) {
        if (GuestSync.joined() && screen != null && ofMod(screen)) {
            SHARED.opens(screen, running != 0, new Throwable().getStackTrace(), CAUSES);
        }
    }

    /** Guest: the host says that it has the open screen too. */
    public static void hosts(Screen screen) {
        SHARED.opens(screen, true, new StackTraceElement[0], CAUSES);
    }

    /** Guest: whether the host is told of what is done in the screen: a mod's, with a menu or known to the host. */
    private static boolean told(Screen screen) {
        return ofMod(screen) && (SHARED.has(screen) || GuestMenus.menuOf(screen) != null);
    }

    private static boolean ofMod(Screen screen) {
        String name = screen.getClass().getName();
        return Boolean.TRUE.equals(Hooks.fire(ERA_CLASS, name).result())
                || Boolean.TRUE.equals(Hooks.fire(CLASSIC_CLASS, name).result());
    }

    /** Host: a screen the guest's action opened; the one before it closes. */
    static void opened(GuestPlayer p, Screen screen, MenuBlock origin) {
        closed(p.guest);
        if (ofMod(screen)) {
            p.guest.screen = screen;
            p.guest.screenBlock = origin;
            run(p.guest, screen, () -> screen.init(p.guest.host.mc, 427, 240)); // the guest's own size comes with its input
        }
    }

    /** The window that names a screen without a menu in the menu message. */
    public static final int NO_MENU = -1;

    /**
     * Host: a mod's screen without a menu, which nothing else tells the guest of (rule {@code menus.screen-alone}). A
     * mod that opens it in single player alone left the guest with none while the host had one open for it: ThaumCraft's
     * generator. The guest runs its action again as single player does, unless its client opened the screen itself.
     */
    static void tellAlone(GuestPlayer p, Screen screen) {
        if (ofMod(screen) && p.guest.lastUse[0] != Use.NONE_KIND) {
            p.guest.send(SyncPacket.menu(NO_MENU, screen.getClass().getName(), p.guest.lastUse, null));
        }
    }

    /** Host: the guest's screen is gone: its closing code runs, once. */
    public static void closed(Guest g) {
        Screen screen = g.screen;
        g.screen = null;
        g.screenBlock = null;
        if (screen != null && g.player != null) {
            g.player.droppedOnce.closing(g.host.ticks); // a bench's screen closes its menu too
        }
        if (screen != null && g.player != null && drawnThen(g, screen, NOWHERE, NOWHERE, screen::removed)) {
            g.screenActs.closed(screen.getClass().getName());
        }
    }

    /** Host: whether a message of the guest's is the second copy of an act the host's screen did. */
    public static boolean drops(Guest g) {
        return g.screenActs.drops();
    }

    /** Host: what the guest did in its screen, done in the host's. */
    public static void received(Guest g, DataInputStream in) throws IOException {
        HostWire.ScreenInput input = new HostWire.ScreenInput(in);
        if (input.kind == MARK) {
            g.screenActs.mark(input.number);
            return;
        }
        if (input.kind == HELD) {
            g.heldKeys = input.a;
            return;
        }
        Screen screen = g.screen;
        boolean open = screen != null && g.player != null && screen.getClass().getName().equals(input.screenClass);
        if (input.kind == CLOSED) {
            if (open) {
                closed(g);
            }
            g.screenActs.closing(input.number, input.screenClass);
        } else if (open && !MenuBlock.screenGone(g.player)) {
            boolean mouse = input.kind == PRESSED || input.kind == RELEASED;
            boolean drawn = g.inputs.one(g.host.ticks);
            boolean sized = !drawn || !UseRange.screen(input.width, input.height) || screen.width == input.width && screen.height == input.height
                    || run(g, screen, () -> screen.init(g.host.mc, input.width, input.height));
            Runnable act = () -> give(screen, input.kind, input.a, input.b, input.c);
            if (sized && (drawn ? drawnThen(g, screen, mouse ? input.a : NOWHERE, mouse ? input.b : NOWHERE, act)
                    : run(g, screen, act))) {
                g.screenActs.replayed(input.number);
            }
        }
    }

    /** A mouse place no button or slot is under. */
    private static final int NOWHERE = -1;

    /**
     * The act, after the frame the guest saw before it (rule {@code menus.host-screen-drawn}). A screen may choose as
     * it draws what its next click works on: Logistics Pipes' order screen takes the item under the last click,
     * BuildCraft's assembly table what each place can make. The host shows none of it and drew none: a guest ordered
     * nothing. On a host with a window the frame leaves no mark; a frame's own error is logged and the act still runs.
     */
    private static boolean drawnThen(Guest g, Screen screen, int x, int y, Runnable act) {
        boolean window = !g.host.settings.dedicated();
        ReplayMask.mask(window, false);
        try {
            run(g, screen, () -> screen.render(x, y, 1.0F));
        } finally {
            ReplayMask.mask(window, true);
        }
        return run(g, screen, act);
    }

    private static void give(Screen screen, int kind, int a, int b, int c) {
        if (kind == PRESSED) {
            screen.mouseClicked(a, b, c);
        } else if (kind == RELEASED) {
            screen.mouseReleased(a, b, c);
        } else if (kind == KEY) {
            screen.keyPressed((char) a, b);
        } else if (kind == WHEEL) {
            wheel = a;
            wheeling = true;
            try {
                screen.handleMouse(); // the screen asks for the wheel there; a button of the host's own mouse is no guest's
            } finally {
                wheeling = false;
                wheel = 0;
            }
        }
    }

    /** Host: the turn of the acting guest's wheel, once. */
    public static int takeWheel() {
        int turned = wheel;
        wheel = 0;
        return turned;
    }

    /** Guest: its open screen, a mod's, read that turn of the wheel: the host's copy is given the same. */
    public static void wheeled(int turned) {
        Minecraft mc = GuestSync.minecraft;
        if (GuestSync.joined() && mc != null && mc.getNetworkHandler() != null && mc.screen != null && told(mc.screen)) {
            tellHeldKeys(mc);
            send(mc, mc.screen.getClass().getName(), WHEEL, ++inputs, turned, 0, 0, mc.screen.width, mc.screen.height);
        }
    }

    /**
     * Guest: tells the host of the shift, control and alt keys it holds, when they changed (rule {@code guest.held-keys}):
     * each tick, and before a screen's input.
     */
    public static void tellHeldKeys(Minecraft mc) {
        int held = HeldKeys.of(GuestInput::pressed);
        if (held != told || toldOn != mc.getNetworkHandler()) {
            told = held;
            toldOn = mc.getNetworkHandler();
            send(mc, "", HELD, 0, held, 0, 0, 0, 0);
        }
    }

    /** The screens' errors named in the log, once each. */
    private static final java.util.Set<String> FAILED = new java.util.HashSet<>();

    /**
     * As the guest's action, with its screen open and no click of a slot. A screen's own error fails that input alone:
     * the next one, another guest's too, is given as if it had not been. False when it failed.
     */
    private static boolean run(Guest g, Screen screen, Runnable act) {
        Minecraft mc = g.host.mc;
        ClientPlayerInteractionManager manager = mc.interactionManager;
        mc.interactionManager = new NoClicks(mc);
        try {
            g.host.as(g.player, () -> GuestMenus.message(g.player, screen, act));
            return true;
        } catch (RuntimeException | LinkageError error) {
            StackTraceElement[] at = error.getStackTrace();
            if (FAILED.add(screen.getClass().getName() + error.getClass() + (at.length == 0 ? "" : at[0]))) {
                g.host.log("the screen " + screen.getClass().getName() + " failed on the host for " + g.name + ": " + error
                        + (at.length == 0 ? "" : " at " + at[0]));
            }
            return false;
        } finally {
            mc.interactionManager = manager;
        }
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

    /**
     * Guest: a click, a key or the closing its mod's screen takes. The host hears of it first, before what it leads to;
     * then {@code own}, the client's own handling, runs, and what it sends is marked with it. False, and nothing run,
     * for another screen.
     */
    public static boolean input(Screen screen, int kind, int a, int b, int c, Runnable own) {
        if (wheeling) {
            return true; // the host's own mouse, as a guest's wheel is given to its screen
        }
        Minecraft mc = GuestSync.minecraft;
        if (!GuestSync.joined() || mc == null || mc.getNetworkHandler() == null || !told(screen)) {
            return false;
        }
        int before = running;
        if (kind != KEY || b != ESCAPE) { // escape only closes, which is told of as the screen goes
            tellHeldKeys(mc);
            running = ++inputs;
            send(mc, screen.getClass().getName(), kind, running, a, b, c, screen.width, screen.height);
        }
        try {
            own.run();
        } finally {
            running = before;
        }
        return true;
    }

    /** Guest: a click or a key from the game's own mouse and keyboard. */
    public static boolean input(Screen screen, int kind, int a, int b, int c) {
        return input(screen, kind, a, b, c, () -> give(screen, kind, a, b, c));
    }

    /**
     * Guest: its open screen goes. When the connection ends (the host stops, a kick) the client's player is gone before
     * its screen, and closing code that asks for the player stopped the guest's game with a NullPointerException: a
     * mod's (BuildCraft's crafting table hands it to its menu), and Beta's own workbench, where Beta's other screens
     * look first. The host closed its menu already, so such an error ends there.
     */
    public static boolean closing(Screen screen) {
        Minecraft mc = GuestSync.minecraft;
        if (mc == null || mc.player != null) {
            return input(screen, CLOSED, 0, 0, 0, () -> removed(screen, mc.player));
        }
        try {
            screen.removed();
        } catch (RuntimeException error) {
            System.out.println("[guest] the closing code of " + screen.getClass().getName() + " failed with no player: "
                    + error);
        }
        return true;
    }

    /** The guest's half of {@code menus.close-isolated}: its game goes on with its own inventory's menu. */
    private static void removed(Screen screen, PlayerEntity player) {
        try {
            screen.removed();
        } catch (RuntimeException | LinkageError error) {
            player.menu = player.playerMenu;
            System.out.println("[guest] the closing code of " + screen.getClass().getName() + " failed: " + error);
        }
    }

    /** Guest: whether its open screen, a mod's, is taking an input the host is told of. */
    public static boolean taking() {
        return running != 0;
    }

    /** Guest: a mod's message is about to go to the host. */
    public static void mark() {
        if (running != 0) {
            send(GuestSync.minecraft, "", MARK, running, 0, 0, 0, 0, 0);
        }
    }

    private static void send(Minecraft mc, String screenClass, int kind, int... numbers) {
        mc.getNetworkHandler().sendPacket(SyncPacket.of(SyncPacket.SCREEN, out -> HostWire.writeScreenInput(out,
                screenClass, kind, numbers)));
    }
}
