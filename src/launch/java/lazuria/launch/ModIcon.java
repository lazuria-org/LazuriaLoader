package lazuria.launch;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import javax.imageio.ImageIO;

/** The picture a mod carries of itself: the one its {@code fabric.mod.json} names, else one at the archive's root. */
final class ModIcon {
    private static final Pattern NAMED = Pattern.compile("\"icon\"\\s*:\\s*\"([^\"]+)\"");

    private ModIcon() {
    }

    /** The picture, or null when the mod has none that can be read. */
    static BufferedImage of(Path archive) {
        try (ZipFile zip = new ZipFile(archive.toFile())) {
            ZipEntry fabric = zip.getEntry("fabric.mod.json");
            Matcher named = NAMED.matcher(fabric == null ? "" : Resolve.text(zip, fabric));
            String[] names = {named.find() ? named.group(1) : "", "pack.png", "icon.png", "logo.png"};
            for (String name : names) {
                ZipEntry entry = name.isEmpty() ? null : zip.getEntry(name);
                BufferedImage picture = entry == null ? null : ImageIO.read(zip.getInputStream(entry));
                if (picture != null) {
                    return picture;
                }
            }
        } catch (IOException | RuntimeException unreadable) {
            return null; // a letter stands for it
        }
        return null;
    }
}
