package lazuria.tests.accept.guest.together;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.List;
import lazuria.multiplayer.game.server.Host;
import net.minecraft.block.Block;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.client.gui.screen.Screen;

/**
 * Beta's RedPower timer and counter with two guests ({@code guests125 --play=timers}, in a pack that has it). Their screens
 * set the numbers as they close, and tell a server so in a packet of the mod's own, which a host leaves (rule
 * {@code packets.guest-asks}): what counts is what the host's copy of the screen was given (rule {@code menus.host-screen}).
 * After each button the host's copy must say what the guest's screen says, so one that is lost fails at once; then the
 * machine, the other guest's screen and both after the host's restart must hold the numbers worked out here.
 */
final class TimersPlay extends Script {
    private static final int DAMAGES = 16;
    /** +10 s, +1 s twice, +50 ms, -1 s, -50 ms twice, +10 s, -10 s: each button, and no two that hide each other. */
    private static final int[] TIMER = {6, 5, 5, 4, 2, 3, 3, 6, 1};
    private static final int[] TIMER_STEPS = {-200, -20, -1, 1, 20, 200};
    private static final int[] COUNTER_STEPS = {-25, -5, -1, 1, 5, 25};
    /** The buttons of the counter's first row; the second and third are the same six further. */
    private static final int[] ROW = {6, 6, 1, 5, 5, 2, 4, 4, 3};
    private static final int FIRST_INTERVAL = 40;
    private static final int[] CHEST = {-1, -5};
    private final Mate a;
    private final Mate b;
    private int interval = FIRST_INTERVAL;
    private final int[] count = {10, 1, 1};

    TimersPlay(Host host, List<Mate> mates) {
        super(host, mates);
        a = mates.get(0);
        b = mates.get(1);
        boolean again = Boolean.getBoolean("accept.again");
        if (!again) {
            then(this::floor);
        }
        join(a, 0.5, -1.5);
        join(b, 2.5, -1.5);
        rest(70);
        if (!again) {
            for (int i = 0; i < DAMAGES; i++) {
                place(i);
            }
        }
        chest("before the gates");
        for (int button : TIMER) {
            press("timer", button, !again);
        }
        for (int row = 0; row < 3; row++) {
            for (int button : ROW) {
                press("counter", button + 6 * row, !again);
            }
        }
        press("counter", 16, !again); // so that no two rows end alike
        if (!again) {
            closed("timer", a);
            closed("counter", a);
        }
        chest("after them");
        for (Mate mate : new Mate[] {b, a}) {
            shown("timer", mate, again);
            shown("counter", mate, again);
        }
    }

    /** A chest, whose menu asks for no look: when it does not open either, the gates are not what is wrong. */
    private void chest(String when) {
        then(() -> {
            if (host.world.getBlock(CHEST[0], Y, CHEST[1]) != Block.CHEST.id) {
                world.setBlock(CHEST[0], Y, CHEST[1], Block.CHEST.id, 0);
            }
        });
        rest(4);
        then(() -> {
            stand(a, CHEST[0] + 0.5, CHEST[1] - 1.5);
            a.act("select 8");
            a.act("hold -");
            a.act("use " + CHEST[0] + " " + Y + " " + CHEST[1] + " 1");
            a.act("declare");
        });
        rest(4);
        then(() -> {
            check("a chest opens " + when + ": " + state(a), a.player().menu != a.player().playerMenu && !a.act("menu").equals("none"));
            a.act("close");
        });
        rest(4);
    }

    private static String state(Mate mate) {
        lazuria.multiplayer.game.guest.GuestPlayer p = mate.player();
        return "on the host " + p.x + "," + p.y + "," + p.z + " looks " + p.yaw + "," + p.pitch + " health " + p.health + " menu "
                + p.menu.getClass().getSimpleName() + ", on its client " + mate.act("where") + " menu " + mate.act("menu");
    }

    private static int x(int i) {
        return -7 + i % 8 * 2;
    }

    private static int z(int i) {
        return 1 + i / 8 * 3;
    }

    /** Each kind of the mod's gates by hand: which damage is which is the mod's to know. */
    private void place(int damage) {
        then(() -> {
            int[] stack = {logic(), damage, 1};
            stand(a, x(damage) + 0.5, z(damage) - 1.5);
            a.act("select 0");
            a.act("hold " + HostedGame.text(stack));
            a.player().inventory.items[0] = HostedGame.stack(stack);
            a.act("use " + x(damage) + " " + (Y - 1) + " " + z(damage) + " 1");
        });
        rest(4);
    }

    private String opened = "";

