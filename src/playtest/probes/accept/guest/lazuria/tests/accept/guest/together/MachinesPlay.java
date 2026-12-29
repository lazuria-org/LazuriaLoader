package lazuria.tests.accept.guest.together;

import java.util.List;
import java.util.Map;
import lazuria.multiplayer.game.server.Host;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.inventory.Inventory;
import net.minecraft.inventory.slot.InventorySlot;
import net.minecraft.item.ItemStack;

/**
 * Two guests at each block of {@code accept.machines} ({@code id:meta,...}) that holds items, its slots filled with
 * string, which no machine uses up but EE2's relays (bedrock there): both open it at once, click the same slot in the
 * same tick, one mines it while the other has its screen open, and one leaves with its screen open and a stack on the
 * cursor. Every item is counted before and after each.
 */
final class MachinesPlay extends Script {
    private static final int STRING = 287;
    private static final int BEDROCK = 7;
    private static final int PICKAXE = 278;
    /** Machines whose mod drops nothing of what they hold, or one stack alone, as they are dug out, alone too. */
    private static final List<String> SWALLOW = java.util.Arrays.asList("TileEntityCombPresserBee", "TileEntityIncubatorBee",
            "JBTileEntityDynamo", "TileBlueprintLibrary", "TileAssemblyTable", "TileDetectorTank", "TileDetectorSheep",
            "TileEntityRotaryMacerator", "TileEntitySingularityCompressor", "TileEntityCentrifugeExtractor");
    /** Machines two players do not share as they do a chest, as their mod means it, and why. */
    private static final Map<String, String> APART = new java.util.HashMap<>();

    static {
        APART.put("TileEntityPersonalChest", "opens for its owner alone");
        APART.put("TileEntityTradeOMat", "shows its owner another screen");
        APART.put("MLTileEntityBuilding", "cannot be dug out");
        APART.put("R2TileEntityNetherStorage", "keeps its content where every other has it");
        APART.put("TileEntityChanger", "gives for what is laid in (--play=bank)");
        APART.put("TileEnderChest", "is hard as bedrock while open, and keeps its content where every other has it");
        APART.put("TileEntityTownHall", "has a screen without a place for items");
    }

    private final Mate a;
    private final Mate b;
    private String at;
    private int filler = STRING;
    private Map<String, Long> before;

    MachinesPlay(Host host, List<Mate> mates) {
        super(host, mates);
        a = mates.get(0);
        b = mates.get(1);
        then(this::floor);
        join(a, 0.5, -1.5);
        join(b, 0.5, 2.5);
        then(this::floor);
        for (int[] stack : blocks()) {
            then(() -> machine(stack[0], stack[1]));
        }
    }

    private void place(int id, int meta) {
        // closed first: what a slot took under another menu is told as the player's own a tick later, and one emptied
        // within that tick would be told of never, on Beta's own server too
        then(() -> mates.forEach(mate -> mate.act("close")));
        rest(2);
        then(() -> {
            clean();
            int[] item = {id, meta, 1};
            a.act("hold " + HostedGame.text(item));
            a.player().inventory.items[a.player().inventory.selectedSlot] = HostedGame.stack(item);
            a.act("use 0 " + (Y - 1) + " 0 1");
            if (world.block(0, Y, 0) != id || world.meta(0, Y, 0) != meta) {
                System.out.println("PLAY note " + id + ":" + meta + " placed by hand is " + world.block(0, Y, 0) + ":"
                        + world.meta(0, Y, 0));
            }
            if (world.block(0, Y, 0) != id) {
                world.setBlock(0, Y, 0, id, meta);
            }
            if (structure(id, meta)) {
                stand(b, 0.5, 4.5); // the machine stands where it stood
                rest(40);
            }
        });
        rest(5);
        then(() -> {
            Inventory inventory = (Inventory) entity();
            filler = inventory != null && inventory.getClass().getSimpleName().startsWith("TileRelay") ? BEDROCK : STRING;
            for (int i = 0; inventory != null && i < inventory.getSize(); i++) {
                inventory.setItem(i, new ItemStack(filler, 8, 0));
            }
        });
        rest(3);
    }

