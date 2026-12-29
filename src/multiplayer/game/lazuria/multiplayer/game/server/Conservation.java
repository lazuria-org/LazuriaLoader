package lazuria.multiplayer.game.server;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import lazuria.multiplayer.rules.ListSnapshot;
import lazuria.hooks.b173.Access;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.inventory.CraftingInventory;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

/**
 * Item conservation on the host: every item in the loaded world (players, their cursors and
 * crafting grids, block entities and entities that are inventories, dropped items), counted by id
 * and metadata. A guest's move (a click, closing a menu) must leave the count unchanged; each one
 * that does not is a violation. Crafting results are reported apart, since crafting changes items. The walks go over
 * copies of the world's lists (rule host.count-snapshot).
 */
public final class Conservation {
    private final Host host;
    int moves;
    int violations;
    int crafts;
    /** Item ids the box's balance ever saw: their blocks stay counted once no item of them is left. */
    private final java.util.SortedSet<String> scopedIds = new java.util.TreeSet<>();

    Conservation(Host host) {
        this.host = host;
    }

    public long count() {
        long total = 0;
        for (long n : totals().values()) {
            total += n;
        }
        return total;
    }

    /** A craft changes the counts by design. Reading every machine in the world can itself wake a machine. */
    public Map<String, Long> beforeClick(boolean crafting) {
        return crafting ? Collections.emptyMap() : totals();
    }

    /** Items by {@code id:metadata}. */
    public Map<String, Long> totals() {
        World world = host.world;
        Map<String, Long> out = new TreeMap<>();
        Set<Object> seen = Collections.newSetFromMap(new IdentityHashMap<Object, Boolean>());
        for (Object o : ListSnapshot.taken(world.players)) {
            PlayerEntity p = (PlayerEntity) o;
            add(out, seen, p.inventory);
            add(out, p.inventory.getCursorItem());
            // its own menu too while another is open: a pack's accessory slots keep what they hold there
            for (net.minecraft.inventory.menu.InventoryMenu menu : new net.minecraft.inventory.menu.InventoryMenu[] {
                p.menu, p.playerMenu}) {
                for (Object slot : menu.slots) {
                    Object inventory = Access.slot_inventory(slot);
                    if (inventory instanceof CraftingInventory) {
                        add(out, seen, (Inventory) inventory);
                    }
                }
            }
        }
        for (Object be : ListSnapshot.taken(world.blockEntities)) {
            if (be instanceof Inventory && !((BlockEntity) be).isRemoved()) {
                add(out, seen, (Inventory) be);
            }
        }
        for (Object o : ListSnapshot.taken(world.entities)) {
            Entity e = (Entity) o;
            if (e.removed) {
                continue;
            }
            if (e instanceof ItemEntity) {
                add(out, ((ItemEntity) e).item);
            } else if (e instanceof Inventory && !(e instanceof PlayerEntity)) {
                add(out, seen, (Inventory) e);
            }
        }
        return out;
    }

    /**
     * The box's own balance: items players hold, items in block entities and dropped in the box,
     * and, for each item id seen there, the blocks of that id in the box.
     */
    public Map<String, Long> scoped(int[] box) {
        World world = host.world;
        Map<String, Long> items = new TreeMap<>();
        Set<Object> seen = Collections.newSetFromMap(new IdentityHashMap<Object, Boolean>());
        for (Object o : ListSnapshot.taken(world.players)) {
            PlayerEntity p = (PlayerEntity) o;
            add(items, seen, p.inventory);
            add(items, p.inventory.getCursorItem());
        }
        for (Object be : ListSnapshot.taken(world.blockEntities)) {
            BlockEntity b = (BlockEntity) be;
            if (be instanceof Inventory && !b.isRemoved() && in(box, b.x, b.y, b.z)) {
                add(items, seen, (Inventory) be);
            }
        }
        for (Object o : ListSnapshot.taken(world.entities)) {
            Entity e = (Entity) o;
            if (e instanceof ItemEntity && !e.removed && in(box, (int) Math.floor(e.x), (int) Math.floor(e.y),
                    (int) Math.floor(e.z))) {
                add(items, ((ItemEntity) e).item);
            }
        }
        scopedIds.addAll(items.keySet());
        Map<String, Long> out = new TreeMap<>();
        for (String key : scopedIds) {
            int id = Integer.parseInt(key.substring(0, key.indexOf(':')));
            out.put(key, items.getOrDefault(key, 0L) + blocks(world, box, id));
        }
        return out;
    }

    private static long blocks(World world, int[] box, int id) {
        long n = 0;
        for (int x = box[0]; x <= box[3]; x++) {
            for (int z = box[2]; z <= box[5]; z++) {
                for (int y = box[1]; y <= box[4]; y++) {
                    n += world.getBlock(x, y, z) == id ? 1 : 0;
                }
            }
        }
        return n;
    }

    private static boolean in(int[] box, int x, int y, int z) {
        return x >= box[0] && y >= box[1] && z >= box[2] && x <= box[3] && y <= box[4] && z <= box[5];
    }

    /**
     * An inventory's stacks, each counted once: a multiblock's blocks (a Railcraft coke oven's 26) can each
     * show the one inventory of their master, the same stacks every time.
     */
    private static void add(Map<String, Long> out, Set<Object> seen, Inventory inventory) {
        if (seen.add(inventory)) {
            for (int i = 0; i < inventory.getSize(); i++) {
                ItemStack stack = inventory.getItem(i);
                if (stack != null && seen.add(stack)) {
                    add(out, stack);
                }
            }
        }
    }

    private static void add(Map<String, Long> out, ItemStack stack) {
        if (stack != null && stack.size > 0) {
            out.merge(stack.id + ":" + stack.getMetadata(), (long) stack.size, Long::sum);
        }
    }

    /**
     * After a guest's click or close: the count must be what it was. What changed is named, with the menu: a store that
     * lies in no block or player (an ender chest, a bag) and a mod's own result slot change it rightly.
     */
    public void moved(String what, Map<String, Long> before, boolean crafting) {
        if (crafting) {
            crafts++;
            return;
        }
        moves++;
        Map<String, Long> changed = new TreeMap<>();
        before.forEach((key, n) -> changed.merge(key, -n, Long::sum));
        totals().forEach((key, n) -> changed.merge(key, n, Long::sum));
        changed.values().removeIf(n -> n == 0);
        if (!changed.isEmpty()) {
            violations++;
            host.log("CONSERVATION violation: " + what + " changed the item count by " + changed);
        }
    }

    public String summary() {
        return "conservation moves=" + moves + " violations=" + violations + " crafts=" + crafts + " items=" + count();
    }
}
