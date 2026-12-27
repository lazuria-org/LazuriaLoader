package lazuli.loader.tool.worldkit.game;

import java.util.ArrayList;
import java.util.List;
import lazuli.loader.tool.worldkit.Node;
import net.minecraft.block.BlockWithBlockEntity;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.inventory.Inventory;

/**
 * One museum plot per archive, built from the registry alone: a front row of the archive's container
 * blocks (the stations: each block-entity block whose placed block entity holds items) and chests with
 * one of each of its items, then rows of its block ids, each a sign naming the id followed by its
 * variants, two blocks apart, then the archive's items that place something when used on the floor, its items in
 * glass cases and a few of its recipes ({@link Showcase}: {@code item_rows}, default 2, and
 * {@code recipes}, default 3), then a glass pen per entity under a glowstone roof with a spawner cage
 * per mob ({@link Pens}). A plot that shows none of it is cleared. A block with an item shows each distinct damage
 * value of that item, placed by the item's own code (which makes its block entity and orientation);
 * a block without one shows each distinct metadata value, set directly. Liquids get a glass basin, fire a netherrack
 * base. Storage containers ({@link Pens#storage}) are filled with the archive's own items; machines get the power source the layout
 * names for the archive, if any.
 */
final class Museum {
    private final Site site;
    private final Catalog catalog;
    private final Refs refs;
    private final Node config;
    private List<Recipes.Grid> grids;

    Museum(Site site, Catalog catalog, Refs refs, Node config) {
        this.site = site;
        this.catalog = catalog;
        this.refs = refs;
        this.config = config;
    }

    /**
     * The archives that get a plot (every owner of a block or item id of its own or an entity, minus
     * {@code skip}; one that only registers base-game ids again changes the game, for the board),
     * smallest first; {@code range: [from, to]} takes a slice, so one museum can span two districts.
     */
    List<String> mods() {
        List<String> out = new ArrayList<>();
        List<String> skip = new ArrayList<>();
        for (Node n : config.list("skip")) {
            skip.add(n.text());
        }
        for (Catalog.BlockKind k : catalog.blocks) {
            if (!Attribution.gameBlock(k.id)) {
                add(out, skip, Catalog.mod(k.owner));
            }
        }
        for (Catalog.ItemKind k : catalog.items) {
            if (!k.ofBlock && !Attribution.gameItem(k.id)) {
                add(out, skip, Catalog.mod(k.owner));
            }
        }
        for (Catalog.EntityKind k : catalog.entities) {
            add(out, skip, Catalog.mod(k.owner));
        }
        out.sort(java.util.Comparator.comparingInt(this::size).thenComparing(m -> m));
        int[] range = config.ints("range");
        return range == null ? out : out.subList(Math.min(range[0], out.size()), Math.min(range[1], out.size()));
    }

    /** A rough plot size, so plots of a row have similar depths: variants, plus a pen's worth per entity. */
    private int size(String mod) {
        int n = 0;
        for (Catalog.BlockKind k : catalog.blocks) {
            n += Catalog.mod(k.owner).equals(mod) ? k.metas.size() + 4 : 0;
        }
        for (Catalog.EntityKind k : catalog.entities) {
            n += Catalog.mod(k.owner).equals(mod) ? 6 : 0;
        }
        return n + Math.min(Showcase.items(catalog, mod).size(), 28) / 2;
    }

    /** Entity keys the layout keeps out of pens ({@code skip_entities}). */
    private List<String> skipped() {
        List<String> out = new ArrayList<>();
        for (Node n : config.list("skip_entities")) {
            out.add(n.text());
        }
        return out;
    }

    private static void add(List<String> out, List<String> skip, String mod) {
        if (!out.contains(mod) && !skip.contains(mod) && !mod.equals("unknown")) {
            out.add(mod);
        }
    }