    private BlockEntity entity() {
        BlockEntity entity = host.world.getBlockEntity(0, Y, 0);
        return entity instanceof Inventory && ((Inventory) entity).getSize() > 0 ? entity : null;
    }

    private void clean() {
        for (Mate mate : mates) {
            java.util.Arrays.fill(mate.player().inventory.items, null);
            mate.player().inventory.setCursorItem(null);
        }
        Inventory last = (Inventory) entity();
        for (int i = 0; last != null && i < last.getSize(); i++) {
            last.setItem(i, null);
        }
        floor();
        for (Object o : host.world.entities.toArray()) {
            if (o != a.player() && o != b.player()) {
                ((net.minecraft.entity.Entity) o).remove();
            }
        }
        stand(a, 0.5, -1.5);
        stand(b, 0.5, 2.5);
    }

    private void machine(int id, int meta) {
        then(() -> mates.forEach(mate -> mate.act("close"))); // the one before may still be open, as its mod has it
        place(id, meta);
        then(() -> {
            if (entity() == null) {
                System.out.println("PLAY skip " + id + ":" + meta + " holds no items");
                return;
            }
            at = id + ":" + meta + " " + entity().getClass().getSimpleName();
            String apart = APART.get(entity().getClass().getSimpleName());
            if (apart != null) {
                System.out.println("PLAY skip " + at + " " + apart);
                return;
            }
            use(a);
            use(b);
            rest(4);
            then(() -> opened(id, meta));
        });
    }

    private static void use(Mate mate) {
        mate.act("hold -");
        mate.player().inventory.items[mate.player().inventory.selectedSlot] = null;
        mate.act("use 0 " + Y + " 0 1");
    }

    private void opened(int id, int meta) {
        String first = a.act("screen");
        String second = b.act("screen");
        if (first.isEmpty() && second.isEmpty()) {
            System.out.println("PLAY skip " + at + " opens no screen");
            return;
        }
        at += " " + first.substring(first.lastIndexOf('.') + 1);
        if (!first.equals(second)) {
            fail(at + ": one guest has " + first + " open, the other " + (second.isEmpty() ? "nothing" : second));
            return;
        }
        List<Integer> slots = new java.util.ArrayList<>();
        for (int i = 0; i < a.player().menu.slots.size(); i++) {
            ItemStack stack = ((InventorySlot) a.player().menu.slots.get(i)).getItem();
            if (stack != null && stack.id == filler) {
                slots.add(i);
            }
        }
        same("opened");
        before = count();
        if (!slots.isEmpty()) {
            int slot = slots.get(0);
            int next = slots.get(Math.min(1, slots.size() - 1));
            race("both take slot " + slot, "click " + slot + " 0 false", "click " + slot + " 0 false");
            race("both put back in " + slot, "click " + slot + " 0 false", "click " + slot + " 0 false");
            race("one shift-clicks slot " + next + ", the other takes half", "click " + next + " 0 true",
                    "click " + next + " 1 false");
            race("the other way round", "click " + slot + " 1 false", "click " + slot + " 0 true");
        } else {
            System.out.println("PLAY note " + at + " shows none of its items");
        }
        then(() -> {
            broken(id, meta, slots);
            left(id, meta, slots);
        });
    }

    /** Both guests act on what each saw, before the host heard of either. */
    private void race(String what, String first, String second) {
        then(() -> {
            a.ask(first);
            b.ask(second);
            a.handle();
            b.handle();
        });
        rest(4);
        then(() -> counted(what));
        then(() -> same(what));
    }

    private void counted(String what) {
        Map<String, Long> changed = changed(before, count());
        changed.keySet().removeIf(item -> !item.startsWith(filler + ":")); // leaves drop in the world below
        if (!changed.isEmpty()) {
            fail(at + ": " + what + ": items changed by " + changed);
        }
        before = count();
    }

