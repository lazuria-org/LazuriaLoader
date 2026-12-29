package lazuria.tests.accept.guest;

import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.item.Item;

/**
 * What an oracle case needs to play in a whole pack (mods of all three ecosystems) as it
 * plays beside the 1.2.5 mods alone, on the bridge's side only, so the original's play and its trace stay as they
 * are:
 *
 * <ul>
 *   <li>a pack's notice open over the world (UniTweaks' mod conflict screen) is closed before the case's first step;
 *   <li>the case's block and item numbers are the original's: a number the bridge moved because another ecosystem
 *       holds it ({@code Ids.now}) is played as the number it moved to;
 *   <li>the player starts the case with an empty inventory, as the original's does (a pack's starter kit goes);
 *   <li>a stack StationAPI saves by its registry name ({@code stationapi:id}) is traced by its number's name, as the
 *       trace names every other stack, and a moved number a block entity saves (BuildCraft's {@code pipeId}) as the
 *       number it asked.
 * </ul>
 */
public final class PackPlay {
    private static final Pattern NUMBER = Pattern.compile("^-?\\d+");
    private static final Pattern STATION_ID = Pattern.compile("^(\\d+ \\S+ \\S+ )(.*/)?stationapi:id=\"([^\"]+)\"$");

    /** The numbers of the case's own mods in a play that is no case's trace ({@link #beside}). */
    private static final BitSet OWN = new BitSet();
    private static final java.util.Set<Integer> TOLD = new java.util.HashSet<>();

    private PackPlay() {
    }

    /**
     * A play in a pack that keeps its own numbers: what it names by the original's ({@link #now}) is found by the names
     * the original's files ({@code original}) and the pack's give it, and by the mods of the cases.
     */
    public static void beside(String original, String cases, Path game) throws IOException {
        if (original != null && cases != null) {
            OwnNumbers.tell(original, game);
            for (String caseFile : cases.split(":")) {
                OWN.or(OwnNumbers.held(Paths.get(caseFile), game));
            }
        }
    }

    /**
     * Closes a screen a pack's mod opened over the world while the case waits to start (UniTweaks' mod conflict
     * notice): the case starts with none open, as the original's does, and an open screen pauses a single player
     * world, so a mod's gift on the player's first tick (KitStart's) would come after the inventory is emptied.
     */
    static void closeNotice(Minecraft mc) {
        if (mc.screen != null) {
            System.out.println("GUEST closed " + mc.screen.getClass().getName() + " before the case");
            mc.openScreen(null);
        }
    }

    /**
     * The case as this game plays it: the same file when the bridge moved no number the case names, else a copy
     * beside {@code trace} (or in the working directory) with the
     * moved numbers.
     */
    public static String translate(String caseFile, String trace, Path game) throws IOException {
        Method now = bridgeIds("now");
        if (now == null) {
            return caseFile;
        }
        BitSet held = OwnNumbers.held(Paths.get(caseFile), game);
        List<String> out = new ArrayList<>();
        boolean changed = false;
        for (String line : Files.readAllLines(Paths.get(caseFile), StandardCharsets.UTF_8)) {
            String played = line.startsWith("@") ? step(line, now, held) : line;
            changed |= !played.equals(line);
            out.add(played);
        }
        if (!changed) {
            return caseFile;
        }
        Path copy = Paths.get(trace == null ? "played.case" : trace + ".case");
        Files.write(copy, out, StandardCharsets.UTF_8);
        System.out.println("GUEST plays the case with the bridge's moved numbers: " + copy);
        return copy.toString();
    }

    /** The number a block or item of a case has in this game: its own, or the one the bridge moved it to. */
    public static int now(int asked) {
        Method now = bridgeIds("now");
        if (now == null) {
            return asked;
        }
        int here = here(asked, now, OWN);
        if (OwnNumbers.now(asked) == null && !OWN.get(here) && TOLD.add(asked) && askers(asked) > 1) {
            System.out.println("PLAY FAIL number " + asked + " is asked by several mods here:"
                    + " play a case of the one it means");
        }
        return here;
    }

    private static int askers(int asked) {
        Method before = bridgeIds("before");
        int askers = 0;
        for (int number = 1; before != null && number < Item.BY_ID.length; number++) {
            askers += number != asked && number(before, number) == asked ? 1 : 0;
        }
        return askers;
    }

    /** The bridge's {@code Ids.<name>(int)}, or null when the 1.2.5 bridge is not in this game. */
    private static Method bridgeIds(String name) {
        try {
            return Class.forName("lazuria.mods.bridge125.api.Ids", true,
                    Thread.currentThread().getContextClassLoader()).getMethod(name, int.class);
        } catch (ReflectiveOperationException | LinkageError absent) {
            return null;
        }
    }

    /** A step's block id ({@code set}) and stacks ({@code id[:damage][*count]}) as this game numbers them. */
    private static String step(String line, Method now, BitSet held) {
        String[] f = line.split(" ");
        int[] fields;
        switch (f.length > 1 ? f[1] : "") {
            case "set": fields = new int[] {5}; break;
            case "hold": case "useitem": case "cursor": fields = new int[] {2}; break;
            case "use": case "sneakuse": case "mine": case "put": fields = new int[] {6}; break;
            case "interact": case "drop": fields = new int[] {5}; break;
            case "give": fields = new int[] {3}; break;
            default: return line;
        }
        for (int i : fields) {
            if (i < f.length) {
                Matcher m = NUMBER.matcher(f[i]);
                if (m.find()) {
                    f[i] = here(Integer.parseInt(m.group()), now, held) + f[i].substring(m.end());
                }
            }
        }
        return String.join(" ", f);
    }

