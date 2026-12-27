package lazuli.loader.tool.worldkit.game;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.entity.ItemEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.locale.Language;
import net.minecraft.nbt.NbtCompound;

/**
 * The items of a museum plot, which b1.7.3 can show only as dropped items or in containers: chests in
 * the front row holding one of each item (stations, like the archive's own containers), rows of glass
 * cases with one dropped item each and a wall sign naming it above, and recipe displays: a 3x3 grid of
 * dropped ingredients under glass, as a crafting grid reads from the street (top row furthest), and
 * the result beside it. Glass all round keeps the items out of a player's reach. Every dropped item is
 * recorded in the lot's {@code displays}. A dropped item is a live entity that mobs see: an item named in
 * {@code skip_displays} stays in the chests only (Fossils' Mosasaurus chases a Sio-Chiu-Le within 120
 * blocks from its pen, through glass, and its mod prints a chat line on every tick it does).
 */
final class Showcase {
    private static final int CHEST = 54;
    private final Site site;
    /** Translation keys of items never dropped as displays ({@code skip_displays}). */
    private final List<String> undropped;

    Showcase(Site site, List<String> undropped) {
        this.site = site;
        this.undropped = undropped;
    }

    /** Chests from front-row spot {@code u} holding one of each item; the next free spot. */
    int chests(Lot lot, int u, List<int[]> items) {
        for (int from = 0; from < items.size() && u < lot.width - 1; from += 27, u += 2) {
            if (!site.set(lot.x(u), lot.y(1), lot.z(0), CHEST, 0, false, "item chest")
                    || !site.blockEntitySaves(lot.x(u), lot.y(1), lot.z(0), "item chest")) {
                break;
            }
            int put = 0;
            for (int i = from; i < Math.min(items.size(), from + 27); i++) {
                put += site.put(lot.x(u), lot.y(1), lot.z(0), i - from, items.get(i)[0], items.get(i)[1], 1);
            }
            lot.station(u, 1, 0, CHEST, 0, "container").put("block_entity", "Chest");
            lot.facts.merge("chest_stacks", put, (a, b) -> (Integer) a + (Integer) b);
        }
        return u;
    }

    /**
     * The items' glass cases and up to {@code count} recipes from row {@code v}: the recipes beside a
     * single row of cases when they fit there, else below; the next free row.
     */
    int band(Lot lot, int v, List<int[]> items, List<Recipes.Grid> grids, int rows, int count) {
        int per = (lot.width - 2) / 2;
        int after = cases(lot, v, per, rows, items);
        int n = Math.min(items.size(), per * rows);
        int beside = n <= per ? (n == 0 ? 0 : 2 * n + 1) : -1;
        if (beside >= 0 && beside + 7 <= lot.width - 1) {
            return Math.max(after, recipes(lot, v, beside, grids, count));
        }
        return recipes(lot, after + (n > 0 ? 1 : 0), 0, grids, count);
    }

    /** Rows of glass cases from row {@code v}, {@code per} to a row, at most {@code rows} rows; the next free row. */
    private int cases(Lot lot, int v, int per, int rows, List<int[]> items) {
        int shown = 0;
        for (int from = 0; from < items.size() && from < per * rows; from += per) {
            int n = Math.min(per, items.size() - from);
            glass(lot, 1, 2 * n + 1, v - 1, v + 1);
            for (int i = 0; i < n; i++) {
                int[] item = items.get(from + i);
                int u = 2 + 2 * i;
                if (drop(lot, u, v, item[0], item[1])) {
                    site.text(lot.x(u), lot.y(2), lot.z(v - 1), Site.WALL_SIGN, wallFacing(lot), Scenery.lines(name(item[0], item[1])));
                    shown++;
                }
            }
            v += 4;
        }
        lot.facts.put("items_shown", shown);
        return items.isEmpty() ? v : v - 1;
    }

    /** Up to {@code count} recipe displays side by side from row {@code v}, from {@code u}; the next free row. */
    private int recipes(Lot lot, int v, int from, List<Recipes.Grid> grids, int count) {
        int shown = 0;
        for (Recipes.Grid g : grids) {
            int u0 = Math.max(1, from) + 6 * shown;
            if (shown >= count || u0 + 6 > lot.width - 1) {
                break;
            }
            if (!showable(g)) {
                continue;
            }
            glass(lot, u0, u0 + 6, v - 1, v + 3);
            boolean mirror = lot.dir > 0;
            for (int c = 0; c < 9; c++) {
                ItemStack s = g.cells[c];
                int u = mirror ? u0 + 5 - c % 3 : u0 + 1 + c % 3;
                site.clear(lot.x(u), lot.y(1), lot.z(v + 2 - c / 3));
                if (s != null) {
                    drop(lot, u, v + 2 - c / 3, s.id, Math.max(0, s.getMetadata()));
                }
            }
            drop(lot, mirror ? u0 + 1 : u0 + 5, v + 1, g.result.id, Math.max(0, g.result.getMetadata()));
            String[] lines = Scenery.lines(name(g.result.id, g.result.getMetadata()));
            String[] sign = {"recipe", lines[0], lines.length > 1 ? lines[1] : "", g.result.size > 1 ? "x" + g.result.size : ""};
            site.text(lot.x(mirror ? u0 + 4 : u0 + 2), lot.y(2), lot.z(v - 1), Site.WALL_SIGN, wallFacing(lot), sign);
            shown++;
        }
        lot.facts.put("recipes_shown", shown);
        return shown == 0 ? v : v + 5;
    }

