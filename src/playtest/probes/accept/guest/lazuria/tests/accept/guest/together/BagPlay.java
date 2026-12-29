package lazuria.tests.accept.guest.together;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import lazuria.multiplayer.game.server.Host;
import lazuria.tests.accept.guest.PackPlay;
import net.minecraft.entity.ItemEntity;
import net.minecraft.inventory.slot.InventorySlot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;

/**
 * What lies in an open Forestry letter or backpack as its owner closes it, dies, throws it away, takes it up itself, loses
 * its line or leaves. Such a bag writes what it holds into its item before each click and as it closes, and only while the
 * item is in its owner's inventory. So a stack is put in, taken out or held on the cursor by the very last click, and all
 * is counted before and after: with the guest, on the ground, and in the bags. Then every other thing of the pack that opens
 * a window in the hand and takes a stack: its owner dies, a stack just put in or taken out.
 */
final class BagPlay extends MailScript {
    private static final int BACKPACK = 13305;
    private static final int COAL = 263;
    private static final int DIAMOND = 264;
    private static final String[] ENDS = {"it closes the bag", "it dies", "it throws the bag", "it takes the bag up", "its line is cut",
        "it leaves"};
    private static final String[] LAST = {"put in", "taken out", "on the cursor"};
    private static final int[] TRIED = {COAL, DIAMOND, 4, 331, 280, 295};
    private final Mate a;
    private final List<String> opened = new java.util.ArrayList<>();
    private final List<String> none = new java.util.ArrayList<>();
    /** What there was as it died. */
    private Map<Integer, Long> left;
    /** The stack the thing at hand took. */
    private static int taken;
    private Map<Integer, Long> before;

    BagPlay(Host host, List<Mate> mates) {
        super(host, mates, "bags");
        a = mates.get(0);
        then(this::floor);
        join(mates.get(1), 40.5, 40.5);
        join(a, 0.5, -1.5);
        then(this::floor);
        rest(70);
        for (int bag : new int[] {LETTER, BACKPACK}) {
            for (int last = 0; last < LAST.length; last++) {
                for (int end = 0; end < ENDS.length; end++) {
                    trial(bag, last, end);
                }
            }
        }
        for (int id = 256; id < Item.BY_ID.length; id++) {
            int each = id;
            if (Item.BY_ID[id] != null && !lazuria.core.KeptOut.contains(id)) {
                then(() -> other(each));
            }
        }
        then(() -> System.out.println("PLAY note bags: " + opened.size() + " things open a window with room: " + opened));
        then(() -> System.out.println("PLAY note bags: " + none.size() + " open one that takes none of the stacks tried: " + none));
    }

    /** Whatever opens in the hand, but the two above. */
    private void other(int id) {
        if (id == PackPlay.now(LETTER) || id == PackPlay.now(BACKPACK)) {
            return;
        }
        clean();
        give(a, 0, id, 0, 1);
        for (int i = 0; i < TRIED.length; i++) {
            give(a, i + 1, TRIED[i], 0, 1);
        }
        a.act("select 0");
        a.act("useitem");
        String name = id + " " + Item.BY_ID[id].getClass().getName();
        if (a.player().menu == a.player().playerMenu) {
            a.act("close");
            return;
        }
        rest(3);
        then(() -> {
            int room = a.player().menu == a.player().playerMenu ? -1 : room();
            a.act("close");
            if (room < 0) {
                none.add(name);
                return;
            }
            opened.add(name);
            rest(3);
            for (boolean out : new boolean[] {false, true}) {
                then(() -> dies(id, name, room, out));
            }
        });
    }

    /** The first slot that is not the player's own and takes one of the stacks, laid there; -1 for none. */
    private int room() {
        List<?> slots = a.player().menu.slots;
        for (int each : TRIED) {
            int from = slot(a, each);
            if (from < 0) {
                continue;
            }
            a.act("click " + from + " 0 false");
            for (int i = 0; i < slots.size(); i++) {
                if (own((InventorySlot) slots.get(i)) || ((InventorySlot) slots.get(i)).getItem() != null) {
                    continue;
                }
                a.act("click " + i + " 0 false");
                ItemStack lies = ((InventorySlot) slots.get(i)).getItem();
                if (lies != null && lies.id == each && a.player().inventory.getCursorItem() == null) {
                    taken = each;
                    return i;
                }
            }
            a.act("click " + from + " 0 false");
        }
        return -1;
    }

