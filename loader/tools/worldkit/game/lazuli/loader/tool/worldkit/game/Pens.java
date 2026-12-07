package lazuli.loader.tool.worldkit.game;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.block.Block;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.Item;

/**
 * The back of a museum plot: the archive's items that place a block when used on the floor (kept only
 * when what they placed is neither liquid nor fire; anything else is undone), then a glass pen per
 * entity with a glowstone roof, which keeps sunlight off and mobs from spawning inside. An entity its
 * mod only draws through ({@link Site#standIn}) gets no pen. Also fills containers with the archive's own items.
 */
final class Pens {
    private final Site site;
    private final Catalog catalog;
    private final List<String> skip;

    Pens(Site site, Catalog catalog, List<String> skip) {
        this.site = site;
        this.catalog = catalog;
        this.skip = skip;
    }

    int itemsAndPens(Lot lot, int v, int per) {
        site.sign(lot.x(0), lot.y(1), lot.z(v), lot.signToStreet(), "placed by", "item use");
        int placed = 0;
        int i = 0;
        for (Catalog.ItemKind k : catalog.items) {
            if (k.ofBlock || !Catalog.mod(k.owner).equals(lot.mod)) {
                continue;
            }
            for (int damage : k.damages) {
                int u = 2 + 2 * (i % per);
                if (tryUse(lot, k, damage, u, v)) {
                    placed++;
                    i++;
                    if (i % per == 0) {
                        v += 2;
                    }
                }
            }
        }
        lot.facts.put("items_placing", placed);
        v += i % per == 0 ? 1 : 3;
        int pens = 0;
        int u = 0;
        for (Catalog.EntityKind k : catalog.entities) {
            if (!Catalog.mod(k.owner).equals(lot.mod)) {
                continue;
            }
            if (skip.contains(k.key)) {
                lot.failures.add("entity " + k.key + " skipped by the layout");
                continue;
            }
            if (Site.standIn(k.type)) {
                lot.failures.add("entity " + k.key + " skipped: drawn at the camera, not where it stands");
                continue;
            }
            if (u + 5 > lot.width) {
                u = 0;
                v += 6;
            }
            pen(lot, u, v);
            String status = site.spawn(k.key, lot.x(u + 2) + 0.5, lot.y(1), lot.z(v + 2) + 0.5, lot.yaw(180F));
            Map<String, Object> e = new LinkedHashMap<>();
            e.put("key", k.key);
            e.put("living", k.living);
            e.put("pos", new int[] {lot.x(u + 2), lot.y(1), lot.z(v + 2)});
            e.put("status", status);
            lot.entities.add(e);
            pens++;
            u += 6;
        }
        lot.facts.put("pens", pens);
        return pens == 0 ? v : v + 5;
    }

    private boolean tryUse(Lot lot, Catalog.ItemKind k, int damage, int u, int v) {
        int x = lot.x(u);
        int y = lot.y(1);
        int z = lot.z(v);
        List<int[]> before = snapshot(x, y, z);
        if (!site.use(x, y, z, k.id, damage, lot.yaw(0F), "item " + k.id + ":" + damage)
                || !site.blockEntitySaves(x, y, z, "item " + k.id + ":" + damage)) {
            restore(before);
            return false;
        }
        int id = site.world.getBlock(x, y, z);
        Block block = id > 0 && id < Block.BY_ID.length ? Block.BY_ID[id] : null;
        if (block == null || block.material.isLiquid() || Survey.material(block).equals("fire")) {
            restore(before);
            return false;
        }
        return true;
    }

    /** The blocks around a spot: a 3x3 floor and the 3x2 above it. */
    private List<int[]> snapshot(int x, int y, int z) {
        List<int[]> out = new ArrayList<>();
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                for (int dy = -1; dy <= 1; dy++) {
                    out.add(new int[] {x + dx, y + dy, z + dz, site.world.getBlock(x + dx, y + dy, z + dz),
                        site.world.getBlockMetadata(x + dx, y + dy, z + dz)});
                }
            }
        }
        return out;
    }

    private void restore(List<int[]> blocks) {
        for (int[] b : blocks) {
            if (site.world.getBlock(b[0], b[1], b[2]) != b[3] || site.world.getBlockMetadata(b[0], b[1], b[2]) != b[4]) {
                site.set(b[0], b[1], b[2], b[3], b[4], true, "restore");
            }
        }
    }

    private void pen(Lot lot, int u, int v) {
        for (int a = 0; a < 5; a++) {
            for (int b = 0; b < 5; b++) {
                boolean wall = a == 0 || b == 0 || a == 4 || b == 4;
                for (int y = 1; y <= 3; y++) {
                    site.set(lot.x(u + a), lot.y(y), lot.z(v + b), wall ? Site.GLASS : Site.AIR, 0, true, "pen");
                }
                site.set(lot.x(u + a), lot.y(4), lot.z(v + b), Site.GLOWSTONE, 0, true, "pen roof");
            }
        }
    }

    /** Fills the first slots of a container with the archive's items, cycling through them. */
    void fill(Lot lot, int x, int y, int z, int slots, int count) {
        BlockEntity be = site.world.getBlockEntity(x, y, z);
        if (!(be instanceof Inventory)) {
            return;
        }
        List<int[]> samples = new ArrayList<>();
        for (Catalog.ItemKind k : catalog.items) {
            if (Catalog.mod(k.owner).equals(lot.mod) && !k.ofBlock) {
                samples.add(new int[] {k.id, k.damages.get(0)});
            }
        }
        if (samples.isEmpty()) {
            samples.add(new int[] {4, 0});
        }
        int size = Math.min(slots, ((Inventory) be).getSize());
        int put = 0;
        for (int slot = 0; slot < size; slot++) {
            int[] s = samples.get(Math.floorMod(x + z + slot, samples.size()));
            if (s[0] < Item.BY_ID.length && Item.BY_ID[s[0]] != null) {
                put += site.put(x, y, z, slot, s[0], s[1], count);
            }
        }
        lot.facts.merge("stacks_filled", put, (a, b) -> (Integer) a + (Integer) b);
    }
}
