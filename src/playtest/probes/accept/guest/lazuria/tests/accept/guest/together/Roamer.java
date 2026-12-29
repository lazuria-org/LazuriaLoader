package lazuria.tests.accept.guest.together;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.Random;
import net.minecraft.entity.Entity;
import net.minecraft.inventory.menu.InventoryMenu;

/** One guest of a {@link FreePlay}: what it does next is drawn from the play's chance, and is its own client's act. */
final class Roamer {
    /** What the guest sees at one time. */
    interface Act {
        void run();
    }

    /** The ticks a guest falls after a teleport, at most. */
    private static final int LANDS = 14;
    final Mate mate;
    /** The client's process is gone: the others play on. */
    boolean lost;
    private final FreePlay play;
    private final HostedGame game;
    private final Random random;
    private final Deque<String> lately = new ArrayDeque<>();
    private int[] digging;
    private int dug;
    private int idle;
    private int outside = 1;
    private boolean asked;
    private int waited;
    private String visited;
    private int settles;
    private String differed;

    Roamer(FreePlay play, Mate mate) {
        this.play = play;
        this.mate = mate;
        random = play.random;
        game = new HostedGame(play.host, mate);
    }

    String name() {
        return mate.name;
    }

    String lately() {
        return String.join("; ", lately);
    }

    private void did(String what) {
        lately.add(what);
        if (lately.size() > 12) {
            lately.remove();
        }
    }

    /** Whether it is not in the world, or just came. */
    boolean away() {
        return lost || outside > 0 || idle > 0;
    }

    /** Runs what the guest does: what either side throws is a finding, and the guest plays on. */
    void guarded(String what, Act act) {
        try {
            act.run();
        } catch (Mate.Lost error) {
            play.found("a guest is out of the world", error.getMessage() + " (" + what + ")", this);
            outside = 1;
            lost = String.valueOf(error.getMessage()).contains("'s client is gone");
        } catch (RuntimeException | LinkageError error) {
            StackTraceElement[] at = error.getStackTrace();
            play.found("thrown: " + String.valueOf(error.getMessage()).replaceAll("[0-9]+", "#"), error + " at "
                    + (at.length == 0 ? "?" : at[0]) + " (" + what + ")", this);
            error.printStackTrace(System.out);
        }
    }

    /** One tick of its client; outside the world it comes in. */
    void tick() {
        if (lost) {
            return;
        }
        guarded("tick", mate::tick);
        if (outside > 0) {
            if (mate.gone() && !asked && outside++ > 60) {
                asked = true;
                guarded("join", () -> mate.ask("join"));
            } else if (asked && ++waited % 600 == 0) { // it was turned away, or never came
                guarded("why", () -> play.found("a guest does not come in", mate.ask("why"), this));
                guarded("join", () -> mate.ask("join"));
            } else if (asked && mate.arrived()) {
                asked = false;
                waited = 0;
                outside = 0;
                idle = 40;
                guarded("listed", () -> play.listed(this, mate.act("listed")));
                play.back(this);
                stand();
            }
        } else if (idle > 0 && mate.player().health <= 0) { // it died on its way: the ground comes to the living alone
            guarded("respawn", () -> mate.act("respawn"));
            stand();
            idle = 20;
        } else if (idle > 0 && --idle == 0) {
            guarded("close", () -> {
                mate.act("close");
                idle = there() ? 0 : 10;
                if (idle > 0 && (waited += 10) == 400) { // the official server sends a chunk a tick: 121 of them
                    play.found("a guest's client is long without the floor", "400 ticks", this);
                }
            });
            waited = idle > 0 ? waited : 0;
        }
    }

    void rest() {
        digging = null;
        if (!away()) {
            guarded("close", () -> mate.act("close"));
        }
    }

    /**
     * What its client shows otherwise than the host holds, or null. A crafting grid's result alone is left out: the host
     * never tells of that slot, as Beta's own server, and a client may keep the last one until it is clicked. So is a lit
     * nano saber of Beta's IC2: a client drains it each tick, as single player does, and the host once a frame, which in a
     * play at full speed is every tenth tick. Both come to the same.
     */
    String sees() {
        String other = Script.seesOther(mate);
        return other != null && other.matches("menu  0: \\S+ shown as \\S+") && mate.player().menu.slots.get(0)
                instanceof net.minecraft.inventory.slot.CraftingResultSlot || other != null && saber(other) ? null : other;
    }

