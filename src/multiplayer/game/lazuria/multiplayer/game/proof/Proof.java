package lazuria.multiplayer.game.proof;

import java.io.IOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.zip.CRC32;
import lazuria.multiplayer.game.entities.EntityViews;
import lazuria.multiplayer.game.server.Host;
import lazuria.multiplayer.game.server.HostSettings;
import lazuria.multiplayer.game.server.Registry;
import lazuria.multiplayer.game.wire.SyncPacket;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.world.World;

/**
 * Proof hooks: the same scripted actions ({@code host.script}) run by the local player in single
 * player, by the host's player, or by a guest, and a trace ({@code host.trace}) every
 * {@code host.trace-every} ticks of the world as this client sees it: a hash of the blocks in
 * {@code host.trace-box}, each block entity's save data, players' inventories, other entities by
 * class and position ({@code P}, with rotation, motion and vitals in {@code Q}), each chunk a host sends a
 * guest ({@code K}), and on a host the item count: in the whole loaded world, and ({@code S}) for
 * the box alone, items held by players, in block entities and dropped there, plus blocks of the same
 * id in the box, which a placement or a break moves between items and blocks. Traces of the three modes compare line by line
 * where the content does not depend on who played. A test may bring a driver of its own ({@code host.driver}), run
 * at each tick's end.
 */
public final class Proof {
    private static HostSettings settings;
    private static ProofScript script;
    private static Runnable driver;
    private static Writer trace;
    private static int[] box;
    private static long ticks;

    private Proof() {
    }

    public static void start(HostSettings s, Minecraft mc) {
        settings = s;
        try {
            if (!s.script.isEmpty()) {
                script = new ProofScript(Files.readAllLines(Paths.get(s.script), StandardCharsets.UTF_8));
            }
            if (!s.trace.isEmpty()) {
                trace = Files.newBufferedWriter(Paths.get(s.trace), StandardCharsets.UTF_8, StandardOpenOption.CREATE,
                        StandardOpenOption.APPEND);
            }
            if (!s.driver.isEmpty()) {
                driver = (Runnable) Class.forName(s.driver, true, Thread.currentThread().getContextClassLoader())
                        .getConstructor().newInstance();
            }
        } catch (IOException | ReflectiveOperationException error) {
            throw new IllegalStateException("proof hooks: " + error, error);
        }
        if (!s.traceBox.isEmpty()) {
            String[] p = s.traceBox.split(",");
            box = new int[6];
            for (int i = 0; i < 6; i++) {
                box[i] = Integer.parseInt(p[i].trim());
            }
        }
    }

    /**
     * {@code host.ids}: the id tables the host sends its guests ({@link Registry}), written once as it starts, then
     * each block's and item's translation key ({@code block-key ID KEY}, {@code item-key ID KEY}): a block's item
     * answers its block's key, so a test finds the item that places a block.
     */
    public static void ids(String table) {
        if (settings == null || settings.ids.isEmpty()) {
            return;
        }
        StringBuilder out = new StringBuilder(table);
        for (int i = 0; i < net.minecraft.block.Block.BY_ID.length; i++) {
            if (net.minecraft.block.Block.BY_ID[i] != null) {
                out.append("block-key ").append(i).append(' ').append(net.minecraft.block.Block.BY_ID[i]
                        .getTranslationKey()).append('\n');
            }
        }
        for (int i = 0; i < net.minecraft.item.Item.BY_ID.length; i++) {
            if (net.minecraft.item.Item.BY_ID[i] != null) {
                out.append("item-key ").append(i).append(' ').append(net.minecraft.item.Item.BY_ID[i].getTranslationKey())
                        .append('\n');
            }
        }
        try {
            Files.write(Paths.get(settings.ids), out.toString().getBytes(StandardCharsets.UTF_8));
        } catch (IOException error) {
            throw new IllegalStateException("proof hooks: " + error, error);
        }
    }

    public static void tick(Minecraft mc) {
        if (driver != null) {
            driver.run();
        }
        if (mc.world == null || mc.player == null || (script == null && trace == null)) {
            return;
        }
        ticks++;
        if (script != null) {
            script.tick(mc, ticks);
        }
        if (trace != null && ticks % settings.traceEvery == 0) {
            write(mc.world, "tick " + ticks);
        }
    }

    /** Whether a scripted dig is under way: the game must not stop it for want of a held button. */
    public static boolean digging() {
        return script != null && script.digging();
    }

