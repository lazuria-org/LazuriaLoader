package lazuria.tests.accept.guest.together.evening;

import java.util.List;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.inventory.slot.InventorySlot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

/** What the two do with blocks and screens, each by the click a player makes of it. */
class Clicks {
    /** The floor's top. */
    static final int Y = 100;
    private static final int WIDE = 22;
    /** Who builds, and who looks on and uses it. */
    static final int BUILDER = 0;
    static final int OTHER = 1;
    private static final String COAL = "263:0";
    final Hands h;
    final RecipeBook book;
    final HeldItems held;
    final Store store;

    Clicks(Hands h, RecipeBook book) {
        this.h = h;
        held = new HeldItems(h);
        store = new Store(h);
        this.book = book;
    }

    /** Room in the builder's pack for what comes next; what it has and needs comes back out of the store. */
    void room() {
    }

    /** Sets a made block down by hand: on the block under the place, or against {@code side} of the one at {@code on}. */
    void set(String name, int x, int y, int z) {
        set(name, x, y, z, new int[] {x, y - 1, z}, 1);
    }

    void set(String name, int x, int y, int z, int[] on, int side) {
        h.then(() -> {
            if (!hold(thing(name))) {
                return;
            }
            h.use(BUILDER, on[0], on[1], on[2], side);
            if (h.world().getBlock(x, y, z) == 0 && cleared(name, x, y, z)) {
                h.use(BUILDER, on[0], on[1], on[2], side);
            }
            if (h.world().getBlock(x, y, z) == 0) {
                h.fail("set " + name + ": nothing stands at " + x + " " + y + " " + z);
            }
        });
        h.rest(3);
        h.then(() -> seen(x, y, z));
    }

    /** The game sets no block where a creature stands: one that walked there is sent away, and told of. */
    private boolean cleared(String name, int x, int y, int z) {
        boolean any = false;
        for (Object each : h.world().entities.toArray()) {
            if (each instanceof MobEntity && !(each instanceof PlayerEntity) && Math.abs(((MobEntity) each).x - x - 0.5) < 1.5
                    && Math.abs(((MobEntity) each).z - z - 0.5) < 1.5 && Math.abs(((MobEntity) each).y - y) < 2.5) {
                h.note("set " + name + ": " + each.getClass().getSimpleName() + " stood in the way at " + x + " " + y + " " + z);
                ((MobEntity) each).remove();
                any = true;
            }
        }
        return any;
    }

    /** A raw thing in the first free places of the builder's inventory. */
    void have(String thing, int count) {
        int[] of = split(thing);
        ItemStack[] items = h.player(BUILDER).inventory.items;
        int left = count;
        for (int i = items.length - 1; i >= 0 && left > 0; i--) {
            if (items[i] == null) {
                int n = Math.min(left, Item.BY_ID[of[0]].getMaxStackSize());
                h.give(BUILDER, i, new int[] {of[0], of[1], n});
                left -= n;
            }
        }
        if (left > 0) {
            h.fail("no room for " + left + " of " + count + " " + RecipeBook.name(of));
        }
    }

    /** Lays so many of a thing in a slot of the open menu, one by one, out of the inventory from {@code from} on. */
    void put(String thing, int slot, int count, int from) {
        for (int laid = 0; laid < count;) {
            ItemStack cursor = h.player(BUILDER).inventory.getCursorItem();
            if (cursor == null) {
                int at = find(thing, from);
                if (at < 0) {
                    h.fail("none of " + RecipeBook.name(split(thing)) + " to lay in slot " + slot + ", " + laid + " of " + count);
                    return;
                }
                h.act(BUILDER, "click " + at + " 0 false");
                if (h.player(BUILDER).inventory.getCursorItem() == null) {
                    h.fail("slot " + at + " does not give its " + RecipeBook.name(split(thing)));
                    return;
                }
                continue;
            }
            if (count - laid >= cursor.size && slot(slot).getItem() == null) {
                laid += cursor.size;
                h.act(BUILDER, "click " + slot + " 0 false");
                if (h.player(BUILDER).inventory.getCursorItem() != null) {
                    h.fail("slot " + slot + " does not take " + RecipeBook.name(split(thing)));
                    putBack(from);
                    return;
                }
            } else {
                laid++;
                h.act(BUILDER, "click " + slot + " 1 false");
            }
        }
    }