    private static int here(int asked, Method now, BitSet held) {
        Integer told = OwnNumbers.now(asked); // a file keeps a number the bridge then moved from: another's here
        int own = told != null ? told : asked;
        return own > 0 && held.get(own) || told != null && own != asked ? own : moved(own, now, held);
    }

    /**
     * Where the bridge put what asked {@code number}. Several mods of a pack ask one number (Railcraft's loaders and IC2's
     * tin ore 4094): the one of the case's own mods counts, else the last that moved.
     */
    private static int moved(int number, Method now, BitSet held) {
        Method before = bridgeIds("before");
        for (int own = held.nextSetBit(1); before != null && own > 0; own = held.nextSetBit(own + 1)) {
            if (own != number && number(before, own) == number) {
                return own;
            }
        }
        return number(now, number);
    }

    /** Only what a mod names as a number of a block or item: a burn time of 4058 is no moved item. */
    private static final Pattern WHOLE = Pattern.compile("^(\\d+ [TE] \\S+ [^=]*(?i:id|block|item)=)(\\d+)([is])$");

    /** A block entity's note of the world's time (RedPower's), which passes every number a pack moved. */
    private static final Pattern CLOCK = Pattern.compile("[ /](ltk|lck|sched|ts)=$");

    /** A {@code T} or {@code E} fact's int or short value the bridge moved, as the number asked. */
    private static String asked(String line, Method asked) {
        Matcher m = WHOLE.matcher(line);
        if (!m.matches() || CLOCK.matcher(m.group(1)).find()) {
            return line;
        }
        int number = number(asked, Integer.parseInt(m.group(2)));
        return number == Integer.parseInt(m.group(2)) ? line : m.group(1) + number + m.group(3);
    }

    private static int number(Method now, int asked) {
        try {
            return (Integer) now.invoke(null, asked);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException(error);
        }
    }

    /** Empties the player's inventory before the case's first step. */
    static void emptyInventory(Minecraft mc) {
        java.util.Arrays.fill(mc.player.inventory.items, null);
        java.util.Arrays.fill(mc.player.inventory.armor, null);
    }

    /**
     * Rewrites the trace's StationAPI stacks ({@code <path>/stationapi:id="ns:name"}) as {@code <path>/id="<name>"},
     * the item's translation key for its number and the stack's damage, as the original's trace writes them; and a
     * block entity's or entity's whole number the bridge moved ({@code Ids.before}) as the number asked.
     */
    public static void traced(String trace, java.util.function.BiFunction<Integer, Integer, String> itemName)
            throws IOException {
        if (trace == null) {
            return;
        }
        Path file = Paths.get(trace);
        List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
        Map<String, String> damage = new HashMap<>();
        for (String line : lines) {
            int eq = line.indexOf('=');
            if (eq > 0 && line.substring(0, eq).endsWith("/Damage")) {
                damage.put(line.substring(0, eq - 6), line.substring(eq + 1));
            }
        }
        Method get = null;
        Object registry = null;
        Method of = null;
        List<String> out = new ArrayList<>(lines.size());
        java.util.Set<String> named = new java.util.TreeSet<>();
        boolean changed = false;
        Method asked = bridgeIds("before");
        for (String line : lines) {
            Matcher m = STATION_ID.matcher(line);
            if (!m.matches()) {
                String moved = asked == null ? line : asked(line, asked);
                changed |= !moved.equals(line);
                out.add(moved);
                continue;
            }
            try {
                if (get == null) {
                    ClassLoader loader = Thread.currentThread().getContextClassLoader();
                    Class<?> items = Class.forName("net.modificationstation.stationapi.api.registry.ItemRegistry",
                            true, loader);
                    Class<?> identifier = Class.forName("net.modificationstation.stationapi.api.util.Identifier",
                            true, loader);
                    registry = items.getField("INSTANCE").get(null);
                    of = identifier.getMethod("of", String.class);
                    get = items.getMethod("get", identifier);
                }
                Object item = get.invoke(registry, of.invoke(null, m.group(3)));
                String prefix = m.group(1) + (m.group(2) == null ? "" : m.group(2));
                String typed = damage.getOrDefault(prefix, "0s");
                int dmg = Integer.parseInt(typed.replaceAll("\\D+$", ""));
                String name = item instanceof Item ? itemName.apply(((Item) item).id, dmg) : "?" + m.group(3);
                out.add(prefix + "id=\"" + name + "\"");
                if (item instanceof Item) {
                    named.add("item " + ((Item) item).id + ":" + dmg + " " + name);
                }
                changed = true;
            } catch (ReflectiveOperationException | LinkageError error) {
                out.add(line);
            }
        }
        if (changed) {
            Files.write(file, out, StandardCharsets.UTF_8);
        }
        Path ids = Paths.get(trace + ".ids");
        if (!named.isEmpty() && Files.exists(ids)) { // the numbers behind the names written here, as the trace's own
            named.addAll(Files.readAllLines(ids, StandardCharsets.UTF_8));
            Files.write(ids, named, StandardCharsets.UTF_8);
        }
    }
}