    /** One trace record, labelled. */
    static void write(World world, String label) {
        if (trace == null) {
            return;
        }
        List<String> lines = new ArrayList<>();
        lines.add("T " + label + " time " + world.getTime() + " wall " + System.currentTimeMillis());
        if (box != null) {
            lines.add("B " + blocks(world));
            Map<String, String> blockEntities = new TreeMap<>();
            for (Object o : new ArrayList<Object>(world.blockEntities)) {
                BlockEntity be = (BlockEntity) o;
                if (inside(be.x, be.y, be.z) && !be.isRemoved()) {
                    NbtCompound tag = new NbtCompound();
                    try {
                        be.writeNbt(tag);
                    } catch (RuntimeException error) {
                        tag.putString("unsaved", String.valueOf(error)); // the trace notes it; the host goes on
                    }
                    blockEntities.put(be.x + " " + be.y + " " + be.z, crc(SyncPacket.nbt(tag)));
                }
            }
            for (Map.Entry<String, String> e : blockEntities.entrySet()) {
                lines.add("E " + e.getKey() + " " + e.getValue());
            }
        }
        Map<String, String> entities = new TreeMap<>();
        for (Object o : new ArrayList<Object>(world.entities)) {
            Entity e = (Entity) o;
            if (e instanceof PlayerEntity) {
                PlayerEntity p = (PlayerEntity) e;
                lines.add("P " + p.name + " " + Math.round(p.x * 8) / 8.0 + " " + Math.round(EntityViews.feet(p) * 8)
                        / 8.0 + " " + Math.round(p.z * 8) / 8.0 + " " + inventory(p));
                lines.add("Q " + p.name + " " + vitals(p));
            } else if (box == null || inside((int) Math.floor(e.x), (int) Math.floor(e.y), (int) Math.floor(e.z))) {
                String key = e.getClass().getName() + " " + Math.round(e.x * 8) / 8.0 + " " + Math.round(e.y * 8) / 8.0
                        + " " + Math.round(e.z * 8) / 8.0;
                entities.merge(key, "1", (a, b) -> String.valueOf(Integer.parseInt(a) + 1));
            }
        }
        for (Map.Entry<String, String> e : entities.entrySet()) {
            lines.add("N " + e.getKey() + " x" + e.getValue());
        }
        Host host = Host.running;
        if (host != null && host.world == world) {
            lines.add("C " + host.conservation.summary() + " " + host.conservation.totals());
            if (box != null) {
                lines.add("S " + host.conservation.scoped(box));
            }
        }
        try {
            for (String line : lines) {
                trace.write(line);
                trace.write('\n');
            }
            trace.flush();
        } catch (IOException error) {
            throw new IllegalStateException("trace: " + error, error);
        }
    }

    /**
     * A player as this world has it, beyond the position: rotation, motion, on-ground, head in water, then
     * health, air, fire, hurt time and invulnerability.
     */
    static String vitals(PlayerEntity p) {
        return r(p.yaw) + " " + r(p.pitch) + " " + r(p.velocityX) + " " + r(p.velocityY) + " " + r(p.velocityZ) + " "
                + (p.onGround ? 1 : 0) + " " + (p.isSubmergedIn(net.minecraft.block.material.Material.WATER) ? 1 : 0) + " "
                + p.health + " " + p.breath + " " + p.onFireTimer + " " + p.damagedTimer + " " + p.invulnerableTicks;
    }

    private static double r(double v) {
        return Math.round(v * 1000) / 1000.0;
    }

    /** A chunk sent to a guest ({@code K GUEST CHUNK_X CHUNK_Z TIMES}), with the time it was sent before. */
    public static void chunkSent(String guest, int chunkX, int chunkZ, Map<Long, Integer> sends) {
        if (trace == null) {
            return;
        }
        int times = sends.merge(lazuria.multiplayer.rules.ChunkPacing.key(chunkX, chunkZ), 1, Integer::sum);
        try {
            trace.write("K " + guest + " " + chunkX + " " + chunkZ + " " + times + " tick " + ticks + "\n");
        } catch (IOException error) {
            throw new IllegalStateException("trace: " + error, error);
        }
    }

    private static boolean inside(int x, int y, int z) {
        return box == null || (x >= box[0] && y >= box[1] && z >= box[2] && x <= box[3] && y <= box[4] && z <= box[5]);
    }

    private static String blocks(World world) {
        CRC32 crc = new CRC32();
        for (int x = box[0]; x <= box[3]; x++) {
            for (int z = box[2]; z <= box[5]; z++) {
                for (int y = box[1]; y <= box[4]; y++) {
                    int id = world.getBlock(x, y, z);
                    crc.update(id >> 8);
                    crc.update(id);
                    crc.update(world.getBlockMetadata(x, y, z));
                }
            }
        }
        return Long.toHexString(crc.getValue());
    }

    static String inventory(PlayerEntity p) {
        StringBuilder out = new StringBuilder();
        ItemStack[][] parts = {p.inventory.items, p.inventory.armor};
        for (int part = 0; part < 2; part++) {
            for (int i = 0; i < parts[part].length; i++) {
                ItemStack s = parts[part][i];
                if (s != null) {
                    out.append(part == 0 ? "" : "a").append(i).append('=').append(s.id).append(':')
                            .append(s.getMetadata()).append('x').append(s.size).append(' ');
                }
            }
        }
        ItemStack cursor = p.inventory.getCursorItem();
        return out.append(cursor == null ? "" : "cursor=" + cursor.id + ":" + cursor.getMetadata() + "x" + cursor.size)
                .toString().trim();
    }

    private static String crc(byte[] bytes) {
        CRC32 crc = new CRC32();
        crc.update(bytes);
        return Long.toHexString(crc.getValue());
    }
}
