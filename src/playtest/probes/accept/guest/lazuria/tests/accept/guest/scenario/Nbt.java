package lazuria.tests.accept.guest.scenario;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Save data as the trace writes it: NBT bytes (the format both games share; 1.2.5 adds the int array) flattened to
 * one {@code path=value} line per leaf, keys sorted, values typed ({@code 8b}, {@code 3s}, {@code 1.5f}, ...). What
 * differs between the two games only by where the scene stands is made relative: an integer or double named {@code x},
 * {@code y} or {@code z} at any depth and an entity's {@code Pos} count from the scenario's origin, and an item stack's id (a compound with
 * {@code id}, {@code Count} and {@code Damage}) is written as the item's translation key.
 */
final class Nbt {
    private final Game game;
    private final int[] origin;
    /** Each item named so far, by {@code item <id>:<damage>}: the trace's names back to the game's numbers. */
    final Map<String, String> names = new TreeMap<>();

    Nbt(Game game, int[] origin) {
        this.game = game;
        this.origin = origin;
    }

    /** The flattened leaves of the save data, in path order. */
    Map<String, String> flatten(byte[] data) {
        Map<String, String> out = new TreeMap<>();
        try {
            DataInputStream in = new DataInputStream(new ByteArrayInputStream(data));
            byte type = in.readByte();
            in.readUTF();
            Object root = read(type, in);
            walk("", root, out, true);
        } catch (IOException error) {
            out.put("!unreadable", error.toString());
        }
        return out;
    }

    private static Object read(byte type, DataInputStream in) throws IOException {
        switch (type) {
            case 1: return in.readByte() + "b";
            case 2: return in.readShort() + "s";
            case 3: return in.readInt() + "i";
            case 4: return in.readLong() + "l";
            case 5: return in.readFloat() + "f";
            case 6: return in.readDouble() + "d";
            case 7: {
                byte[] bytes = new byte[in.readInt()];
                in.readFully(bytes);
                StringBuilder hex = new StringBuilder("0x");
                for (byte b : bytes) {
                    hex.append(String.format("%02x", b));
                }
                return hex.toString();
            }
            case 8: return "\"" + in.readUTF() + "\"";
            case 9: {
                byte inner = in.readByte();
                int size = in.readInt();
                List<Object> list = new ArrayList<>();
                for (int i = 0; i < size; i++) {
                    list.add(read(inner, in));
                }
                return list;
            }
            case 10: {
                Map<String, Object> compound = new TreeMap<>();
                for (byte inner = in.readByte(); inner != 0; inner = in.readByte()) {
                    String name = in.readUTF();
                    compound.put(name, read(inner, in));
                }
                return compound;
            }
            case 11: {
                int size = in.readInt();
                StringBuilder ints = new StringBuilder("[I;");
                for (int i = 0; i < size; i++) {
                    ints.append(i == 0 ? "" : ",").append(in.readInt());
                }
                return ints.append(']').toString();
            }
            default: throw new IOException("NBT type " + type);
        }
    }

    @SuppressWarnings("unchecked")
    private void walk(String path, Object value, Map<String, String> out, boolean top) {
        if (value instanceof Map) {
            Map<String, Object> compound = (Map<String, Object>) value;
            if (compound.isEmpty()) {
                out.put(path, "{}");
            }
            boolean stack = compound.get("id") instanceof String && ((String) compound.get("id")).endsWith("s")
                    && compound.containsKey("Count") && compound.containsKey("Damage");
            for (Map.Entry<String, Object> entry : compound.entrySet()) {
                String key = path.isEmpty() ? entry.getKey() : path + "/" + entry.getKey();
                Object v = entry.getValue();
                if (stack && entry.getKey().equals("id")) {
                    String name = game.itemName(number(v), number(compound.get("Damage")));
                    names.put("item " + number(v) + ":" + number(compound.get("Damage")), name);
                    v = "\"" + name + "\"";
                } else if (v instanceof String && axis(entry.getKey()) >= 0
                        && (entry.getKey().length() == 1 || !v.equals("0i"))) { // a mod's 0: no place set
                    v = place((String) v, axis(entry.getKey()));
                } else if (entry.getKey().equals("Pos") && v instanceof List && ((List<Object>) v).size() == 3
                        && String.valueOf(((List<Object>) v).get(0)).endsWith("d")) { // an entity's, or a mod's part's
                    v = relative((List<Object>) v);
                }
                walk(key, v, out, false);
            }
        } else if (value instanceof List) {
            List<Object> list = (List<Object>) value;
            if (list.isEmpty()) {
                out.put(path, "[]");
            }
            for (int i = 0; i < list.size(); i++) {
                walk(path + "/" + i, list.get(i), out, false);
            }
        } else {
            out.put(path, String.valueOf(value));
        }
    }

    /**
     * The axis a key names a place on ({@code x}; a mod's {@code xMin}, {@code targetX}, {@code XPosition},
     * {@code xCoord}, {@code headPosX}), or -1, at any depth: a place is written from the scenario's origin, which
     * each game finds anew.
     */
    static int axis(String key) {
        java.util.regex.Matcher m = PLACE.matcher(key);
        if (!m.matches()) {
            return -1;
        }
        String letter = m.group(1) != null ? m.group(1) : m.group(2) != null ? m.group(2) : m.group(3) != null
                ? m.group(3) : m.group(4);
        return "xyz".indexOf(Character.toLowerCase(letter.charAt(0)));
    }

    private static final java.util.regex.Pattern PLACE = java.util.regex.Pattern.compile(
            "([xyz])(?:Min|Max|Coord)?|target([XYZ])|([XYZ])Position|(?:head)?Pos([XYZ])");

    private String place(String v, int axis) {
        if (v.endsWith("i")) {
            return "~" + (number(v) - origin[axis]) + "i";
        }
        if (v.endsWith("d")) {
            return String.format(java.util.Locale.ROOT, "~%.4fd", Double.parseDouble(v.substring(0, v.length() - 1))
                    - origin[axis]);
        }
        return v;
    }

    private List<Object> relative(List<Object> pos) {
        List<Object> out = new ArrayList<>();
        for (int i = 0; i < pos.size() && i < 3; i++) {
            String v = (String) pos.get(i);
            double d = Double.parseDouble(v.substring(0, v.length() - 1)) - origin[i];
            out.add(String.format(java.util.Locale.ROOT, "~%.4fd", d));
        }
        return out;
    }

    private static int number(Object typed) {
        String v = String.valueOf(typed);
        return Integer.parseInt(v.substring(0, v.length() - 1));
    }
}
