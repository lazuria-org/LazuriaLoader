package lazuria.tests.accept.guest.together;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;
import java.util.zip.InflaterInputStream;
import lazuria.multiplayer.game.server.Host;
import net.minecraft.entity.ItemEntity;
import net.minecraft.inventory.menu.InventoryMenu;
import net.minecraft.inventory.slot.InventorySlot;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtList;

/**
 * What a guest can lose when its host is killed ({@code guests125 --play=killed}): a guest puts a marked stack into a
 * chest, takes it out, drops it or picks it up, and from then on the files are read at each tick, as a kill at that tick
 * would leave them. Told is for how many ticks they had the stack nowhere, twice, or still where it was; once in a quiet
 * world and once as blocks change in a hundred chunks. It measures: nothing in it can fail but an act that did not happen.
 */
final class KilledPlay extends Script {
    private static final int TIMES = 12;
    private static final int LONGEST = 1400;
    private static final String MARK = "LazuriaTest";
    private static final String[] WHAT = {"nowhere", "twice", "as before"};
    private final Mate a;
    private final Random random = new Random(7);
    private final Map<String, int[]> most = new TreeMap<>();
    private final Map<String, int[]> sum = new TreeMap<>();
    private boolean busy;
    private int mark;
    private int changes;
    private final long[] written = new long[100];
    private final long[] since = new long[100];
    /** The longest wait of a changed chunk: quiet, quiet with a machine, busy, busy with a machine. */
    private final int[] longest = new int[4];

    KilledPlay(Host host, List<Mate> mates) {
        super(host, mates);
        a = mates.get(0);
        then(this::floor);
        join(a, 0.5, -1.5);
        then(this::floor);
        rest(700);
        for (boolean many : new boolean[] {false, true}) {
            then(() -> {
                busy = many;
                machines();
            });
            for (int i = 0; i < TIMES; i++) {
                then(() -> {
                    world.setBlock(0, Y, 0, 54, 0);
                    stand(a, 0.5, -1.5);
                    java.util.Arrays.fill(a.player().inventory.items, null);
                    ItemStack stack = new ItemStack(264, 1, 0);
                    NbtCompound data = new NbtCompound();
                    stack.writeNbt(data);
                    NbtCompound tag = new NbtCompound();
                    tag.putInt(MARK, ++mark);
                    data.putCompound("tag", tag);
                    stack.readNbt(data);
                    a.player().inventory.items[0] = stack;
                });
                settle(true);
                act("1 put into a chest", () -> chest(true), false);
                act("2 taken out of it", () -> chest(false), true);
                act("3 dropped", () -> {
                    a.act("select 0");
                    a.act("aim 0.5 " + (Y + 0.5) + " -7.5");
                    a.act("drop");
                }, false);
                act("4 picked up", () -> {
                    for (Object each : host.world.entities) {
                        if (each instanceof ItemEntity && marked(((ItemEntity) each).item)) {
                            stand(a, ((ItemEntity) each).x, ((ItemEntity) each).z);
                        }
                    }
                }, true);
            }
        }
        then(() -> System.out.println("PLAY ok a changed chunk waited, in ticks at most: quiet " + longest[0] + ", with a machine "
                + longest[1] + "; busy " + longest[2] + ", with a machine " + longest[3]));
        then(() -> most.forEach((what, n) -> {
            StringBuilder out = new StringBuilder(what + ", " + TIMES + " times, on disk:");
            for (int kind = 0; kind < 3; kind++) {
                out.append(' ').append(WHAT[kind]).append(" for ").append(n[kind]).append(" ticks at most, ")
                        .append(sum.get(what)[kind] / TIMES).append(" on average").append(kind < 2 ? ";" : "");
            }
            ok(out.toString());
        }));
    }

    /** Opens the chest and moves the stack in or out of it. */
    private void chest(boolean in) {
        a.act("select 8");
        a.act("use 0 " + Y + " 0 1");
        rest(4);
        then(() -> {
            InventoryMenu menu = a.player().menu;
            for (int slot = 0; slot < menu.slots.size(); slot++) {
                ItemStack stack = ((InventorySlot) menu.slots.get(slot)).getItem();
                if (stack != null && marked(stack)) {
                    a.act("click " + slot + " 0 true");
                    return;
                }
            }
            fail("the stack is not in the open chest's menu");
        });
        rest(3);
        then(() -> a.act("close"));
    }

    private void act(String name, Act act, boolean held) {
        rest(random.nextInt(80)); // at any time between two saves
        then(act);
        boolean[] moved = {false};
        until(60, () -> {
            moved[0] = held() == held;
            return moved[0];
        }, () -> fail(name + ": it did not happen"));
        int[] ticks = new int[4];
        until(LONGEST, () -> {
            load();
            boolean file = file();
            boolean ground = world();
            ticks[!file && !ground ? 0 : file && ground ? 1 : file == held ? 3 : 2]++;
            return ticks[3] > 0 && ticks[3] % 45 == 0; // it stays so past the next save
        }, () -> fail(name + ": the files never agreed in " + LONGEST + " ticks"));
        then(() -> {
            String what = (busy ? "busy, " : "quiet, ") + name;
            for (int kind = 0; kind < 3; kind++) {
                most.computeIfAbsent(what, k -> new int[3])[kind] = Math.max(most.get(what)[kind], ticks[kind]);
                sum.computeIfAbsent(what, k -> new int[3])[kind] += ticks[kind];
            }
            System.out.println("PLAY note " + what + " " + mark + ": nowhere " + ticks[0] + ", twice " + ticks[1] + ", as before "
                    + ticks[2]);
        });
        settle(held);
    }

