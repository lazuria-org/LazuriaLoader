package lazuria.tests.accept.guest.together;

import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import lazuria.multiplayer.game.server.Host;
import lazuria.tests.accept.guest.PackPlay;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.inventory.Inventory;
import net.minecraft.inventory.menu.CraftingTableMenu;
import net.minecraft.inventory.menu.InventoryMenu;
import net.minecraft.inventory.slot.CraftingResultSlot;
import net.minecraft.inventory.slot.InventorySlot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtList;

/**
 * A guest's line is cut, many times each way: as it picks a stack up, with one on its cursor or in a crafting grid, in
 * a mod's machine, and as it dies. It comes back each time. The stacks are diamonds and what the cases give that is held
 * alone (a backpack, a bee, an electric tool), those with data of their own. Each is counted before, while the guest is
 * away (blocks, the ground, its saved file) and once it is back. At the end the host stops with everything open and is
 * started again ({@code accept.again}). Another guest stands far off, so the place stays loaded.
 */
final class LeavePlay extends Script {
    /** Twenty, or fewer in a pack: IC2 keeps every world its client was in, some 15 MB for each time a guest comes back. */
    private static final int TIMES = System.getenv("LEAVE_TIMES") == null ? 20 : Integer.parseInt(System.getenv("LEAVE_TIMES"));
    /** The kinds of stack with data that are asked for, by the name of their class. */
    private static final String[] KINDS = {"Backpack", "Princess", "ElectricTool"};
    private static final int DIAMOND = 264;
    private static final int MACHINES = 4;
    private static final String MARK = "LazuriaTest";
    private final Mate a;
    private final Mate b;
    private final List<int[]> alone = new ArrayList<>();
    private final Map<String, int[]> tally = new TreeMap<>();
    private final List<int[]> machines = new ArrayList<>();
    private Map<String, Long> before;
    private String key;
    private int marks;

    LeavePlay(Host host, List<Mate> mates) {
        super(host, mates);
        a = mates.get(0);
        b = mates.get(1);
        if (Boolean.getBoolean("accept.again")) {
            join(b, 7.5, 7.5);
            join(a, 0.5, -1.5);
            rest(40);
            then(this::startedAgain);
            return;
        }
        String spawn = System.getenv("LEAVE_SPAWN"); // the world's spawn, for guests that come in far from the floor
        if (spawn != null) {
            String[] at = spawn.split(",");
            host.world.setSpawnPoint(new net.minecraft.util.math.Vec3i(Integer.parseInt(at[0]), 70, Integer.parseInt(at[1])));
        }
        then(this::floor);
        join(b, 7.5, 7.5);
        join(a, 0.5, -1.5);
        then(this::floor);
        rest(40);
        for (String item : System.getProperty("accept.items").split(",")) {
            String[] f = item.split("[:*]");
            int id = f.length < 2 ? 0 : PackPlay.now(Integer.parseInt(f[0]));
            for (String kind : KINDS) {
                if (id < 256 || Item.BY_ID[id] == null || !Item.BY_ID[id].getClass().getName().contains(kind)
                        || alone.stream().anyMatch(one -> Item.BY_ID[one[0]].getClass().getName().contains(kind))) {
                    continue;
                }
                alone.add(new int[] {id, Integer.parseInt(f[1])});
                System.out.println("PLAY note with data: " + id + ":" + f[1] + " " + Item.BY_ID[id].getClass().getName());
            }
        }
        for (int[] each : blocks()) {
            machine(each);
        }
        then(this::ways);
    }

    /** A block of the cases that opens a mod's menu. */
    private void machine(int[] block) {
        then(() -> {
            if (machines.size() < MACHINES && block[0] != 54 && block[0] != 58) {
                clean(block[0], block[1]);
                then(() -> open());
                rest(6);
                then(() -> {
                    String menu = a.player().menu.getClass().getName();
                    if (a.player().menu != a.player().playerMenu && !menu.startsWith("net.minecraft.")
                            && machines.stream().noneMatch(one -> one[0] == block[0])) {
                        machines.add(block);
                        System.out.println("PLAY note machine " + block[0] + ":" + block[1] + " " + menu);
                    }
                    a.act("close");
                });
                rest(3);
            }
        });
    }

