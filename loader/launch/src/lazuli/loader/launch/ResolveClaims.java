package lazuli.loader.launch;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * The block and item numbers classic mods claim, read before launch (loader/docs/RESOLVER.md, "Classic id
 * sources"). An item's number is the one the game indexes it by, its config id plus 256. Sources: ID Resolver's
 * known-ids file (the number it gave each ask), Forge config files' {@code block} and {@code item} categories,
 * ModLoader's {@code mod_*.cfg} properties named for a block or item id, and the record of the numbers the
 * classic mods registered at the last launch ({@code resolver-classic-ids.txt}, written by StationAPI's adapter).
 */
final class ResolveClaims {
    static final String ID_RESOLVER = "config/IDResolverknownIDs.properties";
    /** The record of the last launch's classic numbers, and the system property naming it for the adapter. */
    static final String RECORD_FILE = "resolver-classic-ids.txt";
    static final String RECORD = "lazuli.loader.resolve.classic";
    static final String ID_RESOLVER_SOURCE = "idresolver";
    static final String CONFIG_SOURCE = "config";
    static final String RECORD_SOURCE = "registered";
    /** An item's ask ID Resolver gave another number: reserved, never a claimant (ID Resolver may give it away). */
    static final String ASKED_SOURCE = "asked";
    /** ID Resolver's line: {@code BlockID.<name>|<mod>|<asked>=<given>}; numbers are the game's indexes. */
    private static final Pattern KNOWN = Pattern.compile("(BlockID|ItemID)\\.[^|]*\\|([^|]*)\\|(\\d+)=(\\d+)");
    private static final Pattern SECTION = Pattern.compile("([\\w .-]+?)\\s*\\{");
    /** A property and its number; a longer one ({@code server.properties}' {@code level-seed}) is no id. */
    private static final Pattern VALUE = Pattern.compile("([^=#]+?)\\s*=\\s*(\\d{1,9})");
    /** A property file a classic mod may keep outside {@code config/}. */
    private static final java.util.function.Predicate<Path> LOOSE = p -> Files.isRegularFile(p)
            && p.getFileName().toString().matches("(?i).+\\.(properties|props|txt)");

    /** One claim: {@code kind} block or item, its number, who claims it, and the source it was read from. */
    static final class Claim {
        final String kind;
        final int number;
        final String owner;
        final String source;

        Claim(String kind, int number, String owner, String source) {
            this.kind = kind;
            this.number = number;
            this.owner = owner;
            this.source = source;
        }
    }

    final List<Claim> claims = new ArrayList<>();
    /** The last launch's {@code kind, number, name}: a classic entry on a number the name already held. */
    final List<String[]> recordedConflicts = new ArrayList<>();
    /** {@code kind number mod} of each ask ID Resolver's file records: the number it gave is the mod's. */
    final Set<String> settled = new HashSet<>();

    private ResolveClaims() {
    }

    /** The claims of a game folder; with ID Resolver installed a config ask its file records is left out. */
    static ResolveClaims read(Path gameDir, boolean idResolver, java.util.Map<String, List<String>> ecosystems)
            throws IOException {
        ResolveClaims out = new ResolveClaims();
        // a 1.2.5 archive whose first mod class has Beta's shape is listed as classic: both, from mods/
        for (String ecosystem : new String[] {"bridge-1.2.5", "classic"}) {
            List<String> archives = new ArrayList<>(ecosystems.getOrDefault(ecosystem, new ArrayList<>()));
            archives.removeIf(archive -> !archive.startsWith("mods/"));
            out.defaults(gameDir, archives, idResolver);
        }
        out.idResolver(gameDir.resolve(ID_RESOLVER));
        // config/, and era125/: a 1.2.5 copy's own game folder beside another copy (ResolveFolders), whose numbers
        // only reserve as BuildCraft's own folder's do (ownFolders): the copy's content, no classic mod's claim
        for (Path config : new Path[] {gameDir.resolve("config"), gameDir.resolve(ResolveFolders.ERA125)}) {
            if (!Files.isDirectory(config)) {
                continue;
            }
            List<Path> files;
            try (Stream<Path> walk = Files.walk(config, java.nio.file.FileVisitOption.FOLLOW_LINKS)) {
                files = walk.filter(Files::isRegularFile).sorted().collect(Collectors.toList());
            }
            String source = config.endsWith(ResolveFolders.ERA125) ? ASKED_SOURCE : CONFIG_SOURCE;
            for (Path file : files) {
                out.config(gameDir.relativize(file).toString().replace('\\', '/'), file, idResolver, source);
            }
        }
        out.ownFolders(gameDir, idResolver);
        out.loose(gameDir, idResolver);
        out.record(gameDir.resolve(RECORD_FILE));
        return out;
    }

    /**
     * The Forge config files a mod keeps in its own folder's {@code config/} rather than the game's (BuildCraft 3
     * and Logistics Pipes: {@code buildcraft/config}). Their numbers only reserve, as an archive's defaults do:
     * StationAPI numbers its own content around them (it gave New Frontier Craft's blocks the numbers of BuildCraft
     * 1.2.5's pipes, which a host then loaded as the other's); a number another mod holds is still named as the
     * mod registers it.
     */
    private void ownFolders(Path gameDir, boolean idResolver) throws IOException {
        List<Path> files = new ArrayList<>();
        try (Stream<Path> top = Files.list(gameDir)) {
            for (Path dir : top.filter(d -> !d.getFileName().toString().equals("config")
                    && Files.isDirectory(d.resolve("config"))).sorted().collect(Collectors.toList())) {
                try (Stream<Path> own = Files.list(dir.resolve("config"))) {
                    own.filter(f -> f.getFileName().toString().endsWith(".cfg") && Files.isRegularFile(f))
                            .forEach(files::add);
                }
            }
        }
        java.util.Collections.sort(files);
        for (Path file : files) {
            config(gameDir.relativize(file).toString().replace('\\', '/'), file.getFileName().toString(),
                    Files.readAllLines(file, StandardCharsets.ISO_8859_1), idResolver, ASKED_SOURCE);
        }
    }

    /**
     * Property files a classic mod keeps beside the game or in its own folder under {@code mods/}
     * ({@code MineColony.properties}, {@code mods/zipline/zipline.txt}): each property whose name ends in
     * {@code blockID} or {@code itemID}.
     */
    private void loose(Path gameDir, boolean idResolver) throws IOException {
        List<Path> files = new ArrayList<>();
        try (Stream<Path> top = Files.list(gameDir)) {
            top.filter(LOOSE::test).forEach(files::add);
        }
        Path mods = gameDir.resolve("mods");
        if (Files.isDirectory(mods)) {
            try (Stream<Path> walk = Files.walk(mods, 2)) {
                walk.filter(p -> p.getParent() != null && !p.getParent().equals(mods) && LOOSE.test(p))
                        .forEach(files::add);
            }
        }
        java.util.Collections.sort(files);
        for (Path file : files) {
            String name = gameDir.relativize(file).toString().replace('\\', '/');
            for (String raw : Files.readAllLines(file, StandardCharsets.ISO_8859_1)) {
                Matcher m = VALUE.matcher(raw.trim());
                if (raw.trim().startsWith("#") || !m.matches()) {
                    continue;
                }
                String kind = propertyKind(m.group(1));
                int value = Integer.parseInt(m.group(2));
                int number = kind.equals("item") ? value + 256 : value;
                if (!kind.isEmpty() && value > 0 && !(idResolver && settled(kind + " " + number, name))) {
                    claims.add(new Claim(kind, number, name, CONFIG_SOURCE));
                }
            }
        }
    }

    private void idResolver(Path file) throws IOException {
        if (!Files.isRegularFile(file)) {
            return;
        }
        for (String line : Files.readAllLines(file, StandardCharsets.ISO_8859_1)) {
            Matcher m = KNOWN.matcher(line.trim());
            if (m.matches()) {
                String kind = m.group(1).equals("BlockID") ? "block" : "item";
                settled.add(kind + " " + m.group(3) + " " + mod(m.group(2)));
                claims.add(new Claim(kind, Integer.parseInt(m.group(4)), m.group(2), ID_RESOLVER_SOURCE));
                if (kind.equals("item") && !m.group(3).equals(m.group(4))) {
                    // MangoPack's ID Resolver runs without its item hook: an item keeps the number it asked for
                    claims.add(new Claim(kind, Integer.parseInt(m.group(3)), m.group(2), ASKED_SOURCE));
                }
            }
        }
    }

    /**
     * A config file: Forge's format (categories in braces) gives the numbers in its {@code block} and {@code item}
     * categories; a ModLoader {@code mod_*.cfg} the properties whose name says a block or item id
     * ({@code idBlockQuicksoil}, {@code ItemID}), never an entity's or a screen's; any other file, as a property
     * file, each property whose name ends in {@code blockID} or {@code itemID} (EnderStorage's {@code block.id}). A
     * {@code .conf} file counts in Forge's format only (Forestry 1.2.5's {@code config/forestry/base.conf}, whose
     * crates it numbers late in its start: unread, Extra Bees' new machines took two of their numbers).
     */
    private void config(String name, Path file, boolean idResolver, String source) throws IOException {
        String simple = file.getFileName().toString();
        if (simple.endsWith(".cfg")) {
            config(name, simple, Files.readAllLines(file, StandardCharsets.ISO_8859_1), idResolver, source);
        } else if (simple.endsWith(".conf")) {
            List<String> lines = Files.readAllLines(file, StandardCharsets.ISO_8859_1);
            if (lines.stream().anyMatch(l -> SECTION.matcher(l.trim()).matches())) {
                config(name, simple, lines, idResolver, source);
            }
        }
    }

    /**
     * The id files a 1.2.5 archive carries as its defaults (RedPower's {@code eloraam/core/default.cfg}): the numbers
     * the mod asks on a first launch, before it wrote its own file, reserved so StationAPI numbers around them and the
     * mod's own search (which RedPower's items get wrong) never runs.
     */
    private void defaults(Path gameDir, List<String> archives, boolean idResolver) throws IOException {
        for (String archive : archives) {
            try (java.util.zip.ZipFile zip = new java.util.zip.ZipFile(gameDir.resolve(archive).toFile())) {
                for (java.util.zip.ZipEntry entry : java.util.Collections.list(zip.entries())) {
                    if (!entry.getName().endsWith(".cfg") || entry.getName().startsWith("META-INF/")) {
                        continue;
                    }
                    String name = entry.getName();
                    config(archive + "!" + name, name.substring(name.lastIndexOf('/') + 1),
                            java.util.Arrays.asList(Resolve.text(zip, entry).split("\\r?\\n")), idResolver);
                }
            }
        }
    }

    private void config(String name, String simple, List<String> lines, boolean idResolver) {
        config(name, simple, lines, idResolver, name.contains("!") ? ASKED_SOURCE : CONFIG_SOURCE); // defaults reserve
    }

    private void config(String name, String simple, List<String> lines, boolean idResolver, String source) {
        boolean forge = lines.stream().anyMatch(l -> SECTION.matcher(l.trim()).matches());
        // a flat file of neither shape (CodeChickenCore's EnderStorage.cfg: block.id=1451) reads as a property file
        boolean flat = !forge && !simple.startsWith("mod_");
        // the outermost open category names the kind: Forge's block { }, RedPower 1.2.5's blocks { base { } }
        java.util.Deque<String> open = new java.util.ArrayDeque<>();
        for (String raw : lines) {
            String line = raw.trim();
            Matcher category = SECTION.matcher(line);
            if (forge && category.matches()) {
                open.push(category.group(1).toLowerCase(Locale.ROOT).replaceFirst("^(block|item)s$", "$1"));
                continue;
            }
            if (forge && line.equals("}")) {
                open.poll();
                continue;
            }
            String section = open.isEmpty() ? "" : open.peekLast();
            Matcher m = VALUE.matcher(line);
            if (line.startsWith("#") || !m.matches()) {
                continue;
            }
            String kind = forge ? section : flat ? propertyKind(m.group(1)) : kindOf(m.group(1));
            int value = Integer.parseInt(m.group(2));
            if (!(kind.equals("block") || kind.equals("item")) || value <= 0) {
                continue;
            }
            int number = kind.equals("item") ? value + 256 : value;
            if (!(idResolver && settled(kind + " " + number, name))) {
                claims.add(new Claim(kind, number, name, source));
            }
        }
    }

    /** Whether ID Resolver's file records this ask of the config file's mod. */
    private boolean settled(String ask, String file) {
        for (String each : settled) {
            if (each.startsWith(ask + " ") && sameMod(each.substring(ask.length() + 1), mod(file))) {
                return true;
            }
        }
        return false;
    }

    /** A mod's name from a claim's owner: the file or class name, without folder, mod_ prefix and extension. */
    static String mod(String owner) {
        String name = owner.substring(owner.lastIndexOf('/') + 1).toLowerCase(Locale.ROOT);
        name = name.replaceFirst("\\.(cfg|conf|properties|props|txt)$", "");
        return name.startsWith("mod_") ? name.substring(4) : name;
    }

    /** Whether two mod names are one mod's: a config file and its mod's class ({@code IC2.cfg}, mod_IC2). */
    static boolean sameMod(String a, String b) {
        return a.startsWith(b) || b.startsWith(a);
    }

    /** {@code block} or {@code item} for a property file's key ending in {@code blockID} or {@code itemID}. */
    private static String propertyKind(String name) {
        String key = name.toLowerCase(Locale.ROOT).replace(".", "").replace("_", "");
        return key.endsWith("blockid") ? "block" : key.endsWith("itemid") ? "item" : "";
    }

    /** {@code block} or {@code item} for a property named for one's id, else empty. */
    private static String kindOf(String key) {
        String k = key.toLowerCase(Locale.ROOT);
        if (!k.contains("id") || k.contains("entity") || k.contains("gui")) {
            return "";
        }
        return k.contains("block") ? "block" : k.contains("item") ? "item" : "";
    }

    /** The record's lines: {@code <kind> <id>}, and {@code conflict <kind> <id> <name>}. */
    private void record(Path file) throws IOException {
        if (!Files.isRegularFile(file)) {
            return;
        }
        for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
            String[] f = line.trim().split(" ");
            if (f.length == 2 && f[1].matches("\\d+")) {
                claims.add(new Claim(f[0], Integer.parseInt(f[1]), RECORD_SOURCE, RECORD_SOURCE));
            } else if (f.length == 4 && f[0].equals("conflict") && f[2].matches("\\d+")) {
                recordedConflicts.add(new String[] {f[1], f[2], f[3]});
                if (!f[3].startsWith("modloader:")) { // the number the classic mod asked for: StationAPI numbers around it
                    claims.add(new Claim(f[1], Integer.parseInt(f[2]), RECORD_SOURCE, RECORD_SOURCE));
                }
            }
        }
    }
}
