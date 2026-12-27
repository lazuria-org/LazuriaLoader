package lazuli.loader.tests;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.IntFunction;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads the loader's wire formats ({@code src/multiplayer/formats/*.format}, grammar in that folder's README) and
 * encodes and decodes their binary messages on its own, from the grammar alone, so a test can hold the
 * production writer and reader to the file.
 */
public final class Formats {
    public static final Path DIR = Paths.get("src/multiplayer/formats");

    private Formats() {
    }

    /** One field: a name and a type, or an {@code each} over the fields below it. */
    public static final class Field {
        public final String name;
        public final String type;
        public final List<Field> each = new ArrayList<>();

        Field(String name, String type) {
            this.name = name;
            this.type = type;
        }
    }

    public static final class Message {
        public final int kind;
        public final String name;
        public final String direction;
        public final List<Field> fields = new ArrayList<>();

        Message(int kind, String name, String direction) {
            this.kind = kind;
            this.name = name;
            this.direction = direction;
        }
    }

    public static final class Format {
        public final String file;
        public final Map<String, String> head = new TreeMap<>();
        public final List<Message> messages = new ArrayList<>();
        public final List<String> body = new ArrayList<>();

        Format(String file) {
            this.file = file;
        }

        public String get(String key) {
            String value = head.get(key);
            RunTests.check(value != null, file + ": no '" + key + "' line");
            return value;
        }

        public Message message(String name) {
            for (Message m : messages) {
                if (m.name.equals(name)) {
                    return m;
                }
            }
            throw new AssertionError(file + ": no message " + name);
        }
    }

    private static final String[] HEAD = {"format", "status", "versions", "kind", "frame", "channel", "doc", "writer",
        "reader"};

    public static List<Format> all() throws IOException {
        List<Format> out = new ArrayList<>();
        try (java.util.stream.Stream<Path> files = Files.list(DIR)) {
            for (Path p : (Iterable<Path>) files.sorted()::iterator) {
                if (p.toString().endsWith(".format")) {
                    out.add(parse(p));
                }
            }
        }
        return out;
    }

    public static Format parse(Path path) throws IOException {
        Format f = new Format(path.getFileName().toString());
        Message message = null;
        Field each = null;
        for (String line : Files.readAllLines(path, StandardCharsets.UTF_8)) {
            if (line.trim().isEmpty() || line.startsWith("#")) {
                continue;
            }
            String[] w = line.trim().split("\\s+");
            int indent = line.length() - line.replaceAll("^\\s+", "").length();
            if (indent == 0 && java.util.Arrays.asList(HEAD).contains(w[0])) {
                f.head.put(w[0], line.substring(w[0].length()).trim());
            } else if (indent == 0 && w[0].equals("message")) {
                RunTests.check(w.length == 4, f.file + ": message <kind> <name> <direction>: " + line);
                message = new Message(w[1].equals("-") ? -1 : Integer.parseInt(w[1]), w[2], w[3]);
                f.messages.add(message);
                each = null;
            } else if (indent == 0) {
                f.body.add(line);
            } else {
                RunTests.check(message != null && w.length == 2, f.file + ": a field outside a message: " + line);
                Field field = new Field(w[0], w[1]);
                if (indent == 2 && w[0].equals("each")) {
                    each = field;
                    message.fields.add(field);
                } else if (indent == 2) {
                    each = null;
                    message.fields.add(field);
                } else {
                    RunTests.check(each != null && indent == 4, f.file + ": a nested field outside 'each': " + line);
                    each.each.add(field);
                }
            }
        }
        RunTests.check(path.getFileName().toString().equals(f.get("format") + ".format"), f.file + ": format name");
        return f;
    }

    /**
     * Sample values for a message, in wire order, distinct per field and away from zero, so a swapped or
     * dropped field shows. An {@code each} repeats twice; {@code fieldType} picks a field-value's type.
     */
    public static Map<String, Object> sample(Message m, IntFunction<Class<?>> fieldType) {
        return sample(m.fields, 1, 0, fieldType);
    }