    private void ways() {
        int[] none = {0, 0};
        int[] chest = {54, 0};
        int[] bench = {58, 0};
        for (int i = 0; i < TIMES; i++) {
            pickup("01 as it picks up", 0, i);
            pickup("02 a tick after it picked up", 1, i);
            pickup("03 five ticks after it picked up", 5, i);
            held("04 on the cursor, its own inventory open", i, none, -1, 0);
            held("05 in its own crafting grid", i, none, 1, 0);
            held("06 on the cursor, a chest open", i, chest, -1, 0);
            held("07 in a workbench's grid", i, bench, 1, 0);
            held("08 on the cursor, a workbench open", i, bench, -1, 0);
            held("09 in a workbench's grid, its own client closing it", i, bench, 1, 'l');
            for (int[] machine : machines) {
                held("10 on the cursor, " + machine[0] + ":" + machine[1] + " open", i, machine, -1, 0);
            }
            held("11 dead the same tick, on the cursor", i, none, -1, 'd');
            held("12 dead the same tick, in a workbench's grid", i, bench, 1, 'd');
            held("13 dead a tick before, in its inventory", i, none, -2, 't');
            if (!machines.isEmpty()) {
                held("14 dead the same tick, on the cursor, a machine open", i, machines.get(0), -1, 'd');
            }
        }
        then(() -> tally.forEach((what, n) -> {
            String line = what + ": " + n[0] + " times, " + n[1] + " lost and " + n[2] + " doubled while away, " + n[3]
                    + " lost and " + n[4] + " doubled once back";
            if (n[0] == TIMES && n[1] + n[2] + n[3] + n[4] == 0) {
                ok(line);
            } else {
                fail(line);
            }
        }));
        stop();
    }

    private void clean(int id, int meta) {
        then(() -> {
            for (Object each : host.world.entities.toArray()) {
                if (each instanceof ItemEntity) {
                    ((Entity) each).remove();
                }
            }
            java.util.Arrays.fill(a.player().inventory.items, null);
            a.player().inventory.setCursorItem(null);
            for (int i = 1; i < 5; i++) { // a mod may give a guest its grid back (MangoTweaks)
                ((InventorySlot) a.player().playerMenu.slots.get(i)).setItem(null);
            }
            BlockEntity machine = host.world.getBlockEntity(0, Y, 0);
            for (int i = 0; machine instanceof Inventory && i < ((Inventory) machine).getSize(); i++) {
                ((Inventory) machine).setItem(i, null);
            }
            world.setBlock(0, Y, 0, 0, 0);
            if (id != 0) {
                world.setBlock(0, Y, 0, id, meta);
            }
            stand(a, 0.5, -1.5);
        });
        rest(12);
    }

    /** The trial's stack: diamonds, or one of those with data; none is ever made twice. */
    private ItemStack stack(int i) {
        int which = i % (alone.size() + 1);
        if (which == 0) {
            key = DIAMOND + "";
            return new ItemStack(DIAMOND, i + 1, 0);
        }
        return marked(alone.get(which - 1));
    }

    private ItemStack marked(int[] item) {
        ItemStack stack = new ItemStack(item[0], 1, item[1]);
        NbtCompound data = new NbtCompound();
        stack.writeNbt(data);
        NbtCompound tag = data.contains("tag") ? data.getCompound("tag") : new NbtCompound();
        tag.putInt(MARK, ++marks);
        tag.putInt("charge", 5000); // what IC2's tools keep there
        data.putCompound("tag", tag);
        stack.readNbt(data);
        key = key(stack);
        return stack;
    }

    private void pickup(String what, int later, int i) {
        clean(0, 0);
        then(() -> {
            ItemStack stack = stack(i);
            before = java.util.Collections.singletonMap(key, (long) stack.size);
            ItemEntity item = new ItemEntity(host.world, 0.5, Y + 0.3, -1.5, stack);
            item.velocityX = 0.0;
            item.velocityY = 0.0;
            item.velocityZ = 0.0;
            host.world.addEntity(item);
        });
        until(100, () -> inventory() != 0, () -> {
            fail(what + " " + i + ": it never picked the stack up, " + state());
            rest(5);
            then(() -> System.out.println("PLAY note 5 ticks later " + state()));
            until(600, () -> inventory() != 0, () -> System.out.println("PLAY note never in 600 ticks more " + state()));
            then(() -> System.out.println("PLAY note at last: it holds " + inventory() + ", " + state()));
        });
        for (int t = 0; t < later; t++) {
            rest(1);
        }
        leave(what, i, 0);
    }

