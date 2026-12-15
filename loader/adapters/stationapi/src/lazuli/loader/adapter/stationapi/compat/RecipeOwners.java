package lazuli.loader.adapter.stationapi.compat;

import java.io.File;
import java.io.IOException;
import java.util.Arrays;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Who registered a recipe (loader/docs/RESOLVER.md, "Recipes"): the first class on the stack when it was added
 * that is no platform's (Java, the loader, StationAPI's event bus, ModLoader, Forge), named
 * {@code <ecosystem>:<mod>} by the archive the launch's plan loaded it from, or {@code game} for the game's own
 * classes. Mixin code merged into a game class (a handler or bridge, its name holding {@code $}) passes the call
 * on, as the game's registration methods do: the owner is further down. StationAPI's and plain Fabric mods are one
 * family, {@code stationapi}.
 */
public final class RecipeOwners {
    static final String GAME = "game";
    private static final String ARCHIVES = "lazuli.loader.resolve.archives";
    private static final List<String> PLATFORM = Arrays.asList("java.", "jdk.", "sun.", "lazuli.loader.",
            "net.modificationstation.stationapi.", "net.mine_diver.unsafeevents.", "org.spongepowered.",
            "com.llamalad7.", "net.fabricmc.", "forge.", "ModLoader", "BaseMod", "ModLoaderMp", "BaseModMp", "MLProp");
    /** The game's recipe registration methods: crafting's shaped and shapeless, smelting's. */
    private static final List<String> REGISTER = Arrays.asList("m_71559598", "m_65808024", "m_21123808");
    /** Class entry to {@code <ecosystem>:<mod>}, built on first use. */
    private static Map<String, String> classes;
    /** The ecosystems in the order their mods win a clash; {@code game} and unknown owners rank after. */
    static final List<String> ORDER = Arrays.asList("classic", "stationapi", "bridge-1.2.5");

    private RecipeOwners() {
    }

    /** The owner of the code adding something now. */
    static String current() {
        StackTraceElement[] stack = new Throwable().getStackTrace();
        String classic = null;
        for (StackTraceElement frame : stack) {
            String type = frame.getClassName();
            if (classic == null && simple(type).startsWith("mod_")) {
                classic = simple(type);
            }
            if (PLATFORM.stream().anyMatch(type::startsWith)) {
                continue;
            }
            if (type.startsWith("net.minecraft.")) {
                if (REGISTER.contains(frame.getMethodName()) || frame.getMethodName().indexOf('$') >= 0) {
                    continue; // the game's registration methods and the mixin code wrapping them: pass-through
                }
                return GAME;
            }
            String owner = archive(type);
            return owner != null ? owner : "unknown:" + (classic != null ? classic : type);
        }
        return GAME;
    }

    /** The ecosystem of an owner name. */
    static String ecosystem(String owner) {
        int colon = owner.indexOf(':');
        return colon < 0 ? owner : owner.substring(0, colon);
    }

    /** The owner's rank: lower wins a clash between mods ({@code [recipes] first}, then {@link #ORDER}). */
    static int rank(String owner) {
        String mod = owner.substring(owner.indexOf(':') + 1);
        List<String> first = Arrays.asList(System.getProperty("lazuli.loader.resolve.recipes-first", "").split(" "));
        if (!mod.isEmpty() && first.contains(mod)) {
            return first.indexOf(mod) - first.size();
        }
        int order = ORDER.indexOf(ecosystem(owner));
        return order < 0 ? ORDER.size() : order;
    }

    private static String simple(String type) {
        return type.substring(type.lastIndexOf('.') + 1);
    }

    private static synchronized String archive(String type) {
        if (classes == null) {
            classes = new HashMap<>();
            for (String entry : System.getProperty(ARCHIVES, "").split(File.pathSeparator)) {
                int eq = entry.indexOf('=');
                if (eq > 0) {
                    String ecosystem = entry.substring(0, eq);
                    read(ecosystem.equals("fabric") ? "stationapi" : ecosystem, new File(entry.substring(eq + 1)));
                }
            }
        }
        String path = type.replace('.', '/');
        String owner = classes.get(path);
        return owner != null ? owner : classes.get(path.startsWith("era125/") ? path.substring(7) : null);
    }

    /** Each class of an archive under its mod's name: its Fabric id, its first mod class, else its file. */
    private static void read(String ecosystem, File file) {
        try (ZipFile zip = new ZipFile(file)) {
            String mod = file.getName().replaceAll("\\.(jar|zip)$", "");
            ZipEntry fabric = zip.getEntry("fabric.mod.json");
            if (fabric != null) {
                java.util.Scanner in = new java.util.Scanner(zip.getInputStream(fabric), "UTF-8").useDelimiter("\\A");
                Matcher id = Pattern.compile("\"id\"\\s*:\\s*\"([^\"]+)\"").matcher(in.hasNext() ? in.next() : "");
                mod = id.find() ? id.group(1) : mod;
            }
            java.util.List<String> types = new java.util.ArrayList<>();
            for (Enumeration<? extends ZipEntry> e = zip.entries(); e.hasMoreElements();) {
                String name = e.nextElement().getName();
                if (name.endsWith(".class") && !name.startsWith("META-INF/")) {
                    types.add(name.substring(0, name.length() - 6));
                    String simple = name.substring(name.lastIndexOf('/') + 1, name.length() - 6);
                    mod = fabric == null && simple.startsWith("mod_") && simple.indexOf('$') < 0 ? simple : mod;
                }
            }
            for (String type : types) {
                classes.putIfAbsent(type, ecosystem + ":" + mod);
            }
        } catch (IOException unreadable) {
            // the adapters report an archive they cannot read
        }
    }
}