    private boolean own(InventorySlot slot) {
        for (java.lang.reflect.Field field : InventorySlot.class.getDeclaredFields()) {
            if (field.getType() == net.minecraft.inventory.Inventory.class) {
                try {
                    field.setAccessible(true);
                    return field.get(slot) == a.player().inventory;
                } catch (IllegalAccessException error) {
                    throw new IllegalStateException(error);
                }
            }
        }
        return true;
    }

    /**
     * What it holds may lie in its item, with its owner or with the world (EE2's alchemy bag, an ender pouch), so it is counted
     * in its window: opened before, emptied, and opened again at the end.
     */
    private void dies(int id, String name, int room, boolean out) {
        int stack = taken;
        String what = name + ", a stack " + LAST[out ? 1 : 0] + " last, then it dies";
        rest(70); // a guest that came back to life takes no damage for its first 60 ticks
        then(this::clean);
        rest(3);
        then(() -> {
            give(a, 0, id, 0, 1);
            a.act("useitem");
        });
        rest(4);
        then(() -> {
            for (Object each : a.player().menu.slots) {
                if (!own((InventorySlot) each) && ((InventorySlot) each).getItem() != null && ((InventorySlot) each).getItem().id == stack) {
                    ((InventorySlot) each).setItem(null); // of a trial before
                }
            }
            a.act("close");
            for (Object each : host.world.entities.toArray()) {
                if (each instanceof ItemEntity) {
                    ((ItemEntity) each).remove(); // a bench's thing drops what it held as it closes
                }
            }
            give(a, 1, stack, 0, 1);
            a.act("select 0");
        });
        rest(4);
        then(() -> a.act("useitem"));
        rest(4);
        then(() -> {
            a.act("click " + slot(a, stack) + " 0 false");
            a.act("click " + room + " 0 false");
            if (out) {
                a.act("close");
            }
        });
        if (out) {
            rest(4);
            then(() -> a.act("useitem"));
            rest(4);
            then(() -> a.act("click " + room + " 0 true"));
        }
        rest(2);
        then(() -> end(what, 0, 1));
        rest(20);
        then(() -> {
            long[] n = {left.getOrDefault(stack, 0L), 0};
            if (n[0] != 0) {
                check(what + ": of one stack there are " + n[0], n[0] == 1);
                return;
            }
            clean(); // it lies with the world, or is lost: any thing of the kind shows it
            rest(4);
            then(() -> {
                give(a, 0, id, 0, 1);
                a.act("useitem");
            });
            rest(4);
            then(() -> {
                check(what + ": its window opens again", a.player().menu != a.player().playerMenu);
                for (Object each : a.player().menu.slots) {
                    ItemStack lies = own((InventorySlot) each) ? null : ((InventorySlot) each).getItem();
                    n[1] += lies != null && lies.id == stack ? lies.size : 0;
                }
                check(what + ": of one stack " + n[1] + " lie with the world" + (n[1] == 1 ? "" : ", as it died there were " + left), n[1] == 1);
                a.act("close");
            });
        });
    }

    private void clean() {
        for (Object each : host.world.entities.toArray()) {
            if (each instanceof ItemEntity) {
                ((ItemEntity) each).remove();
            }
        }
        java.util.Arrays.fill(a.player().inventory.items, null);
        a.player().inventory.setCursorItem(null);
        stand(a, 0.5, -1.5);
    }

    private void compare(String what, Map<Integer, Long> now) {
        Map<Integer, Long> other = new TreeMap<>(now);
        before.forEach((item, n) -> other.merge(item, -n, Long::sum));
        other.values().removeIf(n -> n == 0);
        check(what + ": " + (other.isEmpty() ? "all is there" : "changed by " + other + ", " + before + " before"), other.isEmpty());
    }