    private void press(String machine, int button, boolean now) {
        int step = machine.equals("timer") ? TIMER_STEPS[button - 1] : COUNTER_STEPS[(button - 1) % 6];
        then(() -> {
            if (machine.equals("timer")) {
                interval += step;
            } else {
                count[(button - 1) / 6] += step;
            }
        });
        if (!now) {
            return;
        }
        then(() -> {
            if (!opened.equals(machine)) {
                if (!opened.isEmpty()) {
                    a.act("close");
                }
                open(a, machine);
                opened = machine;
                check("the host keeps " + a.name + "'s screen of the " + machine + (a.hostScreen() == null ? ": " + state(a) : ""),
                        a.hostScreen() != null);
            }
            String said = a.act("button " + button);
            String mine = a.act("numbers");
            String hosts = numbers(a.hostScreen());
            check("button " + button + " of the " + machine + ": " + wanted(machine) + " on the screen, " + mine + ", and on the host's, "
                    + hosts, said.equals("true") && mine.equals(wanted(machine)) && hosts.equals(mine));
        });
        rest(2);
    }

    private void closed(String machine, Mate mate) {
        then(() -> {
            if (opened.equals(machine)) {
                mate.act("close");
                opened = "";
            }
        });
        rest(12); // the machine's fields are told within ten ticks
        then(() -> {
            String held = kept(tile(machine));
            check("the " + machine + " holds what " + mate.name + " set: " + held, held.equals(wanted(machine)));
        });
    }

    private void shown(String machine, Mate mate, boolean again) {
        then(() -> open(mate, machine));
        rest(4);
        then(() -> {
            String mine = mate.act("numbers");
            check(mate.name + " opens the " + machine + (again ? " after the host's restart" : "") + " and sees " + mine
                    + ", the host's copy " + numbers(mate.hostScreen()) + ", the machine " + kept(tile(machine)),
                    mine.equals(wanted(machine)) && numbers(mate.hostScreen()).equals(mine) && kept(tile(machine)).equals(mine));
            mate.act("close");
        });
        rest(4);
        then(() -> check("closed with nothing pressed, the " + machine + " keeps them: " + kept(tile(machine)),
                kept(tile(machine)).equals(wanted(machine))));
    }

    private String wanted(String machine) {
        return machine.equals("timer") ? "interval=" + interval : "countmax=" + count[0] + " inc=" + count[1] + " dec=" + count[2];
    }

    private void open(Mate mate, String machine) {
        BlockEntity at = tile(machine);
        stand(mate, at.x + 0.5, at.z - 1.5);
        mate.act("select 8");
        mate.act("hold -");
        // the mod asks which part the player looks at; the host is given the look too, as a client that turns back to the
        // look it told of last, after the host placed it, tells of none
        new HostedGame(host, mate).aim(at.x + 0.5, at.y + 0.06, at.z + 0.5);
        mate.act("use " + at.x + " " + at.y + " " + at.z + " 1");
    }

    private BlockEntity tile(String machine) {
        for (int i = 0; i < DAMAGES; i++) {
            BlockEntity entity = host.world.getBlockEntity(x(i), Y, z(i));
            if (entity != null && entity.getClass().getSimpleName().equalsIgnoreCase("Tile" + machine)) {
                return entity;
            }
        }
        throw new IllegalStateException("no " + machine + " stands there");
    }

    /** What the machine holds, as its screen writes it. */
    private static String kept(BlockEntity tile) {
        return tile.getClass().getSimpleName().equals("TileTimer") ? "interval=" + (value(tile, "interval") + 2)
                : "countmax=" + value(tile, "CountMax") + " inc=" + value(tile, "Inc") + " dec=" + value(tile, "Dec");
    }

    /** The numbers an open timer's or counter's screen shows. */
    static String numbers(Screen screen) {
        String type = screen == null ? "none" : screen.getClass().getSimpleName();
        return type.equals("GuiTimer") ? "interval=" + value(screen, "interval") : type.equals("GuiCounter")
                ? "countmax=" + value(screen, "countmax") + " inc=" + value(screen, "inc") + " dec=" + value(screen, "dec") : type;
    }

    private static long value(Object of, String name) {
        try {
            Field field = of.getClass().getDeclaredField(name);
            field.setAccessible(true);
            return Modifier.isStatic(field.getModifiers()) ? -1 : ((Number) field.get(of)).longValue();
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException(error);
        }
    }

    private static int logic() {
        for (Block block : Block.BY_ID) {
            if (block != null && block.getClass().getName().equals("eloraam.intred.BlockLogic")) {
                return block.id;
            }
        }
        throw new IllegalStateException("this pack has no RedPower of Beta's");
    }

    private static void check(String what, boolean holds) {
        if (holds) {
            ok("timers: " + what);
        } else {
            fail("timers: " + what);
        }
    }
}