    /** Until both files have it as it is. */
    private void settle(boolean held) {
        until(LONGEST, () -> {
            load();
            return file() == held && world() != held;
        }, () -> fail("the files never had it"));
    }

    /** Blocks change in a hundred chunks, five a tick: more than a save writes at once. */
    private void load() {
        for (int i = 0; busy && i < 5; i++) {
            changes++;
            int chunk = changes % 100;
            host.world.setBlock((chunk % 10 - 5) * 16 + 8, 126, (chunk / 10 - 5) * 16 + 8, changes / 100 % 2 == 0 ? 1 : 4);
        }
    }

    /** How long each of the hundred chunks has a change that is not written: ten of them with a furnace that burns. */
    @Override
    void everyTick() {
        if (mark == 0) {
            return; // the world is not laid out yet
        }
        long now = host.world.getTime();
        for (int chunk = 0; chunk < 100; chunk++) {
            net.minecraft.world.chunk.WorldChunk at = host.world.getChunkAt(chunk % 10 - 5, chunk / 10 - 5);
            if (written[chunk] != at.lastSaveTime || !at.dirty) {
                written[chunk] = at.lastSaveTime;
                since[chunk] = now;
            }
            int waited = (int) (now - since[chunk]);
            int kind = (busy ? 2 : 0) + (chunk % 10 == 3 ? 1 : 0);
            longest[kind] = Math.max(longest[kind], waited);
        }
    }

    /** A furnace with fuel and iron in every tenth chunk: a machine that changes at every tick. */
    private void machines() {
        for (int row = 0; row < 10; row++) {
            int x = (3 - 5) * 16 + 4;
            int z = (row - 5) * 16 + 4;
            world.setBlock(x, 125, z, 1, 0);
            world.setBlock(x, 126, z, 61, 0);
            net.minecraft.inventory.Inventory furnace = (net.minecraft.inventory.Inventory) host.world.getBlockEntity(x, 126, z);
            furnace.setItem(0, new ItemStack(15, 64, 0));
            furnace.setItem(1, new ItemStack(327, 1, 0));
        }
    }

    private boolean held() {
        for (ItemStack stack : a.player().inventory.items) {
            if (stack != null && marked(stack)) {
                return true;
            }
        }
        return false;
    }

    private boolean marked(ItemStack stack) {
        NbtCompound data = new NbtCompound();
        stack.writeNbt(data);
        return is(data);
    }

    private boolean is(NbtCompound stack) {
        return stack.contains("tag") && stack.getCompound("tag").getInt(MARK) == mark;
    }

    private File saved(String name) {
        return new File(host.settings.gameDir.toFile(), "saves/world/" + name);
    }

    /** Whether the guest's file has it. */
    private boolean file() throws IOException {
        try (InputStream in = new FileInputStream(saved("players/" + a.name + ".dat"))) {
            return has(NbtIo.readCompressed(in));
        } catch (java.io.FileNotFoundException none) {
            return false;
        }
    }

    /** Whether a chunk about the floor has it, in a block or on the ground. */
    private boolean world() throws IOException {
        for (int x = -1; x <= 0; x++) {
            for (int z = -1; z <= 0; z++) {
                File region = saved("region/r." + (x >> 5) + "." + (z >> 5) + ".mcr");
                if (region.isFile() && has(chunk(region, x & 31, z & 31))) {
                    return true;
                }
            }
        }
        return false;
    }

    private static NbtCompound chunk(File region, int x, int z) throws IOException {
        try (RandomAccessFile in = new RandomAccessFile(region, "r")) {
            in.seek((x + z * 32) * 4L);
            int at = in.readInt() >>> 8;
            if (at == 0) {
                return new NbtCompound();
            }
            in.seek(at * 4096L);
            byte[] data = new byte[in.readInt() - 1];
            in.readByte(); // 2: deflated, as Beta writes every chunk
            in.readFully(data);
            return NbtIo.read(new java.io.DataInputStream(new InflaterInputStream(new ByteArrayInputStream(data))));
        }
    }

    private boolean has(NbtElement data) {
        if (data instanceof NbtList) {
            for (int i = 0; i < ((NbtList) data).size(); i++) {
                if (has(((NbtList) data).get(i))) {
                    return true;
                }
            }
        } else if (data instanceof NbtCompound) {
            if (is((NbtCompound) data)) {
                return true;
            }
            for (Object each : ((NbtCompound) data).getValues()) {
                if (has((NbtElement) each)) {
                    return true;
                }
            }
        }
        return false;
    }
}