    /** Builds a placed plot; false when it shows nothing, after which it is cleared ({@link #wipe}). */
    boolean build(Lot lot) {
        int per = (lot.width - 2) / 2;
        List<int[]> items = Showcase.items(catalog, lot.mod);
        List<String> undropped = new ArrayList<>();
        for (Node n : config.list("skip_displays")) {
            undropped.add(n.text());
        }
        Showcase showcase = new Showcase(site, undropped);
        site.sign(lot.x(0), lot.y(1), lot.z(0), lot.signToStreet(), split(lot.title));
        List<Catalog.BlockKind> blocks = new ArrayList<>();
        for (Catalog.BlockKind k : catalog.blocks) {
            if (Catalog.mod(k.owner).equals(lot.mod)) {
                blocks.add(k);
            }
        }
        int u = 2;
        for (Catalog.BlockKind k : blocks) {
            if (!(k.block instanceof BlockWithBlockEntity) || u >= lot.width - 1 || k.material.equals("liquid")) {
                continue;
            }
            if (cell(lot, k, variants(k).get(0), u, 0)) {
                BlockEntity be = site.world.getBlockEntity(lot.x(u), lot.y(1), lot.z(0));
                if (be instanceof Inventory) {
                    lot.station(u, 1, 0, k.id, site.world.getBlockMetadata(lot.x(u), lot.y(1), lot.z(0)), "container")
                            .put("block_entity", catalog.blockEntityKey(be.getClass()));
                    u += 2;
                    continue;
                }
            }
            site.clear(lot.x(u), lot.y(1), lot.z(0));
        }
        showcase.chests(lot, u, items);
        int v = 2;
        int variants = 0;
        int spots = lot.width / 2;
        int at = 0;
        for (Catalog.BlockKind k : blocks) {
            List<Integer> values = variants(k);
            if (at > 0 && at + 1 + values.size() > spots) {
                v += 2;
                at = 0;
            }
            site.sign(lot.x(2 * at++), lot.y(1), lot.z(v), lot.signToStreet(), "id " + k.id + (hasItem(k) && k.item != k.id
                    ? " i" + k.item : ""), k.key,
                    values.size() + (hasItem(k) ? " by item" : " metas"));
            for (int value : values) {
                if (at >= spots) {
                    v += 2;
                    at = 0;
                }
                if (cell(lot, k, value, 2 * at++, v)) {
                    variants++;
                }
            }
        }
        v += at > 0 ? 2 : 0;
        lot.facts.put("block_ids", blocks.size());
        lot.facts.put("variants_placed", variants);
        Pens pens = new Pens(site, catalog, skipped());
        v = pens.itemUse(lot, v, per);
        v = showcase.band(lot, v + 1, items, recipes(lot.mod), config.num("item_rows", 2), config.num("recipes", 3));
        v = pens.pens(lot, v, config.num("cage_delay", Short.MAX_VALUE), config.num("pen_setback", 9));
        lot.depth = v + 1;
        boolean shown = variants > 0 || !lot.stations.isEmpty() || !lot.displays.isEmpty()
                || (Integer) lot.facts.get("items_placing") > 0 || (Integer) lot.facts.get("pens") > 0;
        if (shown) {
            fence(site, lot);
        }
        return shown;
    }

    /** The recipes whose result is one of the archive's ids, one per result. */
    private List<Recipes.Grid> recipes(String mod) {
        if (grids == null) {
            grids = Recipes.all();
        }
        List<Recipes.Grid> out = new ArrayList<>();
        java.util.Set<Integer> seen = new java.util.HashSet<>();
        for (Recipes.Grid g : grids) {
            if (catalog.modOfItem(g.result.id).equals(mod) && seen.add(g.result.id)) {
                out.add(g);
            }
        }
        return out;
    }

    /** Clears a plot that shows nothing (its box from the floor up, the floor back to grass). */
    void wipe(Lot lot) {
        site.fill(lot.x(-1), lot.y(1), lot.z(-1), lot.x(lot.width), lot.y(6), lot.z(lot.depth + 1), Site.AIR, 0);
        site.fill(lot.x(-1), lot.y(0), lot.z(-1), lot.x(lot.width), lot.y(0), lot.z(lot.depth + 1), Site.GRASS, 0);
        lot.stations.clear();
        lot.entities.clear();
    }

