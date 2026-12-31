package lazuria.multiplayer.auth;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.Map;
import java.util.TreeMap;

/** Game-thread snapshots. Identity comparison is case insensitive, player files keep one canonical spelling. */
public final class Accounts {
    private static final String HEADER = "lazuria-accounts-v1";
    private final Path path;
    private final Map<String, Entry> entries = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);

    public static final class Entry {
        public final String name;
        public final boolean locked;
        final String hash;

        private Entry(String name, boolean locked, String hash) {
            this.name = name;
            this.locked = locked;
            this.hash = hash;
        }
    }

    public Accounts(Path path) throws IOException {
        this.path = path;
        if (!Files.isRegularFile(path, java.nio.file.LinkOption.NOFOLLOW_LINKS)) {
            throw new IOException("Missing auth/accounts.txt. Restore the account database before starting.");
        }
        java.util.List<String> lines = Files.readAllLines(path, StandardCharsets.US_ASCII);
        if (lines.isEmpty() || !lines.get(0).equals(HEADER)) throw new IOException("Invalid account database header");
        for (int i = 1; i < lines.size(); i++) {
            String[] f = lines.get(i).split(" ", -1);
            try {
                if (f.length != 3 || !name(f[0]) || !f[1].matches("active|locked") || entries.containsKey(f[0])) {
                    throw new IllegalArgumentException();
                }
                Password.parts(f[2]);
                entries.put(f[0], new Entry(f[0], f[1].equals("locked"), f[2]));
            } catch (IllegalArgumentException invalid) {
                throw new IOException("Invalid account database at line " + (i + 1));
            }
        }
    }

    public static boolean name(String text) { return text != null && text.matches("[A-Za-z0-9_]{1,16}"); }
    public Entry find(String name) { return entries.get(name); }
    public int size() { return entries.size(); }

    public void setLocked(Entry entry, boolean lock) throws IOException {
        if (entry == null || !replace(entry, entry.name, lock, entry.hash)) throw new IOException("Account changed");
    }

    boolean replace(Entry observed, String name, boolean lock, String hash) throws IOException {
        if (!name(name) || find(name) != observed || observed != null && !observed.name.equals(name)) return false;
        Password.parts(hash);
        Entry next = new Entry(name, lock, hash);
        StringBuilder data = new StringBuilder(HEADER).append('\n');
        for (Entry old : entries.values()) if (old != observed) append(data, old);
        append(data, next);
        Path tmp = Files.createTempFile(path.getParent(), "accounts-", ".tmp");
        try {
            if (!Files.isRegularFile(path, java.nio.file.LinkOption.NOFOLLOW_LINKS)) throw new IOException("Missing store");
            try (FileChannel channel = FileChannel.open(tmp, StandardOpenOption.WRITE)) {
                ByteBuffer bytes = StandardCharsets.US_ASCII.encode(data.toString());
                while (bytes.hasRemaining()) channel.write(bytes);
                channel.force(true);
            }
            Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            entries.put(name, next);
            return true;
        } finally {
            Files.deleteIfExists(tmp);
        }
    }

    private static void append(StringBuilder data, Entry entry) {
        data.append(entry.name).append(entry.locked ? " locked " : " active ").append(entry.hash).append('\n');
    }
}