    private void open() {
        a.act("select 8");
        a.act("use 0 " + Y + " 0 1");
    }

    /** {@code grid}: the slot it is laid in, -1 for the cursor, -2 to leave it in the inventory. */
    private void held(String what, int i, int[] block, int grid, int how) {
        clean(block[0], block[1]);
        then(() -> {
            ItemStack stack = stack(i);
            before = java.util.Collections.singletonMap(key, (long) stack.size);
            a.player().inventory.items[0] = stack;
        });
        rest(4);
        if (grid != -2) {
            then(() -> {
                if (block[0] == 0) {
                    a.act("own");
                } else {
                    open();
                }
            });
            rest(6);
            then(() -> {
                InventoryMenu menu = a.player().menu;
                if (block[0] != 0 && menu == a.player().playerMenu) {
                    fail(what + " " + i + ": the block did not open, " + state());
                    return;
                }
                for (int slot = 0; slot < menu.slots.size(); slot++) {
                    if (((InventorySlot) menu.slots.get(slot)).getItem() == a.player().inventory.items[0]
                            && a.player().inventory.items[0] != null) {
                        a.act("click " + slot + " 0 false");
                        break;
                    }
                }
            });
            rest(2);
            if (grid >= 0) {
                then(() -> a.act("click " + grid + " 0 false"));
                rest(2);
            }
            then(() -> {
                if (inventory() != 0) {
                    fail(what + " " + i + ": the stack still lies in its inventory");
                }
            });
        }
        if (how == 't') {
            then(() -> a.player().takeDamage(null, 1000));
            rest(1);
        }
        leave(what, i, how);
    }

    private void leave(String what, int i, int how) {
        then(() -> {
            Map<String, Long> there = everything(false);
            if (!there.equals(before)) {
                fail(what + " " + i + ": " + there + " before it leaves, not " + before);
            }
            if (how == 'd') {
                a.player().takeDamage(null, 1000);
            }
            if (how == 'l') {
                a.leave(); // its client closes what it has open as its world goes, as when the host stops
            } else {
                a.cut();
            }
        });
        until(200, a::gone, () -> fail(what + " " + i + ": the host never let it go"));
        rest(3);
        then(() -> note(what, i, 1, everything(true)));
        then(() -> a.ask("join"));
        until(2400, a::arrived, () -> {
            throw new IllegalStateException(a.name + " did not come back");
        });
        rest(20);
        then(() -> {
            if (a.player().health <= 0) {
                a.act("respawn");
            }
        });
        until(200, () -> a.player().health > 0, () -> fail(what + " " + i + ": it does not come back to life"));
        rest(10);
        then(() -> note(what, i, 3, everything(false)));
    }

    private void note(String what, int i, int at, Map<String, Long> now) {
        int[] n = tally.computeIfAbsent(what, k -> new int[5]);
        n[0] += at == 1 ? 1 : 0;
        if (!now.equals(before)) {
            long was = before.values().stream().mapToLong(Long::longValue).sum();
            long is = now.values().stream().mapToLong(Long::longValue).sum();
            n[is <= was ? at : at + 1]++;
            System.out.println("PLAY note " + what + " " + i + ": " + before + " before, " + now + (at == 1 ? " while away"
                    : " once back"));
        }
    }

