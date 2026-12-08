package lazuli.loader.adapter.host.game;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import lazuli.loader.hooks.b173.Access;
import lazuli.loader.spi.Severity;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtIo;
import net.minecraft.world.World;
import net.minecraft.world.storage.AlphaWorldStorage;

/**
 * Guests' player files in the world's folder, {@code players/<name>.dat}, compressed, as an original
 * server keeps them. The client's own player stays in {@code level.dat}, as single player keeps it.
 */
final class PlayerFiles {
    private final File dir;
    private final HostSettings settings;
    /** Players whose save code failed, logged once each. */
    private final java.util.Set<String> failed = new java.util.HashSet<>();

    PlayerFiles(World world, HostSettings settings) {
        this.settings = settings;
        Object storage = Access.world_storage(world);
        File base = storage instanceof AlphaWorldStorage ? ((AlphaWorldStorage) storage).getDirectory()
                : settings.gameDir.resolve("saves").resolve(settings.world).toFile();
        dir = new File(base, "players");
        if (!dir.isDirectory() && !dir.mkdirs()) {
            settings.diagnostics.log(Severity.ERROR, "cannot create " + dir);
        }
    }

    NbtCompound load(String name) {
        File file = new File(dir, name + ".dat");
        if (!file.isFile()) {
            return null;
        }
        try (InputStream in = new FileInputStream(file)) {
            return NbtIo.readCompressed(in);
        } catch (IOException | RuntimeException error) {
            settings.diagnostics.log(Severity.ERROR, "cannot read " + file + ": " + error);
            return null;
        }
    }

    /**
     * A guest's file. A mod's addition to the player's save code that throws (Single Player Commands writing
     * its waypoints through a player helper a guest does not have) fails after the game's own part: the file
     * then keeps what the game wrote, when that holds the player's place and inventory; otherwise the old file
     * stays. Logged once per player; the other players' saves go on.
     */
    void save(PlayerEntity player) {
        NbtCompound tag = new NbtCompound();
        try {
            player.writeNbtWithoutId(tag);
        } catch (RuntimeException | LinkageError error) {
            boolean kept = tag.contains("Pos") && tag.contains("Inventory");
            if (failed.add(player.name)) {
                settings.diagnostics.log(Severity.WARNING, "the save code of " + player.name + " failed ("
                        + (kept ? "the game's part is saved" : "the old file stays") + ", logged once): " + error);
            }
            if (!kept) {
                return;
            }
        }
        if (tag.contains("Health")) {
            tag.putShort("Health", lazuli.loader.adapter.host.PlayerHealth.carried(player.health));
        }
        File temp = new File(dir, player.name + ".dat.tmp");
        File file = new File(dir, player.name + ".dat");
        try (OutputStream out = new FileOutputStream(temp)) {
            NbtIo.writeCompressed(tag, out);
        } catch (IOException error) {
            settings.diagnostics.log(Severity.ERROR, "cannot write " + temp + ": " + error);
            return;
        }
        if ((file.exists() && !file.delete()) || !temp.renameTo(file)) {
            settings.diagnostics.log(Severity.ERROR, "cannot replace " + file);
        }
    }
}