    /** What is left on the cursor goes to a free slot of the inventory. */
    void putBack(int from) {
        putBack(BUILDER, from);
    }

    private void putBack(int guest, int from) {
        ItemStack cursor = h.player(guest).inventory.getCursorItem();
        for (int i = from; cursor != null && i < h.player(guest).menu.slots.size(); i++) {
            if (((InventorySlot) h.player(guest).menu.slots.get(i)).getItem() == null) {
                h.act(guest, "click " + i + " 0 false");
                return;
            }
        }
    }

    int find(String thing, int from) {
        List<?> slots = h.player(BUILDER).menu.slots;
        for (int i = from; i < slots.size(); i++) {
            ItemStack stack = ((InventorySlot) slots.get(i)).getItem();
            if (stack != null && key(stack).equals(thing)) {
                return i;
            }
        }
        return -1;
    }

    InventorySlot slot(int i) {
        return (InventorySlot) h.player(BUILDER).menu.slots.get(i);
    }

    /** Opens the block with an empty hand. */
    void open(int guest, int[] at) {
        h.act(guest, "close");
        emptyHand(guest);
        h.use(guest, at[0], at[1], at[2], 1);
        h.act(guest, "declare");
        if (h.player(guest).menu == h.player(guest).playerMenu) {
            h.fail("nothing opens at " + at[0] + " " + at[1] + " " + at[2] + ": " + h.world().getBlock(at[0], at[1], at[2]));
        }
    }

    /** Opens the guest's own inventory. */
    void inventory(int guest) {
        h.act(guest, "own");
        h.act(guest, "declare");
    }

    void emptyHand(int guest) {
        ItemStack[] items = h.player(guest).inventory.items;
        for (int i = 0; i < 9; i++) {
            if (items[i] == null) {
                h.act(guest, "select " + i);
                return;
            }
        }
        for (int i = 9; i < items.length; i++) {
            if (items[i] == null) {
                inventory(guest);
                h.act(guest, "click 44 0 false");
                h.act(guest, "click " + i + " 0 false");
                h.act(guest, "close");
                h.act(guest, "select 8");
                return;
            }
        }
        h.note("no empty hand");
    }

    /** Takes the thing in the hand, out of the rest of the inventory by clicks. */
    boolean hold(int guest, String thing) {
        ItemStack[] items = h.player(guest).inventory.items;
        h.act(guest, "close");
        if (guest == BUILDER && has(thing) == 0) {
            store.fetch(thing, 1);
        }
        for (int i = 0; i < items.length; i++) {
            if (items[i] == null || !key(items[i]).equals(thing)) {
                continue;
            }
            if (i >= 9) {
                inventory(guest);
                h.act(guest, "click " + i + " 0 false");
                h.act(guest, "click 44 0 false");
                h.act(guest, "click " + i + " 0 false");
                h.act(guest, "close");
            }
            h.act(guest, "select " + Math.min(i, 8));
            return true;
        }
        h.fail("guest " + guest + " has no " + RecipeBook.name(split(thing)) + " to hold");
        return false;
    }

    boolean hold(String thing) {
        return hold(BUILDER, thing);
    }

    /** Both guests see the host's block there, with a block entity of its kind. */
    void seen(int x, int y, int z) {
        net.minecraft.block.entity.BlockEntity entity = h.world().getBlockEntity(x, y, z);
        String hosts = h.world().getBlock(x, y, z) + ":" + h.world().getBlockMetadata(x, y, z) + " " + (entity == null ? "none"
                : entity.getClass().getName());
        for (int guest : new int[] {BUILDER, OTHER}) {
            String shown = h.act(guest, "stands " + x + " " + y + " " + z);
            if (!shown.equals(hosts)) {
                h.fail("guest " + guest + " sees " + shown + " at " + x + " " + y + " " + z + ", the host has " + hosts);
            }
        }
    }