    private boolean saber(String other) {
        java.util.regex.Matcher one = java.util.regex.Pattern.compile("menu  (\\d+): \\S+ shown as \\S+").matcher(other);
        net.minecraft.item.ItemStack stack = one.matches() ? ((net.minecraft.inventory.slot.InventorySlot) mate.player().menu
                .slots.get(Integer.parseInt(one.group(1)))).getItem() : null;
        return stack != null && stack.getItem().getClass().getName().equals("ic2.ItemNanoSaber");
    }

    /** Whether its client has the chunks the floor lies in. */
    private boolean there() {
        boolean all = true;
        for (int x = -1; x <= 1; x += 2) {
            for (int z = -1; z <= 1; z += 2) {
                all &= mate.act("loaded " + x * FreePlay.REACH + " 0 " + z * FreePlay.REACH).equals("true");
            }
        }
        return all;
    }

    private void stand() {
        guarded("stand", () -> game.teleport(near(0) + 0.5, FreePlay.Y + 1, near(0) + 0.5, random.nextInt(360),
                random.nextInt(120) - 60));
    }

    /** A number within the floor, within 4 of the middle one when that is not 0. */
    private int near(int middle) {
        int n = middle == 0 ? random.nextInt(2 * FreePlay.REACH + 1) - FreePlay.REACH : middle + random.nextInt(9) - 4;
        return Math.max(-FreePlay.REACH, Math.min(FreePlay.REACH, n));
    }

    /** One thing, or a tick more of the last one; put out of the world amid it, the guest comes back. */
    void act() {
        guarded("acts", this::acts);
    }

    /** A menu it closed a few ticks ago: what its client shows since is what the menu's clicks left. */
    private void after() {
        if (visited != null && --settles == 0) {
            String menu = visited;
            String before = differed;
            visited = null;
            differed = null;
            guarded("after", () -> {
                String other = sees();
                if (other != null && other.equals(before)) {
                    play.found("after " + menu + " a guest sees another " + other.split(" ")[0], other, this);
                } else if (other != null) { // it may have picked something up this very tick: looked at once more
                    left(menu);
                    differed = other;
                }
            });
        }
    }

    private void acts() {
        if (visited != null) {
            after();
            return;
        }
        if (away() || random.nextInt(3) > 0 && digging == null) {
            return;
        } else if (mate.player().health <= 0) {
            guarded("respawn", () -> mate.act("respawn"));
            stand(); // it comes back at the world's spawn, which may be out of sight of the floor
            idle = 20;
            return;
        } else if (digging != null) {
            dig();
            return;
        }
        int draw = random.nextInt(100);
        if (draw < 40) {
            place();
        } else if (draw < 72) {
            look();
        } else if (draw < 80) {
            digging = target();
            dug = 0;
        } else if (draw < 84) {
            hold();
            say("uses it in the air", () -> mate.act("useitem"));
        } else if (draw < 87) {
            say("drops one", () -> mate.act("drop"));
        } else if (draw < 91) {
            entity();
        } else if (draw < 97) {
            stand();
            did("walks");
        } else if (draw < 98) {
            say("dies", () -> mate.player().takeDamage(null, 1000));
        } else if (draw < 99) {
            say("leaves", mate::leave);
            outside = 1;
        } else {
            travel();
        }
    }

    private void say(String what, Act act) {
        did(what);
        guarded(what, act);
    }

    private int[] hold() {
        int[] stack = play.stock.get(random.nextInt(play.stock.size()));
        say("holds " + HostedGame.text(stack), () -> game.hold(stack));
        return stack;
    }

    /** The highest block of a column near the guest that is not the bare floor, when one of a few is. */
    private int[] target() {
        int x = 0;
        int y = FreePlay.Y - 1;
        int z = 0;
        for (int tries = 0; tries < 30 && y < FreePlay.Y; tries++) {
            x = near(tries < 15 ? (int) mate.player().x : 0);
            z = near(tries < 15 ? (int) mate.player().z : 0);
            y = FreePlay.Y + 6;
            while (y >= FreePlay.Y && play.world.block(x, y, z) == 0) {
                y--;
            }
        }
        return new int[] {x, y, z};
    }

