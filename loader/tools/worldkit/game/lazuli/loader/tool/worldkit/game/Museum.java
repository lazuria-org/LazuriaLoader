package lazuli.loader.tool.worldkit.game;

import java.util.ArrayList;
import java.util.List;
import lazuli.loader.tool.worldkit.Node;
import net.minecraft.block.BlockWithBlockEntity;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.inventory.Inventory;

/**
 * One museum plot per archive, built from the registry alone: a front row of the archive's container
 * blocks (the stations: each block-entity block whose placed block entity holds items), then one row per block id with each variant two blocks apart
 * and a sign naming the id, then the archive's items that place something when used on the floor,
 * then a glass pen per entity under a glowstone roof. A block with an item shows each distinct damage
 * value of that item, placed by the item's own code (which makes its block entity and orientation);
 * a block without one shows each distinct metadata value, set directly. Liquids get a glass basin, fire a netherrack
 * base. Containers are filled with the archive's own items; machines get the power source the layout
 * names for the archive, if any.
 */
final class Museum {
    private final Site site;
    private final Catalog catalog;
    private final Refs refs;
    private final Node config;

    Museum(Site site, Catalog catalog, Refs refs, Node config) {
        this.site = site;
        this.catalog = catalog;
        this.refs = refs;
        this.config = config;
    }

    /**
     * The archives that get a plot (every owner of a block, item or entity, minus {@code skip}),
     * smallest first; {@code range: [from, to]} takes a slice, so one museum can span two districts.
     */
    List<String> mods() {
        List<String> out = new ArrayList<>();
        List<String> skip = new ArrayList<>();
        for (Node n : config.list("skip")) {
            skip.add(n.text());
        }
        for (Catalog.BlockKind k : catalog.blocks) {
            add(out, skip, Catalog.mod(k.owner));
        }
        for (Catalog.ItemKind k : catalog.items) {
            add(out, skip, Catalog.mod(k.owner));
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
        return n;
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

    void build(Lot lot) {
        int per = (lot.width - 2) / 2;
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
        int v = 3;
        int variants = 0;
        for (Catalog.BlockKind k : blocks) {
            List<Integer> values = variants(k);
            site.sign(lot.x(0), lot.y(1), lot.z(v), lot.signToStreet(), "id " + k.id, k.key,
                    values.size() + (hasItem(k) ? " by item" : " metas"));
            for (int i = 0; i < values.size(); i++) {
                if (i > 0 && i % per == 0) {
                    v += 2;
                }
                if (cell(lot, k, values.get(i), 2 + 2 * (i % per), v)) {
                    variants++;
                }
            }
            v += 2;
        }
        lot.facts.put("block_ids", blocks.size());
        lot.facts.put("variants_placed", variants);
        v = new Pens(site, catalog, skipped()).itemsAndPens(lot, v, per);
        lot.depth = v + 1;
        fence(lot);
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
     * entity there). True when that left the block at the spot.
     */
    private boolean placedByItem(Catalog.BlockKind k, int meta, int x, int y, int z) {
        if (site.use(x, y, z, k.id, meta, 0F, "item-place " + k.id + ":" + meta) && site.world.getBlock(x, y, z) == k.id) {
            return true;
        }
        site.clear(x, y, z);
        return false;
    }

    /** Whether a block is placed through its own item: it has one, and is neither liquid nor fire. */
    private static boolean hasItem(Catalog.BlockKind k) {
        return !k.material.equals("liquid") && !k.material.equals("fire") && k.id < net.minecraft.item.Item.BY_ID.length
                && net.minecraft.item.Item.BY_ID[k.id] != null;
    }

    /**
     * The values to show: the item's distinct damage values when the block has an item (states the
     * game can make), else the block's distinct metadata values.
     */
    private static List<Integer> variants(Catalog.BlockKind k) {
        return hasItem(k) ? Survey.damages(net.minecraft.item.Item.BY_ID[k.id]) : k.metas;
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

    private void fence(Lot lot) {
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