    void same(String when) {
        String other = h.seesOther(BUILDER);
        if (other != null) {
            h.fail("the builder sees otherwise, " + when + ": " + other);
        }
    }

    static String fuel() {
        return COAL;
    }

    /** Whether both clients have the chunks of the ground: a leg may have been far off. */
    boolean groundThere() {
        for (int guest : new int[] {BUILDER, OTHER}) {
            for (int x = -WIDE; x <= WIDE; x += WIDE / 2) {
                for (int z = -WIDE; z <= WIDE; z += WIDE / 2) {
                    if (!h.act(guest, "loaded " + x + " " + (Y - 1) + " " + z).equals("true")) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    /** Whether both see each block of the ground and of what stands on it as the host has it; the first few they do not. */
    void alike(String leg) {
        for (int guest : new int[] {BUILDER, OTHER}) {
            StringBuilder other = new StringBuilder();
            int count = 0;
            for (int y = Y - 2; y < Y + 5; y++) {
                String[] shown = h.act(guest, "blocks " + -WIDE + " " + y + " " + -WIDE + " " + WIDE).split(" ");
                for (int i = 0, x = -WIDE; x <= WIDE; x++) {
                    for (int z = -WIDE; z <= WIDE; z++, i++) {
                        String hosts = h.world().getBlock(x, y, z) + ":" + h.world().getBlockMetadata(x, y, z);
                        if (!shown[i].equals(hosts) && !shown[i].startsWith("-") && !untold(hosts, shown[i]) && ++count <= 4) {
                            other.append(' ').append(x).append(',').append(y).append(',').append(z).append(" is ").append(hosts)
                                    .append(" shown as ").append(shown[i]).append(';');
                        }
                    }
                }
            }
            if (count > 0) {
                h.fail("after " + leg + " guest " + guest + " sees " + count + " blocks otherwise:" + other);
            }
        }
    }

    /** Farmland drying, a cactus and reeds growing: the game changes their count and tells none of its listeners. */
    private static boolean untold(String hosts, String shown) {
        String block = hosts.substring(0, hosts.indexOf(':') + 1);
        return shown.startsWith(block) && (block.equals("60:") || block.equals("81:") || block.equals("83:"));
    }

    static String key(ItemStack stack) {
        return stack.id + ":" + (stack.isDamageable() ? 0 : stack.getMetadata());
    }

    static int[] split(String thing) {
        String[] f = thing.split(":");
        return new int[] {Integer.parseInt(f[0]), Integer.parseInt(f[1])};
    }

    /** Where the open menu shows a place of the block's store; -1 when it does not. */
    int shown(int[] at, int index) {
        List<?> slots = h.player(BUILDER).menu.slots;
        Object store = store(h.world().getBlockEntity(at[0], at[1], at[2]), slots.subList(0, own(BUILDER)));
        for (int i = 0; i < own(BUILDER); i++) {
            if (held(slots.get(i), net.minecraft.inventory.Inventory.class) == store
                    && held(slots.get(i), int.class).equals(index)) {
                return i;
            }
        }
        return -1;
    }

    /** The block's own store, or, for one that keeps its things in another, the store the menu shows most of. */
    private static Object store(Object block, List<?> slots) {
        java.util.Map<Object, Integer> shown = new java.util.IdentityHashMap<>();
        Object most = block;
        for (Object slot : slots) {
            Object of = held(slot, net.minecraft.inventory.Inventory.class);
            if (of == block) {
                return block;
            }
            if (shown.merge(of, 1, Integer::sum) >= shown.getOrDefault(most, 0)) {
                most = of;
            }
        }
        return most;
    }

    /** A slot's inventory or its number in it. */
    private static Object held(Object slot, Class<?> type) {
        for (java.lang.reflect.Field field : InventorySlot.class.getDeclaredFields()) {
            if (field.getType() == type && java.lang.reflect.Modifier.isFinal(field.getModifiers())) {
                try {
                    field.setAccessible(true);
                    return field.get(slot);
                } catch (IllegalAccessException closed) {
                    throw new IllegalStateException(closed);
                }
            }
        }
        throw new IllegalStateException("a slot without its " + type);
    }

    /** The inventory's first slot in the open menu. */
    int own(int guest) {
        List<?> slots = h.player(guest).menu.slots;
        return Math.max(0, slots.size() - 36);
    }

    /** Has so many of a thing and lays them by clicks in that place of the store. */
    void fill(int[] at, int index, String name, int count) {
        h.then(() -> {
            String thing = thing(name);
            room();
            store.fetch(thing, count - has(thing));
            int more = count - has(thing);
            if (more > 0 && book.isRaw(thing)) {
                have(thing, more);
            }
            open(BUILDER, at);
            int slot = shown(at, index);
            if (slot < 0) {
                h.fail("the menu at " + at[0] + " " + at[1] + " " + at[2] + " shows no place " + index);
            } else {
                put(thing, slot, count, own(BUILDER));
                putBack(own(BUILDER));
                same("having laid " + name);
            }
            h.act(BUILDER, "close");
        });
        h.rest(1);
    }

    /**
     * That guest takes all of a thing out of a store by a shift click, or, from a menu that knows none, as the Aether's,
     * by a click there and one in a free place; how many it then has more.
     */
    int takes(int guest, int[] at, String thing) {
        int before = has(guest, thing);
        open(guest, at);
        for (int i = 0; i < own(guest); i++) {
            ItemStack stack = ((InventorySlot) h.player(guest).menu.slots.get(i)).getItem();
            if (stack != null && key(stack).equals(thing)) {
                h.act(guest, "click " + i + " 0 true");
                if (((InventorySlot) h.player(guest).menu.slots.get(i)).getItem() == stack) {
                    h.act(guest, "click " + i + " 0 false");
                    putBack(guest, own(guest));
                }
            }
        }
        String other = h.seesOther(guest);
        if (other != null) {
            h.fail("guest " + guest + " sees otherwise, taking " + thing + ": " + other);
        }
        h.act(guest, "close");
        return has(guest, thing) - before;
    }

    /** How much of a thing lies in the store at a place. */
    int holds(int[] at, String thing) {
        Object store = h.world().getBlockEntity(at[0], at[1], at[2]);
        int out = 0;
        for (int i = 0; store instanceof net.minecraft.inventory.Inventory
                && i < ((net.minecraft.inventory.Inventory) store).getSize(); i++) {
            ItemStack stack = ((net.minecraft.inventory.Inventory) store).getItem(i);
            out += stack != null && key(stack).equals(thing) ? stack.size : 0;
        }
        return out;
    }

    int has(String thing) {
        return has(BUILDER, thing);
    }

    int has(int guest, String thing) {
        int out = 0;
        for (ItemStack stack : h.player(guest).inventory.items) {
            out += stack != null && key(stack).equals(thing) ? stack.size : 0;
        }
        return out;
    }

    /** Clicks the block with an empty hand: a lever turns. */
    void flip(int[] at) {
        h.then(() -> {
            h.act(BUILDER, "close");
            emptyHand(BUILDER);
            h.use(BUILDER, at[0], at[1], at[2], 1);
        });
        h.rest(2);
    }

    void stand(double x, double z) {
        h.then(() -> {
            h.stand(BUILDER, x, Y, z);
            h.stand(OTHER, x + 1.0, Y, z);
        });
        h.rest(3);
    }

    /** The guest digs the block with what it holds, as long as that takes. */
    void dig(int x, int y, int z, int most) {
        h.then(() -> {
            h.act(BUILDER, "aim " + (x + 0.5) + " " + (y + 0.5) + " " + (z + 0.5));
            h.act(BUILDER, "startmining " + x + " " + y + " " + z + " 1");
        });
        h.until(most, () -> {
            h.act(BUILDER, "mining " + x + " " + y + " " + z + " 1");
            return h.world().getBlock(x, y, z) == 0;
        }, () -> h.fail(h.world().getBlock(x, y, z) + " at " + x + " " + y + " " + z + " stands after " + most + " ticks of digging"));
        h.then(() -> h.act(BUILDER, "stopmining"));
    }

    String thing(String name) {
        return name.matches("[0-9]+:[0-9]+") ? name : Workshop.called(book, name);
    }
}