    private String at(int[] p) {
        return p[0] + " " + p[1] + " " + p[2] + " (" + play.world.block(p[0], p[1], p[2]) + ":"
                + play.world.meta(p[0], p[1], p[2]) + ")";
    }

    private void place() {
        if (random.nextInt(4) > 0) {
            hold();
        }
        int[] to = random.nextInt(3) > 0 ? target() : new int[] {near((int) mate.player().x), FreePlay.Y - 1,
            near((int) mate.player().z)};
        int side = random.nextInt(3) > 0 ? 1 : random.nextInt(6);
        if (play.world.block(to[0], to[1], to[2]) == 0) {
            return; // a hole in the floor: nobody can point at it
        }
        say("uses it on " + at(to) + " side " + side, () -> game.use(to[0], to[1], to[2], side));
        say("closes", () -> mate.act("close"));
    }

    /** Opens a block, or its own inventory, and clicks about in it; each click is counted. */
    private void look() {
        int[] at = target();
        boolean own = at[1] < FreePlay.Y;
        say(own ? "opens its inventory" : "opens " + at(at), () -> {
            game.hold(null);
            if (own) {
                mate.act("close"); // the inventory key does nothing while a screen is open
                mate.act("own");
            } else {
                game.use(at[0], at[1], at[2], 1);
            }
            mate.act("declare");
        });
        if (away() || mate.player().menu.slots.isEmpty() || !own && mate.player().menu == mate.player().playerMenu) {
            return; // no screen, or one without slots
        }
        InventoryMenu menu = mate.player().menu;
        String name = menu.getClass().getName();
        boolean lent = name.contains("ContainerTransmutation"); // what lies in it lies nowhere else until it closes
        boolean apart = apart(menu);
        boolean hidden = name.contains("ContainerEngine"); // a combustion engine holds a bucket and says it holds nothing
        Map<String, Long> opened = lent ? play.host.conservation.totals() : null;
        int[] shown = {menu.slots.size()};
        guarded("slots", () -> shown[0] = mate.act("slots").split(" ").length);
        if (shown[0] != menu.slots.size()) {
            guarded("why", () -> play.found("a guest has another menu open than the host: " + name, menu.slots.size()
                    + " slots, the guest " + shown[0] + " in " + mate.act("why"), this));
            say("closes", () -> mate.act("close"));
            return;
        }
        for (int clicks = 2 + random.nextInt(10); clicks > 0 && !away() && mate.player().menu == menu; clicks--) {
            int held = mate.player().inventory.items.length;
            if (random.nextInt(6) == 0 && !lent) {
                int[] stack = play.stock.get(random.nextInt(play.stock.size()));
                guarded("give", () -> {
                    game.give(9 + random.nextInt(27), stack);
                    // told now: a slot filled under another menu and emptied within the tick is told of never
                    mate.player().playerMenu.updateListeners();
                });
            }
            int slot = random.nextInt(3) == 0 || menu.slots.size() <= held ? random.nextInt(menu.slots.size())
                    : random.nextInt(menu.slots.size() - held);
            int kind = random.nextInt(10);
            String what = kind == 0 ? "button " + random.nextInt(8) : "click " + (kind == 1 ? -999 : slot) + " "
                    + random.nextInt(2) + " " + (kind > 6);
            if (lent || hidden) {
                say(what, () -> mate.act(what));
            } else if (!what.startsWith("click -999") || !apart) { // thrown, it leaves that count
                counted(what, name);
            }
        }
        if (lent) {
            String cursor = HostedGame.text(HostedGame.triple(mate.player().inventory.getCursorItem()));
            say("close", () -> mate.act("close"));
            compared(opened, play.host.conservation.totals(), "visit", name, cursor);
        } else if (hidden || apart) {
            say("close", () -> mate.act("close"));
        } else {
            counted("close", name);
        }
        left(name);
    }