    private void same(String what) {
        for (Mate mate : mates) { // what it picks up between two looks shows a tick later
            String[] other = new String[1];
            until(5, () -> (other[0] = seesOther(mate)) == null, () -> fail(at + ": " + what + ": " + mate.name
                    + " still sees another " + other[0]));
        }
    }

    /** One guest digs the machine out while the other looks into it. */
    private void broken(int id, int meta, List<Integer> slots) {
        place(id, meta);
        then(() -> {
            use(b);
            a.act("hold " + PICKAXE + ":0*1");
            a.player().inventory.items[a.player().inventory.selectedSlot] = new ItemStack(PICKAXE, 1, 0);
        });
        rest(3);
        then(() -> {
            before = count();
            a.act("startmining 0 " + Y + " 0 2");
        });
        until(600, () -> {
            if (world.block(0, Y, 0) == 0) {
                return true;
            }
            a.act("mining 0 " + Y + " 0 2");
            return false;
        }, () -> fail(at + ": not dug out in 600 ticks"));
        then(() -> grabbed(slots)); // in the tick it went, before the host closes anything
        rest(5);
        then(() -> grabbed(slots)); // and later, where the menu stays
        then(() -> whole());
        then(() -> {
            String open = b.act("screen");
            if (!open.isEmpty() || b.player().menu != b.player().playerMenu) {
                fail(at + ": dug out, but " + b.name + " still has " + open + " open");
            }
            Map<String, Long> changed = changed(before, count());
            changed.keySet().removeIf(item -> !item.startsWith(filler + ":"));
            if (!changed.isEmpty() && SWALLOW.stream().anyMatch(at::contains)) {
                System.out.println("PLAY note " + at + " drops nothing as it is dug out, as its mod has it: " + changed);
            } else if (!changed.isEmpty()) {
                fail(at + ": dug out: its content changed by " + changed);
            }
            same("dug out");
        });
    }

    /** The other guest takes what the machine's screen still shows, and lays one of it down apart. */
    private void grabbed(List<Integer> slots) {
        int own = b.player().menu.slots.size() - 9;
        if (b.act("screen").isEmpty() || b.player().menu == b.player().playerMenu) {
            return;
        }
        for (int i = 0; i < slots.size() && i < 4; i++) {
            b.act("click " + slots.get(i) + " 0 false");
            b.act("click " + (own + 2 * i) + " 1 false");
            b.act("click " + (own + 2 * i + 1) + " 0 false");
        }
    }

    /** No stack of nothing, or of less: laid down again it would give items for free. */
    private void whole() {
        for (Mate mate : mates) {
            for (ItemStack stack : mate.player().inventory.items) {
                if (stack != null && stack.size <= 0) {
                    fail(at + ": dug out: " + mate.name + " holds a stack of " + stack.size);
                }
            }
            ItemStack cursor = mate.player().inventory.getCursorItem();
            if (cursor != null && cursor.size <= 0) {
                fail(at + ": dug out: " + mate.name + " has a stack of " + cursor.size + " on its cursor");
            }
        }
    }

    /** One guest leaves with the screen open and a stack on the cursor, and comes back. */
    private void left(int id, int meta, List<Integer> slots) {
        if (slots.isEmpty()) {
            return;
        }
        place(id, meta);
        then(() -> use(a));
        rest(4);
        then(() -> {
            before = count();
            a.act("click " + slots.get(0) + " 0 false");
            if (a.player().inventory.getCursorItem() == null) {
                System.out.println("PLAY note " + at + " gives nothing to the cursor");
            }
            a.leave();
        });
        until(200, a::gone, () -> fail(at + ": the host never let the guest go"));
        rest(5);
        join(a, 0.5, -1.5);
        rest(3);
        then(() -> {
            Map<String, Long> changed = changed(before, count());
            changed.keySet().removeIf(item -> !item.startsWith(filler + ":"));
            if (!changed.isEmpty()) {
                fail(at + ": left with the screen open and a stack on the cursor: items changed by " + changed);
            }
            same("back after leaving with the screen open");
            ok(at);
        });
    }
}