    /**
     * One guest at a workbench and the other in its own inventory, each with a filled grid and a stack on its cursor: the
     * host stops so.
     */
    private void stop() {
        clean(58, 0);
        then(() -> {
            for (int slot = 0; slot < 5; slot++) {
                a.player().inventory.items[slot] = slot == 0 || alone.isEmpty() ? new ItemStack(DIAMOND, 7 + slot, 0)
                        : marked(alone.get(slot % alone.size()));
                b.player().inventory.items[slot] = slot == 1 || alone.isEmpty() ? new ItemStack(DIAMOND, 20 + slot, 0)
                        : marked(alone.get(slot % alone.size()));
            }
            ItemEntity item = new ItemEntity(host.world, -5.5, Y + 0.3, -5.5, new ItemStack(DIAMOND, 9, 0));
            host.world.addEntity(item);
        });
        rest(6);
        then(() -> {
            open();
            b.act("own");
        });
        rest(6);
        then(() -> {
            a.act("click 37 0 false");
            b.act("click 36 0 false");
        });
        rest(3);
        then(() -> {
            a.act("click 1 0 false");
            b.act("click 1 0 false");
        });
        rest(3);
        then(() -> {
            a.act("click 38 0 false");
            b.act("click 38 0 false");
        });
        rest(3);
        then(() -> {
            List<String> kept = new ArrayList<>();
            everything(false).forEach((what, n) -> kept.add(what + " " + n));
            Files.write(kept(), kept, StandardCharsets.UTF_8);
            System.out.println("PLAY note the host stops with " + a.player().menu.getClass().getSimpleName() + " open, "
                    + text(a) + " and " + text(b) + " on the cursors: " + kept);
        });
    }

    private static String text(Mate mate) {
        return HostedGame.text(HostedGame.triple(mate.player().inventory.getCursorItem()));
    }

    private static Path kept() {
        return Paths.get(System.getProperty("accept.kept"));
    }

    private void startedAgain() throws IOException {
        Map<String, Long> was = new TreeMap<>();
        for (String line : Files.readAllLines(kept(), StandardCharsets.UTF_8)) {
            String[] f = line.split(" ");
            was.put(f[0], Long.parseLong(f[1]));
        }
        Map<String, Long> now = everything(false);
        if (now.equals(was)) {
            ok("the host stopped with all open and started again: " + was.size() + " kinds of stack, none lost or doubled");
        } else {
            fail("the host stopped with all open and started again: " + was + " before, " + now + " now");
        }
    }

    /** Every diamond and marked stack: on the ground, in the block on the floor, with the guests or in the first's file. */
    private Map<String, Long> everything(boolean away) throws IOException {
        Map<String, Long> out = new TreeMap<>();
        for (Object each : host.world.entities) {
            if (each instanceof ItemEntity && !((ItemEntity) each).removed) {
                add(out, ((ItemEntity) each).item);
            }
        }
        BlockEntity block = host.world.getBlockEntity(0, Y, 0);
        for (int i = 0; block instanceof Inventory && i < ((Inventory) block).getSize(); i++) {
            add(out, ((Inventory) block).getItem(i));
        }
        for (Mate mate : away ? java.util.Arrays.asList(b) : java.util.Arrays.asList(a, b)) {
            for (ItemStack[] part : new ItemStack[][] {mate.player().inventory.items, mate.player().inventory.armor}) {
                for (ItemStack stack : part) {
                    add(out, stack);
                }
            }
            add(out, mate.player().inventory.getCursorItem());
            grid(out, mate, mate.player().playerMenu);
            if (mate.player().menu instanceof CraftingTableMenu) {
                grid(out, mate, mate.player().menu);
            }
        }
        if (away) {
            saved(out);
        }
        return out;
    }

    private static void grid(Map<String, Long> out, Mate mate, InventoryMenu menu) {
        int slots = menu instanceof CraftingTableMenu ? 10 : 5; // the result, then the grid
        for (int i = 1; i < slots; i++) {
            InventorySlot slot = (InventorySlot) menu.slots.get(i);
            if (!(slot instanceof CraftingResultSlot)) {
                add(out, slot.getItem());
            }
        }
    }

    private static void add(Map<String, Long> out, ItemStack stack) {
        String key = stack == null ? null : key(stack);
        if (key != null) {
            out.merge(key, (long) stack.size, Long::sum);
        }
    }

    /** Diamonds by their number, a marked stack by its number and mark; any other is none of ours. */
    private static String key(ItemStack stack) {
        NbtCompound data = new NbtCompound();
        stack.writeNbt(data);
        if (data.contains("tag") && data.getCompound("tag").contains(MARK)) {
            return stack.id + "#" + data.getCompound("tag").getInt(MARK) + (data.getCompound("tag").getInt("charge") == 5000
                    ? "" : "-other-charge");
        }
        return stack.id == DIAMOND ? DIAMOND + "" : null;
    }

