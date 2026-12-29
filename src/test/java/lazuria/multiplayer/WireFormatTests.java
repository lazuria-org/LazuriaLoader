package lazuria.multiplayer;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.IntFunction;
import java.util.regex.Matcher;
import lazuria.core.net.SideFrame;
import lazuria.launch.LoginFeatures;
import lazuria.mods.stationapi.compat.guests.GuestStates;
import lazuria.multiplayer.rules.FieldValues;
import lazuria.tests.Formats;

/**
 * The host side channel, the side frame, the login features and the LAN announcement against their
 * formats ({@code src/multiplayer/formats}): each message written by the production writer reads back through the
 * format alone, and each message the format writes reads back through the production reader.
 */
public final class WireFormatTests {
    /** The field types of a mirrored block entity in these tests, by index. */
    private static final Class<?>[] FIELD_TYPES = {int.class, String.class, double.class, boolean.class};
    private static final IntFunction<Class<?>> TYPES = i -> FIELD_TYPES[i];

    private WireFormatTests() {
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    /** Every format names its writer and reader in files that hold them, and links a contract section that exists. */
    public static void testEveryFormatPointsAtItsCodeAndContract() throws IOException {
        Set<String> anchors = Formats.anchors(Paths.get("docs/reference/host-contract.md"));
        for (Formats.Format f : Formats.all()) {
            for (String role : new String[] {"writer", "reader"}) {
                String[] at = f.get(role).split(" ");
                String source = new String(Files.readAllBytes(Paths.get(at[0])), StandardCharsets.UTF_8);
                check(source.contains(" " + at[1] + "(") || source.contains(" " + at[1] + " "),
                        f.file + ": " + role + " " + at[1] + " not in " + at[0]);
            }
            String[] doc = f.get("doc").split("#");
            check(doc[0].equals("docs/reference/host-contract.md") && anchors.contains(doc[1]),
                    f.file + ": no contract section #" + doc[1]);
            check(f.get("versions").equals("1") && f.get("status").equals("stable"), f.file + ": versions 1, stable");
        }
    }

    /** Each kind the host writes has exactly one format message, and each host format message is a kind. */
    public static void testEveryHostKindHasOneFormat() throws Exception {
        Set<Integer> kinds = new TreeSet<>();
        for (Field field : HostWire.class.getFields()) {
            if (Modifier.isStatic(field.getModifiers()) && field.getType() == int.class && !field.getName().equals("VERSION")) {
                check(kinds.add(field.getInt(null)), "kind " + field.getName() + " reuses an id");
            }
        }
        Set<Integer> formats = new TreeSet<>();
        for (Formats.Format f : Formats.all()) {
            if (f.file.startsWith("host-")) {
                check(f.get("channel").equals("host.packet 209"), f.file + ": the host channel");
                for (Formats.Message m : f.messages) {
                    check(formats.add(m.kind), f.file + ": kind " + m.kind + " in two formats");
                }
            }
        }
        check(kinds.equals(formats), "kinds in HostWire " + kinds + ", in formats " + formats);
    }

    public static void testHostWriterMatchesItsFormats() throws Exception {
        for (Formats.Format f : Formats.all()) {
            if (!f.file.startsWith("host-")) {
                continue;
            }
            for (Formats.Message m : f.messages) {
                Map<String, Object> values = sample(m);
                try (DataInputStream in = SideFrame.inflate(write(m.name, values))) {
                    check(in.readByte() == m.kind, f.file + ": kind of " + m.name);
                    Map<String, Object> read = Formats.decode(m, in, TYPES);
                    Formats.drained(in, f.file + " " + m.name);
                    check(Formats.same(values, read), f.file + ": " + m.name + " wrote " + read + ", sample " + values);
                }
            }
        }
    }

    public static void testHostReaderMatchesItsFormats() throws Exception {
        for (Formats.Format f : Formats.all()) {
            if (!f.file.startsWith("host-")) {
                continue;
            }
            for (Formats.Message m : f.messages) {
                Map<String, Object> values = sample(m);
                byte[] payload = SideFrame.deflate(m.kind, out -> Formats.encode(m, values, out, TYPES));
                try (DataInputStream in = SideFrame.inflate(payload)) {
                    check(in.readByte() == m.kind, f.file + ": kind of " + m.name);
                    Map<String, Object> read = read(m.name, in);
                    Formats.drained(in, f.file + " " + m.name);
                    check(Formats.same(values, read), f.file + ": " + m.name + " read " + read + ", sample " + values);
                }
            }
        }
    }

    /** The format's sample, with the hello's version the one this loader speaks. */
    private static Map<String, Object> sample(Formats.Message m) {
        Map<String, Object> values = Formats.sample(m, TYPES);
        values.computeIfPresent("version", (k, v) -> HostWire.VERSION);
        return values;
    }

    /** The production writer of a message, from the sample's values. */
    @SuppressWarnings("unchecked")
    private static byte[] write(String message, Map<String, Object> v) throws IOException {
        switch (message) {
            case "roster":
                return HostWire.roster((String) v.get("names"), i(v, "places"));
            case "hello":
                return HostWire.hello((String) v.get("tables"));
            case "block-entity":
                return HostWire.blockEntity(i(v, "x"), i(v, "y"), i(v, "z"), (byte[]) v.get("nbt"));
            case "spawn":
                return HostWire.spawn(i(v, "id"), (byte[]) v.get("nbt"));
            case "entity-fields":
                return HostWire.entityFields(i(v, "id"), (byte[]) v.get("nbt"));
            case "menu":
                return HostWire.menu(i(v, "window"), (String) v.get("menu-class"), new int[] {i(v, "use-kind"),
                    i(v, "use-a"), i(v, "use-b"), i(v, "use-c")}, new Object[] {v.get("forge-mod"), i(v, "forge-id"),
                    i(v, "forge-x"), i(v, "forge-y"), i(v, "forge-z")});
            case "declare":
                return HostWire.declare(i(v, "window"), (String) v.get("menu-class"), i(v, "slots"));
            case "sound":
                return HostWire.sound((String) v.get("name"), i(v, "x") / 8.0, i(v, "y") / 8.0, i(v, "z") / 8.0,
                        (Float) v.get("volume"), (Float) v.get("pitch"));
            case "redraw":
                return HostWire.redraw(i(v, "x"), i(v, "y"), i(v, "z"));
            case "payload":
                return HostWire.payload((String) v.get("channel"), (byte[]) v.get("data"));
            case "menu-data":
                return SideFrame.deflate(HostWire.MENU_DATA, out -> HostWire.writeMenuData(out, i(v, "window"), i(v, "id"),
                        i(v, "value")));
            case "screen":
                return SideFrame.deflate(HostWire.SCREEN, out -> HostWire.writeScreenInput(out,
                        (String) v.get("screen-class"), i(v, "input"), new int[] {i(v, "number"), i(v, "a"), i(v, "b"), i(v, "c"),
                            i(v, "width"), i(v, "height")}));
            case "stack-data": {
                Map<Integer, byte[]> slots = new LinkedHashMap<>();
                for (Object o : (List<Object>) v.get("each")) {
                    Map<String, Object> row = (Map<String, Object>) o;
                    slots.put(i(row, "slot"), (byte[]) row.get("nbt"));
                }
                return SideFrame.deflate(HostWire.STACK_DATA, out -> HostWire.writeStackData(out, i(v, "window"), slots));
            }
            case "states": {
                List<int[]> entries = new ArrayList<>();
                for (Object o : (List<Object>) v.get("each")) {
                    Map<String, Object> row = (Map<String, Object>) o;
                    entries.add(new int[] {i(row, "x"), i(row, "y"), i(row, "z"), i(row, "id"), i(row, "state")});
                }
                return SideFrame.deflate(HostWire.STATES, out -> out.write(GuestStates.encode(entries)));
            }
            case "fields":
                return SideFrame.deflate(HostWire.FIELDS, out -> {
                    List<Object> rows = (List<Object>) v.get("each");
                    HostWire.writeFieldsHead(out, i(v, "x"), i(v, "y"), i(v, "z"), (String) v.get("class"), rows.size());
                    for (Object o : rows) {
                        Map<String, Object> row = (Map<String, Object>) o;
                        int index = i(row, "index");
                        out.writeShort(index);
                        Object value = row.get("value");
                        FieldValues.write(out, FIELD_TYPES[index], bits(value), value instanceof String ? (String) value : null);
                    }
                });
            default:
                throw new AssertionError("no writer for " + message);
        }
    }

    /** The production reader of a message, as the values the format names. */
    private static Map<String, Object> read(String message, DataInputStream in) throws IOException {
        Map<String, Object> v = new LinkedHashMap<>();
        switch (message) {
            case "roster":
                v.put("names", HostWire.readRoster(in));
                v.put("places", in.readInt());
                return v;
            case "hello":
                v.put("version", HostWire.VERSION);
                v.put("tables", HostWire.readHello(in));
                return v;
            case "block-entity":
                place(v, HostWire.readPlace(in));
                v.put("nbt", HostWire.readNbt(in));
                return v;
            case "entity-fields":
            case "spawn":
                v.put("id", in.readInt());
                v.put("nbt", HostWire.readNbt(in));
                return v;
            case "menu": {
                HostWire.Menu menu = new HostWire.Menu(in);
                v.put("window", menu.windowId);
                v.put("menu-class", menu.menuClass);
                String[] names = {"use-kind", "use-a", "use-b", "use-c"};
                String[] forge = {"forge-id", "forge-x", "forge-y", "forge-z"};
                for (int i = 0; i < 4; i++) {
                    v.put(names[i], menu.use[i]);
                    v.put(forge[i], menu.forge[i]);
                }
                v.put("forge-mod", menu.forgeMod);
                return v;
            }
            case "declare": {
                HostWire.Declare declare = new HostWire.Declare(in);
                v.put("window", declare.windowId);
                v.put("menu-class", declare.menuClass);
                v.put("slots", declare.slots);
                return v;
            }
            case "sound": {
                HostWire.Sound sound = new HostWire.Sound(in);
                v.put("name", sound.name);
                v.put("x", (int) (sound.x * 8));
                v.put("y", (int) (sound.y * 8));
                v.put("z", (int) (sound.z * 8));
                v.put("volume", sound.volume);
                v.put("pitch", sound.pitch);
                return v;
            }
            case "redraw":
                place(v, HostWire.readPlace(in));
                return v;
            case "payload": {
                HostWire.Payload payload = new HostWire.Payload(in);
                v.put("channel", payload.channel);
                v.put("data", payload.data);
                return v;
            }
            case "menu-data":
                for (String field : new String[] {"window", "id", "value"}) {
                    v.put(field, in.readInt());
                }
                return v;
            case "screen": {
                HostWire.ScreenInput input = new HostWire.ScreenInput(in);
                v.put("screen-class", input.screenClass);
                v.put("input", input.kind);
                v.put("number", input.number);
                v.put("a", input.a);
                v.put("b", input.b);
                v.put("c", input.c);
                v.put("width", input.width);
                v.put("height", input.height);
                return v;
            }
            case "stack-data": {
                v.put("window", in.readInt());
                List<Object> rows = new ArrayList<>();
                for (Map.Entry<Integer, byte[]> slot : HostWire.readStackData(in).entrySet()) {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("slot", slot.getKey());
                    row.put("nbt", slot.getValue());
                    rows.add(row);
                }
                v.put("count", rows.size());
                v.put("each", rows);
                return v;
            }
            case "states": {
                List<Object> rows = new ArrayList<>();
                for (int[] e : GuestStates.decode(in)) {
                    Map<String, Object> row = new LinkedHashMap<>();
                    place(row, e);
                    row.put("y", e[1]);
                    row.put("id", e[3]);
                    row.put("state", e[4]);
                    rows.add(row);
                }
                v.put("count", rows.size());
                v.put("each", rows);
                return v;
            }
            case "fields":
                return fields(in);
            default:
                throw new AssertionError("no reader for " + message);
        }
    }

    /** As the guest's mirror reads a fields message ({@code BlockEntityFields.apply}). */
    private static Map<String, Object> fields(DataInputStream in) throws IOException {
        Map<String, Object> v = new LinkedHashMap<>();
        place(v, HostWire.readPlace(in));
        v.put("class", in.readUTF());
        short count = in.readShort();
        v.put("count", count);
        List<Object> rows = new ArrayList<>();
        for (int n = 0; n < count; n++) {
            Map<String, Object> row = new LinkedHashMap<>();
            short index = in.readShort();
            row.put("index", index);
            row.put("value", FieldValues.read(in, FIELD_TYPES[index]));
            rows.add(row);
        }
        v.put("each", rows);
        return v;
    }

    private static void place(Map<String, Object> v, int[] at) {
        v.put("x", at[0]);
        v.put("y", (short) at[1]);
        v.put("z", at[2]);
    }

    private static int i(Map<String, Object> v, String key) {
        return ((Number) v.get(key)).intValue();
    }

    /** A field value as the mirror's snapshot keeps it: raw bits. */
    private static long bits(Object value) {
        if (value instanceof Boolean) {
            return (Boolean) value ? 1 : 0;
        } else if (value instanceof Double) {
            return Double.doubleToRawLongBits((Double) value);
        } else if (value instanceof Float) {
            return Float.floatToRawIntBits((Float) value);
        } else if (value instanceof Character) {
            return (Character) value;
        }
        return value instanceof Number ? ((Number) value).longValue() : 0;
    }

    public static void testSideFrameMatchesItsFormat() throws Exception {
        Formats.Message m = Formats.parse(Formats.DIR.resolve("side-frame.format")).message("frame");
        Map<String, Object> values = Formats.sample(m, TYPES);
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        SideFrame.writeBytes(new DataOutputStream(bytes), (byte[]) values.get("payload"));
        DataInputStream in = new DataInputStream(new java.io.ByteArrayInputStream(bytes.toByteArray()));
        check(Formats.same(values, Formats.decode(m, in, TYPES)), "a frame reads back through its format");
        Formats.drained(in, "side frame");
        for (int length : new int[] {-1, SideFrame.MAX + 1}) {
            ByteArrayOutputStream bad = new ByteArrayOutputStream();
            new DataOutputStream(bad).writeInt(length);
            try {
                SideFrame.readBytes(new DataInputStream(new java.io.ByteArrayInputStream(bad.toByteArray())), "frame");
                throw new AssertionError("a frame of " + length + " bytes is refused");
            } catch (IOException expected) {
                check(expected.getMessage().contains(String.valueOf(length)), "the refusal names the length");
            }
        }
    }

    public static void testASideFrameIsDeflatedAtTheFastestLevelAndReadsBack() throws Exception {
        byte[] payload = SideFrame.deflate(7, out -> {
            for (int i = 0; i < 32768; i++) {
                out.writeInt(i & 15);
                out.writeByte(i & 127);
                out.writeInt((i >> 7) & 15);
                out.writeShort(300 + (i >> 9) % 4);
                out.writeByte(i % 3);
            }
        });
        check((payload[0] & 0xFF) == 0x78 && (payload[1] & 0xFF) == 0x01,
                "deflated at the fastest level (zlib header 78 01)");
        try (DataInputStream in = SideFrame.inflate(payload)) {
            check(in.readByte() == 7, "the kind reads back");
            for (int i = 0; i < 32768; i++) {
                check(in.readInt() == (i & 15) && in.readByte() == (i & 127) && in.readInt() == ((i >> 7) & 15)
                        && in.readShort() == 300 + (i >> 9) % 4 && in.readByte() == i % 3, "entry " + i + " reads back");
            }
            check(in.read() == -1, "nothing after the body");
        }
    }

    public static void testLoginFeaturesMatchTheirFormat() throws Exception {
        Formats.Format f = Formats.parse(Formats.DIR.resolve("login-features.format"));
        Map<String, Integer> bits = new LinkedHashMap<>();
        for (String line : f.body) {
            String[] w = line.split(" ");
            if (w[0].equals("bits")) {
                check(w[1].equals("63..16") && w[2].equals("const")
                        && Long.parseLong(w[3], 16) == LoginFeatures.PREFIX >>> 16, "the prefix");
            } else if (w[0].equals("bit")) {
                bits.put(w[2], 1 << Integer.parseInt(w[1]));
            }
        }
        check(bits.get("wide-ids") == LoginFeatures.WIDE_IDS && bits.get("host-sync") == LoginFeatures.HOST_SYNC
                && bits.get("plan-query") == LoginFeatures.PLAN_QUERY
                && bits.get("mod-messages") == LoginFeatures.MOD_MESSAGES
                && bits.get("player-list") == LoginFeatures.PLAYER_LIST && bits.size() == 5, "the feature bits " + bits);
        long both = LoginFeatures.request(LoginFeatures.request(12345L, LoginFeatures.WIDE_IDS), LoginFeatures.HOST_SYNC);
        check(both == (LoginFeatures.PREFIX | 3), "a request replaces a plain seed and adds bits");
        check(!LoginFeatures.asked(3L, LoginFeatures.WIDE_IDS), "a seed without the prefix asks for nothing");
    }

    public static void testLanAnnouncementMatchesItsFormat() throws Exception {
        Formats.Format f = Formats.parse(Formats.DIR.resolve("lan-announce.format"));
        String pattern = f.body.get(0).replaceFirst("^pattern /", "").replaceFirst("/$", "").replace("\\/", "/");
        String text = HostWire.announcement("A world [x]", 25565);
        Matcher file = java.util.regex.Pattern.compile(pattern).matcher(text);
        Matcher code = HostWire.ANNOUNCEMENT.matcher(text);
        check(file.matches() && code.matches(), "the announcement matches the format and the reader: " + text);
        check(file.group(1).equals("A world [x]") && code.group(1).equals(file.group(1))
                && code.group(2).equals("25565") && file.group(2).equals("25565"), "motd and port");
    }
}