    /** Places one variant at a spot; true when the block is there afterwards. */
    private boolean cell(Lot lot, Catalog.BlockKind k, int meta, int u, int v) {
        int x = lot.x(u);
        int y = lot.y(1);
        int z = lot.z(v);
        if (k.material.equals("liquid")) {
            site.fill(x - 1, y - 1, z - 1, x + 1, y, z + 1, Site.GLASS, 0);
        } else if (k.material.equals("fire")) {
            site.set(x, y - 1, z, Site.NETHERRACK, 0, true, "fire base");
        }
        if (!hasItem(k)) {
            site.set(x, y, z, k.id, meta, true, "block " + k.id + ":" + meta);
        } else if (!placedByItem(k, meta, x, y, z)) {
            lot.failures.add("item " + k.id + ":" + meta + " placed nothing");
            return false;
        }
        if (site.world.getBlock(x, y, z) != k.id || !site.blockEntitySaves(x, y, z, "block " + k.id + ":" + meta)) {
            lot.failures.add("variant " + k.id + ":" + meta + " did not stay");
            return false;
        }
        BlockEntity be = site.world.getBlockEntity(x, y, z);
        if (be != null) {
            power(lot, k, x, y, z);
            if (be instanceof Inventory) {
                new Pens(site, catalog, skipped()).fill(lot, x, y, z, config.num("fill_slots", 9), config.num("fill_count", 4));
            }
        }
        return true;
    }

    /**
     * Places a variant the way a player would, with the block's own item at that damage, so the block
     * entity and orientation come from the mod's placement code (some blocks only make their block
     * entity there), from the street side, and when that places nothing, from above the spot. True when
     * that left the block at the spot.
     */
    private boolean placedByItem(Catalog.BlockKind k, int meta, int x, int y, int z) {
        for (boolean above : new boolean[] {false, true}) {
            if (site.use(x, y, z, k.item, meta, 0F, above, "item-place " + k.item + ":" + meta) && site.world.getBlock(x, y, z) == k.id) {
                return true;
            }
            site.clear(x, y, z);
        }
        return false;
    }

    /** Whether a block is placed through its own item: it has one, and is neither liquid nor fire. */
    private static boolean hasItem(Catalog.BlockKind k) {
        return !k.material.equals("liquid") && !k.material.equals("fire") && k.item >= 0;
    }

    /**
     * The values to show: the item's distinct damage values when the block has an item (states the
     * game can make), else the block's distinct metadata values. An item with subtypes whose name is the
     * same at every damage (Thaumcraft's apparatus, which names it by the block) places the block's
     * distinct metadata values as its damage values.
     */
    private static List<Integer> variants(Catalog.BlockKind k) {
        if (!hasItem(k)) {
            return k.metas;
        }
        net.minecraft.item.Item item = net.minecraft.item.Item.BY_ID[k.item];
        List<Integer> damages = Survey.damages(item);
        return damages.size() == 1 && item.hasCustomData && k.metas.size() > 1 ? k.metas : damages;
    }

    /** The layout's power source for this archive, under the machine, with its fuel. */
    private void power(Lot lot, Catalog.BlockKind k, int x, int y, int z) {
        for (Node p : config.list("power")) {
            if (!lot.mod.contains(p.str("mod", "\u0000"))) {
                continue;
            }
            int source = refs.block(p.str("block", null));
            if (source <= 0 || source == k.id) {
                continue;
            }
            site.set(x, y - 1, z, source, p.num("meta", 0), false, "power " + source);
            Node fuel = p.get("fuel");
            if (fuel.raw() != null) {
                site.put(x, y - 1, z, fuel.num("slot", 0), refs.item(fuel.str("item", null)), fuel.num("damage", 0),
                        fuel.num("count", 64));
            }
            lot.facts.merge("powered", 1, (a, b) -> (Integer) a + (Integer) b);
        }
    }

    static void fence(Site site, Lot lot) {
        for (int v = 0; v <= lot.depth; v++) {
            site.set(lot.x(-1), lot.y(1), lot.z(v), Site.FENCE, 0, true, "fence");
            site.set(lot.x(lot.width), lot.y(1), lot.z(v), Site.FENCE, 0, true, "fence");
        }
        for (int u = -1; u <= lot.width; u++) {
            site.set(lot.x(u), lot.y(1), lot.z(lot.depth), Site.FENCE, 0, true, "fence");
        }
    }

    static String[] split(String text) {
        String[] out = new String[4];
        for (int i = 0; i < 4; i++) {
            int from = i * 15;
            out[i] = from >= text.length() ? "" : text.substring(from, Math.min(text.length(), from + 15));
        }
        return out;
    }
}
