package lazuria.multiplayer.game.proof;

import java.util.ArrayList;
import java.util.List;
import lazuria.multiplayer.game.console.HostCommands;
import net.minecraft.client.ClientPlayerInteractionManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.mob.player.ClientPlayerEntity;

/**
 * Scripted actions, one per line: {@code <tick> <action> <arguments>}, ticks counted from the first
 * tick this client is in a world. Actions go through the client's own interaction manager, so the
 * same line plays in single player and, as packets, on a guest. Actions: {@code move x y z} (each may be
 * {@code ~} or {@code ~offset} from where the player is),
 * {@code look yaw pitch}, {@code select slot}, {@code use x y z face}, {@code useitem} (the held item in
 * the air), {@code interact class} (the nearest entity whose class name contains it), {@code dig x y z face ticks},
 * {@code click slot button shift}, {@code close}, {@code drop}, {@code chat text}, {@code trace label},
 * {@code achievements} (the achievements screen, opened as the pause menu's button opens it), {@code screen} (prints
 * the open screen's class), {@code slots} (prints the open menu's class and slot count);
 * by item rather than slot: {@code hold id} (the hotbar slot holding it), {@code clickitem id button shift
 * first|last} and {@code clickempty first|last} (the first or last such slot of the open menu); by inventory
 * place, {@code clickat player|block index button} (the open menu's slot that shows that slot of the player's
 * inventory, or of the other inventory: a block's).
 */
final class ProofScript {
    private final List<String[]> lines = new ArrayList<>();
    private int next;
    private int[] digging;

    ProofScript(List<String> source) {
        for (String line : source) {
            String trimmed = line.trim();
            if (!trimmed.isEmpty() && !trimmed.startsWith("#")) {
                lines.add(trimmed.split(" +"));
            }
        }
    }

    boolean digging() {
        return digging != null;
    }

    void tick(Minecraft mc, long tick) {
        ClientPlayerInteractionManager im = mc.interactionManager;
        if (digging != null) {
            im.tickBlockMining(digging[0], digging[1], digging[2], digging[3]);
            if (--digging[4] <= 0) {
                digging = null;
            }
        }
        while (next < lines.size() && Long.parseLong(lines.get(next)[0]) <= tick) {
            String[] w = lines.get(next++);
            System.out.println("[proof] " + mc.player.name + " " + String.join(" ", w));
            try {
                run(mc, im, w);
            } catch (RuntimeException error) {
                System.out.println("[proof] " + mc.player.name + " failed: " + error);
            }
        }
    }

    private void run(Minecraft mc, ClientPlayerInteractionManager im, String[] w) {
        ClientPlayerEntity p = mc.player;
        switch (w[1]) {
            case "move":
                p.setPositionAndAngles(at(w[2], p.x), at(w[3], p.y), at(w[4], p.z), p.yaw, p.pitch);
                break;
            case "look":
                p.yaw = (float) d(w[2]);
                p.pitch = (float) d(w[3]);
                break;
            case "select":
                p.inventory.selectedSlot = i(w[2]);
                break;
            case "use":
                im.useBlock(p, mc.world, p.inventory.getSelectedItem(), i(w[2]), i(w[3]), i(w[4]), i(w[5]));
                break;
            case "useitem":
                if (p.inventory.getSelectedItem() != null) {
                    im.useItem(p, mc.world, p.inventory.getSelectedItem());
                }
                break;
            case "interact":
                net.minecraft.entity.Entity target = nearest(mc, p, w[2]);
                if (target != null) {
                    im.interactEntity(p, target);
                }
                break;
            case "dig":
                im.startMiningBlock(i(w[2]), i(w[3]), i(w[4]), i(w[5]));
                digging = new int[] {i(w[2]), i(w[3]), i(w[4]), i(w[5]), i(w[6])};
                break;
            case "click":
                im.clickSlot(p.menu.networkId, i(w[2]), i(w[3]), w[4].equals("1") || w[4].equals("true"), p);
                break;
            case "hold":
                for (int slot = 0; slot < 9; slot++) {
                    if (p.inventory.items[slot] != null && p.inventory.items[slot].id == i(w[2])) {
                        p.inventory.selectedSlot = slot;
                        break;
                    }
                }
                break;
            case "clickitem":
                im.clickSlot(p.menu.networkId, find(p, i(w[2]), w[5].equals("last")), i(w[3]), w[4].equals("1"), p);
                break;
            case "clickempty":
                im.clickSlot(p.menu.networkId, find(p, -1, w[2].equals("last")), 0, false, p);
                break;
            case "clickat":
                im.clickSlot(p.menu.networkId, at(p, w[2].equals("player"), i(w[3])), i(w[4]), false, p);
                break;
            case "achievements":
                mc.openScreen(new net.minecraft.client.gui.screen.menu.AchievementsScreen(mc.stats));
                break;
            case "screen":
                System.out.println("[proof] " + p.name + " screen " + (mc.screen == null ? "none"
                        : mc.screen.getClass().getName()));
                break;
            case "slots":
                System.out.println("[proof] " + p.name + " slots " + p.menu.getClass().getName() + " " + p.menu.slots.size());
                break;
            case "close":
                p.closeMenu();
                mc.openScreen(null);
                break;
            case "drop":
                p.dropItem();
                break;
            case "chat":
                p.sendChat(HostCommands.rest(w, 2));
                break;
            case "trace":
                Proof.write(mc.world, HostCommands.rest(w, 2));
                break;
            case "readers":
                System.out.println("[proof] readers " + firstRead(p));
                break;
            default:
                System.out.println("[proof] unknown action " + w[1]);
        }
    }

