package lazuli.loader.tool.worldkit.game;

import java.io.IOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import lazuli.loader.tool.worldkit.Node;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

/**
 * The observation channel of a built world: every {@code every} ticks, one row per lot of
 * {@code lots.json}: block entities inside its bounds (or a fixture's {@code boundary}), the items they
 * hold plus items lying there, by {@code id:meta}, the entities there (players apart), and the tick
 * rate since the last row. Successive rows of a lot show item conservation: totals change only by
 * what players carried in or out.
 */
final class Watch {
    private final List<String> names = new ArrayList<>();
    private final List<int[]> boxes = new ArrayList<>();
    private final Writer out;
    private final int every;
    private long ticks;
    private long wall = System.currentTimeMillis();

    Watch(Path lots, Path file, int every) throws IOException {
        for (Node lot : Node.read(lots).list("lots")) {
            names.add(lot.str("name", "?").replace('\t', ' '));
            int[] box = lot.get("facts").ints("boundary");
            boxes.add(box != null ? box : lot.ints("bounds"));
        }
        this.every = every;
        out = Files.newBufferedWriter(file, StandardCharsets.UTF_8, StandardOpenOption.CREATE,
                StandardOpenOption.APPEND);
        out.write("tick\ttime\twall_ms\ttps\tlot\tblock_entities\titems\tentities\tplayers\tdetail\n");
        out.flush();
    }

    void tick(World world) throws IOException {
        if (++ticks % every != 0) {
            return;
        }
        long now = System.currentTimeMillis();
        double tps = every * 1000.0 / Math.max(1, now - wall);
        wall = now;
        int n = boxes.size();
        int[] blockEntities = new int[n];
        int[] entities = new int[n];
        int[] players = new int[n];
        List<Map<String, Integer>> items = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            items.add(new TreeMap<>());
        }
        for (Object o : new ArrayList<Object>(world.blockEntities)) {
            BlockEntity be = (BlockEntity) o;
            int i = find(be.x, be.y, be.z);
            if (i < 0 || be.isRemoved()) {
                continue;
            }
            blockEntities[i]++;
            if (be instanceof Inventory) {
                Inventory inv = (Inventory) be;
                for (int s = 0; s < inv.getSize(); s++) {
                    add(items.get(i), inv.getItem(s));
                }
            }
        }
        for (Object o : new ArrayList<Object>(world.entities)) {
            Entity e = (Entity) o;
            int i = find((int) Math.floor(e.x), (int) Math.floor(e.y), (int) Math.floor(e.z));
            if (i < 0 || e.removed) {
                continue;
            }
            if (e instanceof PlayerEntity) {
                players[i]++;
            } else if (e instanceof ItemEntity) {
                add(items.get(i), ((ItemEntity) e).item);
            } else {
                entities[i]++;
            }
        }
        StringBuilder rows = new StringBuilder();
        for (int i = 0; i < n; i++) {
            int total = 0;
            StringBuilder detail = new StringBuilder();
            for (Map.Entry<String, Integer> e : items.get(i).entrySet()) {
                total += e.getValue();
                detail.append(e.getKey()).append('=').append(e.getValue()).append(' ');
            }
            rows.append(ticks).append('\t').append(world.getTime()).append('\t').append(now).append('\t')
                    .append(String.format("%.2f", tps)).append('\t').append(names.get(i)).append('\t')
                    .append(blockEntities[i]).append('\t').append(total).append('\t').append(entities[i]).append('\t')
                    .append(players[i]).append('\t').append(detail.toString().trim()).append('\n');
        }
        out.write(rows.toString());
        out.flush();
    }

    private int find(int x, int y, int z) {
        for (int i = 0; i < boxes.size(); i++) {
            int[] b = boxes.get(i);
            if (x >= b[0] && y >= b[1] && z >= b[2] && x <= b[3] && y <= b[4] && z <= b[5]) {
                return i;
            }
        }
        return -1;
    }

    private static void add(Map<String, Integer> items, ItemStack s) {
        if (s != null && s.size > 0) {
            items.merge(s.id + ":" + s.getMetadata(), s.size, Integer::sum);
        }
    }
}
