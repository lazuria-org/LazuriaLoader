package lazuria.multiplayer.rules;

import java.io.File;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;

/**
 * A file that is there whole at any moment (rule {@code players.whole-file}): the new one is written beside it and takes
 * its place in one step. Taken away first and put there after, a host killed between the two left a player without a
 * file, every two seconds for each player.
 */
public final class WholeFile {
    private WholeFile() {
    }

    /** Where the new one is written. */
    public static File beside(File file) {
        return new File(file.getParentFile(), file.getName() + ".tmp");
    }

    /** The new one takes the file's place. */
    public static void replace(File file) throws IOException {
        try {
            Files.move(beside(file).toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException apart) { // a file system that knows no single step
            Files.move(beside(file).toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING);
        }
    }

    /** The one to read: the file, or the new one when a kill left only that; null when there is neither. */
    public static File there(File file) {
        return file.isFile() ? file : beside(file).isFile() ? beside(file) : null;
    }
}