    private void trial(int bag, int last, int end) {
        String what = (bag == LETTER ? "a letter" : "a backpack") + ", a stack " + LAST[last] + " last, then " + ENDS[end];
        int first = bag == LETTER ? STAMPS_END : 0;
        then(() -> {
            clean();
            give(a, 2, COAL, 0, 5);
            give(a, 1, DIAMOND, 0, 7);
            give(a, 0, PackPlay.now(bag), 0, 1);
        });
        rest(12);
        then(() -> {
            before = everywhere();
            a.act("useitem");
        });
        rest(4);
        then(() -> {
            check(what + ": it opens, and the guest sees its window", a.player().menu != a.player().playerMenu
                    && !a.act("screen").isEmpty());
            a.act("click " + slot(a, DIAMOND) + " 0 false");
            a.act("click " + first + " 0 false");
            a.act("click " + slot(a, COAL) + " 0 false");
            a.act("click " + (first + 1) + " 0 false");
            check(what + ": both stacks lie in it", slot(a, DIAMOND) == first && slot(a, COAL) == first + 1);
            if (last > 0) {
                a.act("close");
            }
        });
        if (last > 0) {
            rest(4);
            then(() -> a.act("useitem"));
            rest(4);
            then(() -> a.act("click " + first + " 0 " + (last == 1)));
        }
        rest(2);
        then(() -> end(what, bag, end));
        rest(20);
        then(() -> compare(what, end == 1 ? left : everywhere()));
    }

    private void end(String what, int bag, int end) {
        if (end == 0) {
            a.act("close");
        } else if (end == 1) {
            a.player().takeDamage(null, 1000);
            check(what + ": it is dead", a.player().health <= 0);
            left = everywhere(); // before anything rolls off the floor
            rest(10);
            then(() -> a.act("respawn"));
            until(200, () -> a.player().health > 0, () -> fail(what + ": it does not come back to life"));
        } else if (end == 2) {
            a.act("drop");
            rest(3);
            then(() -> a.act("close"));
        } else if (end == 3) {
            a.act("click " + slot(a, PackPlay.now(bag)) + " 0 false");
            rest(3);
            then(() -> a.act("close"));
        } else {
            if (end == 4) {
                a.cut();
            } else {
                a.leave();
            }
            until(200, a::gone, () -> fail(what + ": the host never let it go"));
            rest(3);
            then(() -> a.ask("join"));
            until(2400, a::arrived, () -> fail(what + ": it did not come back"));
        }
    }

    /** By number: each stack with the guest and on the ground, and what those hold. */
    private Map<Integer, Long> everywhere() {
        Map<Integer, Long> out = new TreeMap<>();
        for (Object each : host.world.entities) {
            if (each instanceof ItemEntity && !((ItemEntity) each).removed) {
                add(out, ((ItemEntity) each).item);
            }
        }
        for (ItemStack stack : a.player().inventory.items) {
            add(out, stack);
        }
        add(out, a.player().inventory.getCursorItem());
        for (int i = 1; i < 5; i++) {
            add(out, ((InventorySlot) a.player().playerMenu.slots.get(i)).getItem());
        }
        return out;
    }

    private static void add(Map<Integer, Long> out, ItemStack stack) {
        if (stack != null) {
            NbtCompound data = new NbtCompound();
            stack.writeNbt(data);
            held(out, data);
        }
    }

    private static void held(Map<Integer, Long> out, NbtElement data) {
        if (data instanceof NbtList) {
            for (int i = 0; i < ((NbtList) data).size(); i++) {
                held(out, ((NbtList) data).get(i));
            }
        } else if (data instanceof NbtCompound) {
            NbtCompound compound = (NbtCompound) data;
            int id = compound.contains("id") && compound.contains("Count") ? compound.getShort("id") : 0;
            if (id == COAL || id == DIAMOND || id == taken || id == PackPlay.now(LETTER) || id == PackPlay.now(BACKPACK)) {
                // other things fall about the world meanwhile
                out.merge(id, (long) compound.getByte("Count"), Long::sum);
            }
            for (Object each : compound.getValues()) {
                held(out, (NbtElement) each);
            }
        }
    }
}