    private static Map<String, Object> sample(List<Field> fields, int seed, int row, IntFunction<Class<?>> fieldType) {
        Map<String, Object> out = new LinkedHashMap<>();
        int n = seed;
        for (Field f : fields) {
            n++;
            if (f.name.equals("each")) {
                List<Object> rows = new ArrayList<>();
                for (int i = 0; i < 2; i++) {
                    rows.add(sample(f.each, n * 10 + i, i, fieldType));
                }
                Object count = out.get(f.type);
                out.put(f.type, count instanceof Short ? (Object) (short) 2 : (Object) 2);
                out.put("each", rows);
                continue;
            }
            Object v = f.type.equals("field-value") ? value(fieldType.apply(index(out)), n)
                    : f.name.equals("index") ? (Object) (short) row : value(f.type, n);
            out.put(f.name, v);
        }
        return out;
    }

    private static Object value(String type, int n) {
        switch (type) {
            case "i8": return (byte) -n;
            case "u8": return 200 + n % 50;
            case "bool": return true;
            case "i16": return (short) (-300 - n);
            case "u16": return 40000 + n;
            case "char": return (char) ('a' + n % 26);
            case "i32": return -70000 * n;
            case "i64": return -5000000000L * n;
            case "f32": return n + 0.25f;
            case "f64": return n + 0.125;
            case "utf": return "field-" + n + " é";
            case "bytes": return new byte[] {(byte) n, 0, (byte) -n};
            case "text": return "text " + n + "\né";
            default: throw new AssertionError("unknown type " + type);
        }
    }

    private static Object value(Class<?> t, int n) {
        String type = t == String.class ? "utf" : t == boolean.class ? "bool" : t == byte.class ? "i8"
                : t == short.class ? "i16" : t == char.class ? "char" : t == int.class ? "i32"
                : t == long.class ? "i64" : t == float.class ? "f32" : "f64";
        return value(type, n);
    }

    public static void encode(Message m, Map<String, Object> values, DataOutputStream out, IntFunction<Class<?>> fieldType)
            throws IOException {
        encode(m.fields, values, out, fieldType);
    }

    @SuppressWarnings("unchecked")
    private static void encode(List<Field> fields, Map<String, Object> values, DataOutputStream out,
            IntFunction<Class<?>> fieldType) throws IOException {
        for (Field f : fields) {
            if (f.name.equals("each")) {
                for (Object row : (List<Object>) values.get("each")) {
                    encode(f.each, (Map<String, Object>) row, out, fieldType);
                }
            } else if (f.type.equals("field-value")) {
                Object v = values.get(f.name);
                if (v instanceof String) {
                    out.writeBoolean(true);
                }
                write(out, v instanceof String ? "utf" : typeName(fieldType.apply(index(values))), v);
            } else {
                write(out, f.type, values.get(f.name));
            }
        }
    }

    private static int index(Map<String, Object> values) {
        return ((Number) values.get("index")).intValue();
    }

    private static String typeName(Class<?> t) {
        return t == boolean.class ? "bool" : t == byte.class ? "i8" : t == short.class ? "i16" : t == char.class
                ? "char" : t == int.class ? "i32" : t == long.class ? "i64" : t == float.class ? "f32" : "f64";
    }

    private static void write(DataOutputStream out, String type, Object v) throws IOException {
        switch (type) {
            case "i8": out.writeByte((Byte) v); break;
            case "u8": out.writeByte((Integer) v); break;
            case "bool": out.writeBoolean((Boolean) v); break;
            case "i16": out.writeShort((Short) v); break;
            case "u16": out.writeShort((Integer) v); break;
            case "char": out.writeChar((Character) v); break;
            case "i32": out.writeInt((Integer) v); break;
            case "i64": out.writeLong((Long) v); break;
            case "f32": out.writeInt(Float.floatToRawIntBits((Float) v)); break;
            case "f64": out.writeLong(Double.doubleToRawLongBits((Double) v)); break;
            case "utf": out.writeUTF((String) v); break;
            case "bytes": out.writeInt(((byte[]) v).length); out.write((byte[]) v); break;
            case "text": write(out, "bytes", ((String) v).getBytes(StandardCharsets.UTF_8)); break;
            default: throw new AssertionError("unknown type " + type);
        }
    }