    /**
     * Whether the menu shows a store that lies in no block, cart or player: an Ender Chest's, Equivalent Exchange's bag,
     * a backpack. The world's count misses what lies in it. Crafting Table II's holds nothing: it shows what can be made.
     */
    private boolean apart(InventoryMenu menu) {
        if (menu == mate.player().playerMenu // a pack's accessories lie in a store of their own, and are counted
                || menu.getClass().getName().contains("ContainerCraftingTableII")) {
            return false;
        }
        try {
            java.lang.reflect.Method store = Class.forName("lazuria.hooks.b173.Access", true, Thread.currentThread()
                    .getContextClassLoader()).getMethod("slot_inventory", Object.class);
            for (Object slot : menu.slots) {
                Object of = store.invoke(null, slot);
                if (of instanceof net.minecraft.inventory.Inventory && !(of instanceof net.minecraft.block.entity.BlockEntity
                        || of instanceof Entity || of instanceof net.minecraft.entity.mob.player.PlayerInventory
                        || of instanceof net.minecraft.inventory.CraftingInventory
                        || of instanceof net.minecraft.inventory.ResultInventory
                        || of instanceof net.minecraft.inventory.DoubleInventory)) {
                    return true;
                }
            }
            return false;
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException(error);
        }
    }

    /** Every item of the loaded world, or of the open menu alone when its store is {@link #apart}, which that misses. */
    private Map<String, Long> totals() {
        InventoryMenu menu = mate.player().menu;
        if (!apart(menu)) {
            return play.host.conservation.totals();
        }
        Map<String, Long> out = new java.util.TreeMap<>();
        java.util.List<int[]> stacks = game.menu();
        stacks.add(HostedGame.triple(mate.player().inventory.getCursorItem()));
        for (int[] stack : stacks) {
            if (stack != null) {
                out.merge(stack[0] + ":" + stack[1], (long) stack[2], Long::sum);
            }
        }
        return out;
    }

    /** An act in a menu that must neither make nor lose an item; one thing for another is a craft. */
    private void counted(String what, String menu) {
        Map<String, Long> before = totals();
        String cursor = HostedGame.text(HostedGame.triple(mate.player().inventory.getCursorItem()));
        say(what, () -> mate.act(what));
        compared(before, totals(), what, menu, cursor);
    }

    private void left(String menu) {
        visited = menu;
        settles = 4;
    }

    private void compared(Map<String, Long> before, Map<String, Long> after, String what, String menu, String cursor) {
        Map<String, Long> changed = Script.changed(before, after);
        boolean more = changed.values().stream().anyMatch(n -> n > 0);
        if (!changed.isEmpty() && more != changed.values().stream().anyMatch(n -> n < 0)) {
            play.found("a " + what.split(" ")[0] + " " + (more ? "makes" : "loses") + " items in " + menu, changed + " by " + what
                    + ", the cursor held " + cursor, this);
        }
    }

    private void dig() {
        int[] b = digging;
        if (dug == 0) {
            say("digs " + at(b), () -> { // a client reaches four blocks: the host takes no dig from farther
                game.teleport(b[0] + 0.5, b[1] + 1, b[2] + 0.5, 0.0F, 90.0F);
                game.hold(new int[] {278, 0, 1});
            });
        }
        if (dug < LANDS) { // in the air each side takes a dig to last another time
            dug++;
            return;
        }
        if (dug == LANDS) {
            guarded("starts digging", () -> {
                mate.act("aim " + (b[0] + 0.5) + " " + b[1] + " " + (b[2] + 0.5)); // its next move: on which ground it stands
                mate.act("startmining " + b[0] + " " + b[1] + " " + b[2] + " 1");
            });
        }
        if (dug++ > 80 + LANDS || b[1] < FreePlay.Y || play.world.block(b[0], b[1], b[2]) == 0) {
            digging = null;
            guarded("stops digging", () -> mate.act("stopmining"));
            return;
        }
        guarded("dig", () -> game.mining(b[0], b[1], b[2], 1));
    }

    private void entity() {
        for (Object o : play.host.world.entities.toArray()) {
            Entity e = (Entity) o;
            if (!(e instanceof net.minecraft.entity.mob.player.PlayerEntity) && random.nextInt(4) == 0
                    && Math.abs(e.x - mate.player().x) < 5 && Math.abs(e.z - mate.player().z) < 5) {
                String where = " " + e.x + " " + e.y + " " + e.z;
                say((random.nextBoolean() ? "interact" : "attack") + where, () -> mate.act(lately.peekLast()));
                return;
            }
        }
    }

    /** Out of sight, onto the land the world generated, and back. */
    private void travel() {
        say("travels and returns", () -> {
            game.teleport(400.5 + random.nextInt(400), 120, 400.5 + random.nextInt(400), 0.0F, 30.0F);
            for (int i = 0; i < 30; i++) {
                mate.act("still");
            }
        });
        idle = 60;
        stand();
    }
}