    /** Whether every stack of a recipe names an item the game has. */
    private static boolean showable(Recipes.Grid g) {
        if (!known(g.result)) {
            return false;
        }
        for (ItemStack s : g.cells) {
            if (s != null && !known(s)) {
                return false;
            }
        }
        return true;
    }

    private static boolean known(ItemStack s) {
        return s.id > 0 && s.id < Item.BY_ID.length && Item.BY_ID[s.id] != null;
    }

    /** A glass block from {@code u0} to {@code u1}, rows {@code va..vb}: the front row one high, the rest two. */
    private void glass(Lot lot, int u0, int u1, int va, int vb) {
        for (int u = u0; u <= u1; u++) {
            for (int v = va; v <= vb; v++) {
                site.set(lot.x(u), lot.y(1), lot.z(v), Site.GLASS, 0, true, "case");
                if (v > va) {
                    site.set(lot.x(u), lot.y(2), lot.z(v), Site.GLASS, 0, true, "case");
                }
            }
        }
    }

    /** A dropped item in the cell at {@code (u, 1, v)}, opened first; true when it is there. */
    private boolean drop(Lot lot, int u, int v, int id, int damage) {
        site.clear(lot.x(u), lot.y(1), lot.z(v));
        if (dropItem(lot.x(u) + 0.5, lot.y(1), lot.z(v) + 0.5, id, damage)) {
            lot.displays.add(new int[] {lot.x(u), lot.y(1), lot.z(v), id, damage});
            return true;
        }
        lot.failures.add("item " + id + ":" + damage + " not shown");
        return false;
    }

    /**
     * Drops one item at a spot, still, with the longest life a saved item keeps (its age is saved as a
     * short); one whose item throws while it ticks or saves is removed. True when it stays.
     */
    private boolean dropItem(double x, double y, double z, int id, int damage) {
        if (id <= 0 || id >= Item.BY_ID.length || Item.BY_ID[id] == null) {
            return false;
        }
        if (undropped.contains(Survey.itemName(id, damage))) {
            site.failures.add("drop " + id + ":" + damage + ": not dropped (skip_displays)");
            return false;
        }
        ItemEntity e;
        try {
            e = new ItemEntity(site.world, x, y, z, new ItemStack(id, 1, damage));
            e.velocityX = 0;
            e.velocityY = 0;
            e.velocityZ = 0;
            e.age = Short.MIN_VALUE;
            site.world.addEntity(e);
            e.tick();
            e.writeNbt(new NbtCompound());
        } catch (RuntimeException | LinkageError error) {
            site.failures.add("drop " + id + ":" + damage + ": " + error);
            return false;
        }
        return !e.removed;
    }

    /** The wall sign metadata that faces the lot's street. */
    static int wallFacing(Lot lot) {
        return lot.dir > 0 ? 2 : 3;
    }

    /** An item's display name, else its translation key without the {@code item.}/{@code tile.} prefix. */
    static String name(int id, int damage) {
        String key = Survey.itemName(id, damage);
        try {
            String shown = Language.getInstance().translateName(key);
            if (shown != null && !shown.trim().isEmpty() && !shown.endsWith(".name")) {
                return shown.trim();
            }
        } catch (RuntimeException | LinkageError error) {
            // no translation: the key below
        }
        return key.replaceFirst("^(item|tile)\\.", "");
    }

    /** The archive's own items (not block items, not base-game ids), each distinct damage value. */
    static List<int[]> items(Catalog catalog, String mod) {
        List<int[]> out = new ArrayList<>();
        for (Catalog.ItemKind k : catalog.items) {
            if (!k.ofBlock && !Attribution.gameItem(k.id) && Catalog.mod(k.owner).equals(mod) && k.id < Item.BY_ID.length) {
                for (int damage : k.damages) {
                    out.add(new int[] {k.id, damage});
                }
            }
        }
        return out;
    }
}
