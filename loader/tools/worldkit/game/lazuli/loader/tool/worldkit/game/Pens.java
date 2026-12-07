package lazuli.loader.tool.worldkit.game;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.block.Block;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.ChestBlockEntity;
import net.minecraft.block.entity.MobSpawnerBlockEntity;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.Item;

/**
 * The back of a museum plot: the archive's items that place a block when used on the floor (kept only
 * when what they placed is neither liquid nor fire; anything else is undone), then a glass pen per
 * entity with a glowstone roof, which keeps sunlight off and mobs from spawning inside, and a spawner
 * cage per mob. An entity its mod only draws through ({@link Site#standIn}) gets no pen; it is listed
 * in the lot's {@code stand_ins} for the board. Also fills storage ({@link #storage}) with the archive's own items.
 */
final class Pens {
    private static final int SPAWNER = 52;
    /** Ticks a non-living entity is watched for: it must neither go nor move off on its own. */
    private static final int PROBE_STILL = 60;
    /** Ticks a mob is watched for: it must not lose health in its pen (else it gets water, once). */
    private static final int LIVE_TICKS = 100;
    private static final int WATER = 9;
    private final Site site;
    private final Catalog catalog;
    private final List<String> skip;

    Pens(Site site, Catalog catalog, List<String> skip) {
        this.site = site;
        this.catalog = catalog;
        this.skip = skip;
    }

    /** The archive's items that place something when used on the floor, from row {@code v}; the next free row. */
    int itemUse(Lot lot, int v, int per) {
        int first = v;
        int placed = 0;
        int i = 0;
        for (Catalog.ItemKind k : catalog.items) {
            if (k.ofBlock || Attribution.gameItem(k.id) || !Catalog.mod(k.owner).equals(lot.mod)) {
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
        if (placed == 0) {
            return v;
        }
        site.sign(lot.x(0), lot.y(1), lot.z(first), lot.signToStreet(), "placed by", "item use");
        return v + (i % per == 0 ? 1 : 3);
    }

    /**
     * A glass pen with a glowstone roof per entity of the archive, from row {@code v}; the next free row.
     * An entity that does not stay (it throws, or is gone or moved off on its own after its probe
     * ticks: a projectile) has its pen taken down. A mob that loses health in its first ticks (a fish on
     * dry land) gets its pen filled with water and is made again; when it still does (a mob too tall
     * for the pen), the water goes and it is made once more on land. A living one also gets a mob spawner cage behind it,
     * which shows the mob for as long as the block stays (a mob despawns, b1.7.3 has no way to keep one)
     * and only counts down to spawning while a player is within 16 blocks ({@code cage_delay} ticks
     * of that, default 32767, the most a saved spawner keeps).
     */
    int pens(Lot lot, int v, int cageDelay) {
        int pens = 0;
        int cages = 0;
        int u = 0;
        boolean any = false;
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
                lot.standIns.add(k.key);
                continue;
            }
            if (u + 5 > lot.width) {
                u = 0;
                v += 6;
            }
            pen(lot, u, v, false);
            double[] at = {lot.x(u + 2) + 0.5, lot.y(1), lot.z(v + 2) + 0.5};
            String status = site.spawn(k.key, at[0], at[1], at[2], lot.yaw(180F), k.living ? 0 : PROBE_STILL);
            String water = "no";
            if (status.equals("spawned") && k.living && !site.thrives(LIVE_TICKS)) {
                fill(lot, u, v, WATER);
                status = site.spawn(k.key, at[0], at[1], at[2], lot.yaw(180F), 0);
                water = "yes";
                if (status.equals("spawned") && !site.thrives(LIVE_TICKS)) {
                    fill(lot, u, v, Site.AIR);
                    status = site.spawn(k.key, at[0], at[1], at[2], lot.yaw(180F), 0);
                    water = "suffers either way";
                }
            }
            Map<String, Object> e = new LinkedHashMap<>();
            e.put("key", k.key);
            e.put("living", k.living);
            e.put("pos", new int[] {lot.x(u + 2), lot.y(1), lot.z(v + 2)});
            e.put("status", status);
            e.put("water", water);
            lot.entities.add(e);
            if (!status.equals("spawned")) {
                pen(lot, u, v, true);
                lot.failures.add("entity " + k.key + " " + status + "; pen taken down");
                continue;
            }
            any = true;
            if (k.living && cageDelay > 0 && cage(lot, k, u + 2, v + 3, cageDelay)) {
                e.put("cage", new int[] {lot.x(u + 2), lot.y(1), lot.z(v + 3)});
                cages++;
            }
            pens++;
            u += 6;
        }
        lot.facts.put("pens", pens);
        lot.facts.put("cages", cages);
        return any ? v + 5 : v;
    }

