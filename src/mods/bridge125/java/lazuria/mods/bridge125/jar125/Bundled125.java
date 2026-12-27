package lazuria.mods.bridge125.jar125;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import lazuria.api.LoaderException;
import lazuria.mods.bridge125.Bridge125Adapter;

/** The files the loader archive carries for the 1.2.5 bridge: the 1.2.5 mappings and the nested API archives. */
public final class Bundled125 {
    private Bundled125() {
    }

    public static InputStream resource(String name) throws IOException {
        InputStream in = Bridge125Adapter.class.getClassLoader().getResourceAsStream(name);
        if (in == null) {
            throw new IOException("the loader archive has no " + name);
        }
        return in;
    }

    /** The entries of an archive nested in the loader archive. */
    public static SortedMap<String, byte[]> nested(String name) {
        SortedMap<String, byte[]> entries = new TreeMap<>();
        try (ZipInputStream zip = new ZipInputStream(resource(name))) {
            for (ZipEntry entry; (entry = zip.getNextEntry()) != null;) {
                ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                byte[] buffer = new byte[8192];
                for (int n; (n = zip.read(buffer)) > 0;) {
                    bytes.write(buffer, 0, n);
                }
                entries.put(entry.getName(), bytes.toByteArray());
            }
        } catch (IOException error) {
            throw new LoaderException("bridge125.archive", error.toString(), error);
        }
        return entries;
    }
}