    /** The first or last slot of the open menu holding item {@code id} ({@code -1}: empty). */
    private static int find(ClientPlayerEntity p, int id, boolean last) {
        int found = -1;
        for (int slot = 0; slot < p.menu.slots.size(); slot++) {
            net.minecraft.item.ItemStack stack = p.menu.getSlot(slot).getItem();
            if ((stack == null ? -1 : stack.id) == id && (found < 0 || last)) {
                found = slot;
            }
        }
        if (found < 0) {
            throw new IllegalStateException("no slot with item " + id + " in " + p.menu.getClass().getName());
        }
        return found;
    }

    /**
     * The open menu's slot that shows slot {@code index} of the player's inventory, or of the menu's other one: of
     * the slots showing that place, the one of the largest inventory, as a crafting result's own inventory, of one
     * stack, counts from 0 too (a rolling machine's grid is what the block holds). A block's slots are the ones the
     * menu lists before the player's: what a mod appends after them to every menu (a backpack's) is not the block's.
     */
    private static int at(ClientPlayerEntity p, boolean player, int index) {
        if (!player && p.menu == p.playerMenu) {
            throw new IllegalStateException("no block's menu open");
        }
        int found = -1;
        int size = -1;
        boolean passedPlayers = false;
        for (int slot = 0; slot < p.menu.slots.size(); slot++) {
            net.minecraft.inventory.slot.InventorySlot s = p.menu.getSlot(slot);
            net.minecraft.inventory.Inventory shown = inventory(s);
            passedPlayers |= shown == p.inventory;
            if (!player && passedPlayers) {
                break;
            }
            if ((shown == p.inventory) == player && shows(s, shown, index) && shown.getSize() > size) {
                found = slot;
                size = shown.getSize();
            }
        }
        if (found >= 0) {
            return found;
        }
        throw new IllegalStateException("no slot " + index + " of the " + (player ? "player's" : "other")
                + " inventory in " + p.menu.getClass().getName());
    }

    /**
     * Whether a slot shows that slot of that inventory: its place in it, the int field the game keeps private (the
     * first one declared, should a widened game show it public; the menu's index and the slot's x and y follow).
     */
    private static boolean shows(net.minecraft.inventory.slot.InventorySlot slot, net.minecraft.inventory.Inventory of,
            int index) {
        java.lang.reflect.Field place = null;
        for (java.lang.reflect.Field field : net.minecraft.inventory.slot.InventorySlot.class.getDeclaredFields()) {
            if (field.getType() == int.class && (place == null
                    || !java.lang.reflect.Modifier.isPublic(field.getModifiers()))) {
                place = place == null || java.lang.reflect.Modifier.isPublic(place.getModifiers()) ? field : place;
            }
        }
        if (place == null) {
            throw new IllegalStateException("a slot with no place");
        }
        try {
            place.setAccessible(true);
            return inventory(slot) == of && place.getInt(slot) == index;
        } catch (IllegalAccessException error) {
            throw new IllegalStateException(error);
        }
    }

    /** The inventory a slot shows: its one field of that type, which the game keeps private. */
    private static net.minecraft.inventory.Inventory inventory(net.minecraft.inventory.slot.InventorySlot slot) {
        for (java.lang.reflect.Field field : net.minecraft.inventory.slot.InventorySlot.class.getDeclaredFields()) {
            if (field.getType() == net.minecraft.inventory.Inventory.class) {
                try {
                    field.setAccessible(true);
                    return (net.minecraft.inventory.Inventory) field.get(slot);
                } catch (IllegalAccessException error) {
                    throw new IllegalStateException(error);
                }
            }
        }
        throw new IllegalStateException("a slot with no inventory");
    }

    /**
     * What a mod walking the recipe list finds for the player's crafting grid: the first recipe of the crafting
     * manager's list that matches it, and its output (docs/resolver/recipes.md, "Recipes": rule recipes.readers).
     */
    private static String firstRead(ClientPlayerEntity p) {
        if (!(p.menu instanceof net.minecraft.inventory.menu.PlayerMenu)) {
            return "no grid";
        }
        net.minecraft.inventory.CraftingInventory grid = ((net.minecraft.inventory.menu.PlayerMenu) p.menu).craftingInventory;
        for (Object o : net.minecraft.crafting.CraftingManager.getInstance().getRecipes()) {
            net.minecraft.crafting.recipe.Recipe recipe = (net.minecraft.crafting.recipe.Recipe) o;
            if (recipe.matches(grid)) {
                net.minecraft.item.ItemStack out = recipe.getResult(grid);
                return out == null ? "nothing" : out.id + ":" + out.getMetadata() + "x" + out.size + " "
                        + recipe.getClass().getName();
            }
        }
        return "none";
    }

    /** A coordinate, or with {@code ~} the player's own plus an offset ({@code ~}, {@code ~8}, {@code ~-2.5}). */
    private static double at(String s, double now) {
        return !s.startsWith("~") ? d(s) : s.length() == 1 ? now : now + d(s.substring(1));
    }

    private static double d(String s) {
        return Double.parseDouble(s);
    }

    private static int i(String s) {
        return Integer.parseInt(s);
    }

    private static net.minecraft.entity.Entity nearest(Minecraft mc, ClientPlayerEntity p, String kind) {
        net.minecraft.entity.Entity best = null;
        for (Object o : mc.world.entities) {
            net.minecraft.entity.Entity e = (net.minecraft.entity.Entity) o;
            boolean match = e != p && e.getClass().getName().toLowerCase().contains(kind.toLowerCase());
            if (match && p.squaredDistanceTo(e) < 36.0 && (best == null || p.squaredDistanceTo(e) < p.squaredDistanceTo(best))) {
                best = e;
            }
        }
        return best;
    }
}