    /** A mob spawner of the entity's key, counting down from {@code delay}; true when it saves. */
    private boolean cage(Lot lot, Catalog.EntityKind k, int u, int v, int delay) {
        try {
            k.type.getConstructor(net.minecraft.world.World.class).newInstance((Object) null);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            lot.failures.add("cage " + k.key + ": the spawner's picture cannot make one (" + error + ")");
            return false;
        }
        int x = lot.x(u);
        int y = lot.y(1);
        int z = lot.z(v);
        if (!site.set(x, y, z, SPAWNER, 0, true, "cage " + k.key)) {
            return false;
        }
        BlockEntity be = site.world.getBlockEntity(x, y, z);
        if (!(be instanceof MobSpawnerBlockEntity)) {
            site.clear(x, y, z);
            return false;
        }
        ((MobSpawnerBlockEntity) be).setType(k.key);
        ((MobSpawnerBlockEntity) be).delay = delay;
        return site.blockEntitySaves(x, y, z, "cage " + k.key);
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

    /** Fills a pen's inside: water for a mob that cannot live on land, or air again. */
    private void fill(Lot lot, int u, int v, int id) {
        site.fill(lot.x(u + 1), lot.y(1), lot.z(v + 1), lot.x(u + 3), lot.y(3), lot.z(v + 3), id, 0);
    }

    /** A pen at {@code (u, v)}, or with {@code down} the same cells cleared. */
    private void pen(Lot lot, int u, int v, boolean down) {
        for (int a = 0; a < 5; a++) {
            for (int b = 0; b < 5; b++) {
                boolean wall = a == 0 || b == 0 || a == 4 || b == 4;
                for (int y = 1; y <= 3; y++) {
                    site.set(lot.x(u + a), lot.y(y), lot.z(v + b), wall && !down ? Site.GLASS : Site.AIR, 0, true, "pen");
                }
                site.set(lot.x(u + a), lot.y(4), lot.z(v + b), down ? Site.AIR : Site.GLOWSTONE, 0, true, "pen roof");
            }
        }
    }

    /** Fills the first slots of a storage container with the archive's items, cycling through them. */
    void fill(Lot lot, int x, int y, int z, int slots, int count) {
        BlockEntity be = site.world.getBlockEntity(x, y, z);
        if (!storage(be)) {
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

    /**
     * Whether a block entity is storage, which a museum may fill: a container of at least a chest's 27 slots
     * that does on its own tick no more than a chest does (it overrides none of the block entity's no-argument
     * methods a chest leaves alone). A machine's slots have roles (a generator's top slot charges, its bottom
     * one burns; an armor stand's hold armor), and a machine that ticks would work on whatever it was given.
     */
    static boolean storage(BlockEntity be) {
        if (!(be instanceof Inventory) || ((Inventory) be).getSize() < 27) {
            return false;
        }
        Set<String> chest = new HashSet<>();
        for (Method m : ChestBlockEntity.class.getDeclaredMethods()) {
            if (m.getParameterCount() == 0 && m.getReturnType() == void.class) {
                chest.add(m.getName());
            }
        }
        Set<String> own = new HashSet<>();
        for (Method m : BlockEntity.class.getDeclaredMethods()) {
            if (m.getParameterCount() == 0 && m.getReturnType() == void.class && !Modifier.isStatic(m.getModifiers())
                    && !Modifier.isPrivate(m.getModifiers()) && !chest.contains(m.getName())) {
                own.add(m.getName());
            }
        }
        for (Class<?> c = be.getClass(); c != BlockEntity.class && c != null; c = c.getSuperclass()) {
            for (Method m : c.getDeclaredMethods()) {
                if (m.getParameterCount() == 0 && m.getReturnType() == void.class && own.contains(m.getName())) {
                    return false;
                }
            }
        }
        return true;
    }
}
