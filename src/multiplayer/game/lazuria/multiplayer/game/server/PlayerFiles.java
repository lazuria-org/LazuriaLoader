package lazuria.multiplayer.game.server;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import lazuria.api.Severity;
import lazuria.hooks.b173.Access;
import lazuria.multiplayer.game.guest.GuestPlayer;
import lazuria.multiplayer.rules.WholeFile;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtIo;
import net.minecraft.world.World;
import net.minecraft.world.storage.AlphaWorldStorage;

/**
 * Guests' player files in the world's folder, {@code players/<name>.dat}, compressed, as an original
 * server keeps them. The client's own player stays in {@code level.dat}, as single player keeps it.
 */
public final class PlayerFiles {
    private final File dir;
    /** What mods' player bases keep per guest, beside {@code players/}, which tools read as player files alone. */
    private final File mods;
    private final HostSettings settings;
    /** Players whose save code failed, logged once each. */
    private final java.util.Set<String> failed = new java.util.HashSet<>();

    PlayerFiles(World world, HostSettings settings) {
        this.settings = settings;
        Object storage = Access.world_storage(world);
        File base = storage instanceof AlphaWorldStorage ? ((AlphaWorldStorage) storage).getDirectory()
                : settings.gameDir.resolve("saves").resolve(settings.world).toFile();
        dir = new File(base, "players");
        mods = new File(base, "player-mods");
        if (!dir.isDirectory() && !dir.mkdirs()) {
            settings.diagnostics.log(Severity.ERROR, "cannot create " + dir);
        }
    }

    java.nio.file.Path playerDirectory() { return dir.toPath(); }

    NbtCompound load(String name) {
        File file = WholeFile.there(new File(dir, name + ".dat"));
        if (file == null) {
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
     * The file a mod's player base uses for what it names {@code file} (rule {@code players.own-mod-files}): for a
     * guest one in the world's folder is its own, {@code player-mods/<name>/<file>}. A guest that has none yet starts
     * without: the world's file is the single player's or the host's own player's, not the guest's.
     */
    File own(Object player, File file) {
        if (!(player instanceof GuestPlayer) || !dir.getParentFile().equals(file.getParentFile())) {
            return file;
        }
        // the player base is built in the player's constructor, before the guest is known: the name is
        GuestPlayer p = (GuestPlayer) player;
        File folder = new File(mods, p.guest == null ? p.name : p.guest.name);
        if (!folder.isDirectory() && !folder.mkdirs()) {
            settings.diagnostics.log(Severity.ERROR, "cannot create " + folder);
        }
        return new File(folder, file.getName());
    }

    /**
     * A guest left the world. Taking a player out of it runs the mods' code for a dead one, which empties its
     * file (the Aether writes no accessories): what the mods keep is written once more as the player left it.
     */
    void left(GuestPlayer player) {
        if (new File(mods, player.guest.name).isDirectory()) {
            try {
                player.writeNbtWithoutId(new NbtCompound());
            } catch (RuntimeException | LinkageError error) {
                // logged when its file was saved just before
                failed.add(player.name);
            }
        }
    }

    /**
     * A guest's file. A mod's addition to the player's save code that throws (Single Player Commands writing
     * its waypoints through a player helper a guest does not have) fails after the game's own part: the file
     * then keeps what the game wrote, when that holds the player's place and inventory; otherwise the old file
     * stays. Logged once per player; the other players' saves go on.
     */
    public void save(PlayerEntity player) {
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
            tag.putShort("Health", lazuria.multiplayer.rules.PlayerHealth.carried(player.health));
        }
        if (player instanceof GuestPlayer) {
            lazuria.multiplayer.game.guest.KeptBag.write(((GuestPlayer) player).guest, tag);
            lazuria.multiplayer.game.guest.GuestStats.write(((GuestPlayer) player).guest, tag);
        }
        File file = new File(dir, player.name + ".dat");
        try (OutputStream out = new FileOutputStream(WholeFile.beside(file))) {
            NbtIo.writeCompressed(tag, out);
        } catch (IOException error) {
            settings.diagnostics.log(Severity.ERROR, "cannot write " + WholeFile.beside(file) + ": " + error);
            return;
        }
        try {
            WholeFile.replace(file);
        } catch (IOException error) {
            settings.diagnostics.log(Severity.ERROR, "cannot replace " + file + ": " + error);
        }
    }
}
