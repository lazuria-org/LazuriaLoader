package lazuria.mods.bridge125.jar125;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import lazuria.api.Environment;

/**
 * The player's own Minecraft 1.2.5 client JAR, read when the game starts. The bridge translates the
 * game classes and the blocks and items that exist only in 1.2.5 (vines, blaze rods, damage sources)
 * out of it, like a mod's classes; it never ships them. Only the released JAR is accepted: a JAR
 * with Forge or another mod inside would translate something else than 1.2.5.
 */
public final class Game125 {
    /** SHA-1 of the released 1.2.5 {@code client.jar}. */
    public static final String SHA1 = "4a2fac7504182a97dcbcd7560c6392d7c8139928";
    /** The loader property that names the JAR in place of the default place. */
    public static final String PROPERTY = "bridge125.client-jar";
    /** Where translated 1.2.5 resources (terrain, items, language) sit on the class path. */
    public static final String RESOURCES = "lazuria/bridge125/v125/";

    private final String place;
    private final Map<String, byte[]> entries;
    private final String problem;

    private Game125(String place, Map<String, byte[]> entries, String problem) {
        this.place = place;
        this.entries = entries;
        this.problem = problem;
    }

    /**
     * The JAR the property names, else the first a launcher keeps ({@link Jar125Places}), else Mojang's, fetched once
     * unless {@code bridge125.fetch-jar} is off.
     */
    public static Game125 locate(Environment environment, java.util.function.Consumer<String> log) {
        String named = environment.property(PROPERTY, "");
        if (!named.isEmpty()) {
            return read(java.nio.file.Paths.get(named));
        }
        java.util.List<Path> places = Jar125Places.all(environment.gameDir(), System.getProperty("user.home", ""),
                System.getenv("APPDATA"));
        Game125 found = Jar125Places.find(places);
        boolean fetch = !found.present() && !environment.property("bridge125.fetch-jar", "on").equals("off");
        return fetch && Jar125Places.fetch(environment.gameDir(), log) ? read(places.get(0)) : found;
    }

    /** The JAR at {@code jar}, or an absent one that says why. */
    public static Game125 read(Path jar) {
        String place = jar.toAbsolutePath().normalize().toString();
        if (!Files.isRegularFile(jar)) {
            return new Game125(place, null, "is not there");
        }
        try {
            byte[] bytes = Files.readAllBytes(jar);
            String sha1 = sha1(bytes);
            if (!sha1.equals(SHA1)) {
                return new Game125(place, null, "is not Mojang's 1.2.5 client.jar (SHA-1 " + sha1 + ", expected "
                        + SHA1 + ")");
            }
            return new Game125(place, unzip(bytes), null);
        } catch (IOException error) {
            return new Game125(place, null, "cannot be read: " + error);
        }
    }

    /** A stand-in JAR made of the given entries, for tests: no checksum. */
    public static Game125 of(Map<String, byte[]> entries) {
        return new Game125("<stand-in>", Collections.unmodifiableMap(new HashMap<>(entries)), null);
    }

    /** No JAR at all, for callers that never translate 1.2.5-only content. */
    public static Game125 absent(String place) {
        return new Game125(place, null, "is not there");
    }

    public boolean present() {
        return entries != null;
    }

    /** Why the JAR cannot be used, as a finding's message. */
    public String missing() {
        return "the 1.2.5 bridge translates what only 1.2.5 has from your own Minecraft 1.2.5 client JAR, which "
                + problem + ": put Mojang's 1.2.5 client.jar at " + place + " (or name it with the loader property "
                + PROPERTY + ")";
    }

    /** A 1.2.5 game class by its 1.2.5 client name, or {@code null}. */
    public byte[] classBytes(String name) {
        return entries == null || name.startsWith("java/") ? null : entries.get(name + ".class");
    }

    /** The 1.2.5 game's classes in no package, by name; none when it is absent. */
    java.util.Set<String> classNames() {
        java.util.Set<String> out = new java.util.TreeSet<>();
        for (String name : entries == null ? java.util.Collections.<String>emptySet() : entries.keySet()) {
            if (name.endsWith(".class") && name.indexOf('/') < 0) {
                out.add(name.substring(0, name.length() - 6));
            }
        }
        return out;
    }

    /** A resource of the JAR ({@code terrain.png}, {@code lang/en_US.lang}), or {@code null}. */
    public byte[] resource(String name) {
        return entries == null ? null : entries.get(name);
    }

    /**
     * The 1.2.5 terrain and item sheets, the language file and the enchanting font, as the bridge reads
     * them from the class path ({@code api/era/Vanilla}).
     */
    public java.util.SortedMap<String, byte[]> resources() {
        java.util.SortedMap<String, byte[]> out = new java.util.TreeMap<>();
        for (String file : new String[] {"terrain.png", "gui/items.png", "lang/en_US.lang", "font/alternate.png"}) {
            byte[] bytes = resource(file);
            if (bytes != null) {
                out.put(RESOURCES + file.substring(file.lastIndexOf('/') + 1), bytes);
            }
        }
        return out;
    }

    private static String sha1(byte[] bytes) {
        try {
            StringBuilder hex = new StringBuilder();
            for (byte b : MessageDigest.getInstance("SHA-1").digest(bytes)) {
                hex.append(String.format("%02x", b));
            }
            return hex.toString();
        } catch (NoSuchAlgorithmException error) {
            throw new IllegalStateException(error);
        }
    }

    private static Map<String, byte[]> unzip(byte[] jar) throws IOException {
        Map<String, byte[]> out = new HashMap<>();
        try (ZipInputStream zip = new ZipInputStream(new java.io.ByteArrayInputStream(jar))) {
            for (ZipEntry entry; (entry = zip.getNextEntry()) != null;) {
                if (!entry.isDirectory()) {
                    out.put(entry.getName(), drain(zip));
                }
            }
        }
        return Collections.unmodifiableMap(out);
    }

    private static byte[] drain(InputStream in) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        for (int n; (n = in.read(buffer)) > 0;) {
            bytes.write(buffer, 0, n);
        }
        return bytes.toByteArray();
    }
}