    public static Map<String, Object> decode(Message m, DataInputStream in, IntFunction<Class<?>> fieldType)
            throws IOException {
        return decode(m.fields, in, fieldType);
    }

    private static Map<String, Object> decode(List<Field> fields, DataInputStream in, IntFunction<Class<?>> fieldType)
            throws IOException {
        Map<String, Object> out = new LinkedHashMap<>();
        for (Field f : fields) {
            if (f.name.equals("each")) {
                List<Object> rows = new ArrayList<>();
                int count = ((Number) out.get(f.type)).intValue();
                for (int i = 0; i < count; i++) {
                    rows.add(decode(f.each, in, fieldType));
                }
                out.put("each", rows);
            } else if (f.type.equals("field-value")) {
                Class<?> t = fieldType.apply(index(out));
                out.put(f.name, t == String.class ? (in.readBoolean() ? in.readUTF() : null) : read(in, typeName(t)));
            } else {
                out.put(f.name, read(in, f.type));
            }
        }
        return out;
    }

    private static Object read(DataInputStream in, String type) throws IOException {
        switch (type) {
            case "i8": return in.readByte();
            case "u8": return in.readUnsignedByte();
            case "bool": return in.readBoolean();
            case "i16": return in.readShort();
            case "u16": return in.readUnsignedShort();
            case "char": return in.readChar();
            case "i32": return in.readInt();
            case "i64": return in.readLong();
            case "f32": return Float.intBitsToFloat(in.readInt());
            case "f64": return Double.longBitsToDouble(in.readLong());
            case "utf": return in.readUTF();
            case "bytes": {
                int length = in.readInt();
                RunTests.check(length >= 0 && length <= 1 << 21, "bytes length " + length);
                byte[] raw = new byte[length];
                in.readFully(raw);
                return raw;
            }
            case "text": return new String((byte[]) read(in, "bytes"), StandardCharsets.UTF_8);
            default: throw new AssertionError("unknown type " + type);
        }
    }

    /** Deep equality of decoded values, byte arrays by content. */
    public static boolean same(Object a, Object b) {
        if (a instanceof byte[] && b instanceof byte[]) {
            return java.util.Arrays.equals((byte[]) a, (byte[]) b);
        }
        if (a instanceof Map && b instanceof Map) {
            Map<?, ?> x = (Map<?, ?>) a;
            Map<?, ?> y = (Map<?, ?>) b;
            if (!x.keySet().equals(y.keySet())) {
                return false;
            }
            for (Object k : x.keySet()) {
                if (!same(x.get(k), y.get(k))) {
                    return false;
                }
            }
            return true;
        }
        if (a instanceof List && b instanceof List) {
            List<?> x = (List<?>) a;
            List<?> y = (List<?>) b;
            boolean ok = x.size() == y.size();
            for (int i = 0; ok && i < x.size(); i++) {
                ok = same(x.get(i), y.get(i));
            }
            return ok;
        }
        return java.util.Objects.equals(a, b);
    }

    /** Fails unless the stream is used up: a writer that adds a field the format lacks shows here. */
    public static void drained(DataInputStream in, String what) throws IOException {
        RunTests.check(in.read() == -1, what + ": bytes left after the format's last field");
    }

    /** The anchors of a Markdown page's headings, GitHub style. */
    public static java.util.Set<String> anchors(Path page) throws IOException {
        java.util.Set<String> out = new java.util.HashSet<>();
        Pattern heading = Pattern.compile("^#{1,6} (.*)$");
        for (String line : Files.readAllLines(page, StandardCharsets.UTF_8)) {
            Matcher m = heading.matcher(line);
            if (m.matches()) {
                out.add(m.group(1).trim().toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9 -]", "")
                        .replace(' ', '-'));
            }
        }
        return out;
    }
}