    /** Every stack somewhere in the data. */
    private static void kept(Map<String, Long> out, net.minecraft.nbt.NbtElement data) {
        if (data instanceof NbtList) {
            for (int i = 0; i < ((NbtList) data).size(); i++) {
                kept(out, ((NbtList) data).get(i));
            }
        } else if (data instanceof NbtCompound) {
            NbtCompound compound = (NbtCompound) data;
            if (compound.contains("id") && compound.contains("Count")) {
                add(out, new ItemStack(compound));
                return;
            }
            for (Object each : compound.getValues()) {
                kept(out, (net.minecraft.nbt.NbtElement) each);
            }
        }
    }

    private long inventory() {
        long n = 0;
        for (ItemStack stack : a.player().inventory.items) {
            n += stack != null && key(stack) != null ? stack.size : 0;
        }
        return n;
    }

    /** Where the host has the guest and the ground's stacks, whether the world ticks it, and what its client says. */
    private String state() {
        lazuria.multiplayer.game.guest.GuestPlayer p = a.player();
        StringBuilder out = new StringBuilder("the host has it at ").append(p.x).append(',').append(p.y).append(',')
                .append(p.z).append(" health ").append(p.health).append(", ticks ").append(p.ticks).append(", waits for its echo ")
                .append(pending(p.guest)).append(", in the world's lists ").append(p.world.players.contains(p)).append(' ')
                .append(p.world.entities.contains(p)).append(", around it loaded ").append(p.world.isAreaLoaded((int) p.x - 32,
                        0, (int) p.z - 32, (int) p.x + 32, 127, (int) p.z + 32)).append(", chunk told ").append(p.inChunk)
                .append(' ').append(p.chunkX).append(',').append(p.chunkZ).append(" listed in");
        for (int cx = -2; cx <= 2; cx++) {
            for (int cz = -2; cz <= 2; cz++) {
                for (List<?> section : p.world.getChunkAt(cx, cz).entities) {
                    out.append(section.contains(p) ? " " + cx + "," + cz : "");
                }
            }
        }
        for (Object each : host.world.entities) {
            if (each instanceof ItemEntity) {
                ItemEntity item = (ItemEntity) each;
                out.append("; item ").append(item.item.id).append(" at ").append(item.x).append(',').append(item.y).append(',')
                        .append(item.z).append(" ticks ").append(item.ticks);
            }
        }
        return out.append("; its client: ").append(a.act("where")).append(", under it ").append(a.act("stands 0 "
                + (Y - 1) + " 0")).toString();
    }

    private static Object pending(lazuria.multiplayer.game.guest.Guest guest) {
        try {
            java.lang.reflect.Field field = guest.getClass().getDeclaredField("placement");
            field.setAccessible(true);
            return ((lazuria.multiplayer.rules.Placement) field.get(guest)).pending();
        } catch (ReflectiveOperationException error) {
            return error;
        }
    }

    /** The stacks in the first guest's saved file, and in those mods keep for it ({@code player-mods}). */
    private void saved(Map<String, Long> out) {
        try {
            java.lang.reflect.Field held = Host.class.getDeclaredField("files");
            held.setAccessible(true);
            Object files = held.get(host);
            Method load = files.getClass().getDeclaredMethod("load", String.class);
            load.setAccessible(true);
            NbtList items = ((NbtCompound) load.invoke(files, a.name)).getList("Inventory");
            for (int i = 0; i < items.size(); i++) {
                add(out, new ItemStack((NbtCompound) items.get(i)));
            }
            java.io.File[] own = new java.io.File(host.settings.gameDir.toFile(), "saves/world/player-mods/" + a.name)
                    .listFiles();
            for (java.io.File file : own == null ? new java.io.File[0] : own) {
                try (java.io.InputStream in = new java.io.FileInputStream(file)) {
                    kept(out, net.minecraft.nbt.NbtIo.readCompressed(in));
                } catch (IOException | RuntimeException notNbt) {
                    System.out.println("PLAY note not read: " + file.getName() + ", " + notNbt);
                }
            }
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException(error);
        }
    }
}
