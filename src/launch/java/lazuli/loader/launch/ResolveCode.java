package lazuli.loader.launch;

import java.io.DataInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * One class file's code as the same-mod rule reads it ({@link ResolveRefs}): the classes of its own archive it names
 * out of any guard, and each reference into the classes only blocked archives define with the guard it sits under,
 * if any: a branch, a flag or the rest of a method behind a check that a blocked class is there
 * ({@code isModLoaded} of a mod class, a helper given its name), a catch of a linkage error, or a class whose boolean
 * method answers such a check (a compat patcher's {@code shouldApply}).
 */
final class ResolveCode {
    /** The catches that take a missing class or member. */
    private static final Set<String> LINKAGE = new HashSet<>(Arrays.asList("java/lang/Throwable", "java/lang/Error",
            "java/lang/LinkageError", "java/lang/NoClassDefFoundError", "java/lang/NoSuchFieldError",
            "java/lang/NoSuchMethodError", "java/lang/IncompatibleClassChangeError"));
    /** Length of each opcode below 0xca; 0 for the variable ones (switches, {@code wide}). */
    private static final byte[] LENGTH = new byte[0xca];

    static {
        Arrays.fill(LENGTH, (byte) 1);
        for (int op : new int[] {0x10, 0x12, 0x15, 0x16, 0x17, 0x18, 0x19, 0x36, 0x37, 0x38, 0x39, 0x3a, 0xa9, 0xbc}) {
            LENGTH[op] = 2;
        }
        for (int op = 0x99; op <= 0xa8; op++) {
            LENGTH[op] = 3;
        }
        for (int op : new int[] {0x11, 0x13, 0x14, 0x84, 0xb2, 0xb3, 0xb4, 0xb5, 0xb6, 0xb7, 0xb8, 0xbb, 0xbd, 0xc0,
                0xc1, 0xc6, 0xc7}) {
            LENGTH[op] = 3;
        }
        LENGTH[0xc5] = 4;
        LENGTH[0xb9] = 5;
        LENGTH[0xba] = 5;
        LENGTH[0xc8] = 5;
        LENGTH[0xc9] = 5;
        LENGTH[0xaa] = 0;
        LENGTH[0xab] = 0;
        LENGTH[0xc4] = 0;
    }


    /** The classes of the archive the code names out of guards (its parents included). */
    final Set<String> names = new HashSet<>();
    /** Each reference into a blocked class: the class, and the guard it sits under (null: none). */
    final List<String[]> refs = new ArrayList<>();

    static ResolveCode read(DataInputStream in, Set<String> only, Set<String> own, Map<String, String> flags)
            throws IOException {
        ResolveCode code = new ResolveCode();
        if (in.readInt() != 0xCAFEBABE) {
            return code;
        }
        in.readInt();
        int count = in.readUnsignedShort();
        Object[] pool = new Object[count];
        int[][] links = new int[count][];
        byte[] tags = new byte[count];
        for (int i = 1; i < count; i++) {
            int tag = in.readUnsignedByte();
            tags[i] = (byte) tag;
            if (tag == 1) {
                pool[i] = in.readUTF();
            } else if (tag == 7 || tag == 8 || tag == 16 || tag == 19 || tag == 20) {
                links[i] = new int[] {in.readUnsignedShort()};
            } else if (tag == 5 || tag == 6) {
                in.readLong();
                i++;
            } else if (tag == 15) {
                in.skipBytes(3);
            } else {
                links[i] = new int[] {in.readUnsignedShort(), in.readUnsignedShort()};
            }
        }
        in.skipBytes(2);
        String self = (String) pool[links[in.readUnsignedShort()][0]];
        // a class one of whose boolean methods answers a check that a blocked class is there (a compat patcher's
        // shouldApply) runs its other code only when that answer is true
        String answers = flags.get("answers " + self);
        int parent = in.readUnsignedShort();
        if (parent != 0) {
            code.names.add((String) pool[links[parent][0]]);
        }
        int interfaces = in.readUnsignedShort();
        for (int i = 0; i < interfaces; i++) {
            code.names.add((String) pool[links[in.readUnsignedShort()][0]]);
        }
        skipMembers(in);
        int methods = in.readUnsignedShort();
        for (int m = 0; m < methods; m++) {
            in.skipBytes(2);
            String method = pool[in.readUnsignedShort()] + (String) pool[in.readUnsignedShort()];
            int attributes = in.readUnsignedShort();
            for (int a = 0; a < attributes; a++) {
                String name = (String) pool[in.readUnsignedShort()];
                int length = in.readInt();
                if (!"Code".equals(name)) {
                    in.skipBytes(length);
                    continue;
                }
                in.skipBytes(4);
                byte[] bytes = new byte[in.readInt()];
                in.readFully(bytes);
                int[][] catches = new int[in.readUnsignedShort()][];
                for (int t = 0; t < catches.length; t++) {
                    catches[t] = new int[] {in.readUnsignedShort(), in.readUnsignedShort(), in.readUnsignedShort(),
                            in.readUnsignedShort()};
                }
                skipAttributes(in);
                Method walked = new Method(bytes, pool, links, tags, catches);
                if (answers != null) {
                    walked.spans.add(new Object[] {0, bytes.length, "in " + self.replace('/', '.')
                            + ", whose check that " + answers.replace('/', '.') + " is there comes first"});
                }
                String answer = walked.walk(code, only, own, flags);
                if (answer != null && method.endsWith("()Z")) {
                    flags.put("answers " + self, answer);
                }
            }
        }
        return code;
    }

    /** One method's code walked once: its references and the spans its guards cover. */
    private static final class Method {
        final byte[] bytes;
        final Object[] pool;
        final int[][] links;
        final byte[] tags;
        final int[][] catches;
        /** Start, end (exclusive) and the guard's text of each guarded span. */
        final List<Object[]> spans = new ArrayList<>();

        Method(byte[] bytes, Object[] pool, int[][] links, byte[] tags, int[][] catches) {
            this.bytes = bytes;
            this.pool = pool;
            this.links = links;
            this.tags = tags;
            this.catches = catches;
            for (int[] c : catches) {
                String type = c[3] == 0 ? null : (String) pool[links[c[3]][0]];
                if (LINKAGE.contains(type)) {
                    spans.add(new Object[] {c[0], c[1], "inside a catch of " + type.replace('/', '.')});
                }
            }
        }

        /** Walks the code; returns the blocked class whose check the method returns, if it does. */
        String walk(ResolveCode code, Set<String> only, Set<String> own, Map<String, String> flags) {
            String answer = null;
            String loaded = null; // the mod class the value on the stack says is loaded
            String last = null; // the string the instruction before pushed
            String before = null; // the string pushed right before that one
            for (int pc = 0; pc < bytes.length;) {
                int op = bytes[pc] & 255;
                int index = op == 0x12 ? bytes[pc + 1] & 255 : pc + 2 < bytes.length ? u2(pc + 1) : 0;
                int next = pc + length(op, pc);
                String guard = guard(pc);
                String text = op == 0x12 || op == 0x13 ? string(index) : null;
                String type = op >= 0xb2 && op <= 0xb9 ? owner(index) : op == 0xbb || op == 0xbd || op == 0xc0
                        || op == 0xc1 || op == 0xc5 || (op == 0x12 || op == 0x13) && tags[index] == 7
                                ? element((String) pool[links[index][0]]) : null;
                if (type != null && only.contains(type)) {
                    code.refs.add(new String[] {type, guard});
                } else if (text != null && only.contains(text.replace('.', '/'))) {
                    code.refs.add(new String[] {text.replace('.', '/'), guard != null ? guard : "by its name"});
                }
                String named = text == null ? type : text.replace('.', '/');
                if (named != null && guard == null && own.contains(named)) {
                    code.names.add(named);
                }
                String member = op >= 0xb2 && op <= 0xb9 ? (String) pool[links[links[index][1]][0]] : null;
                String desc = op >= 0xb2 && op <= 0xb9 ? (String) pool[links[links[index][1]][1]] : "";
                if (op == 0xb8 && before != null && desc.startsWith("(Ljava/lang/String;Ljava/lang/String;)") && slashed(last, only)) {
                    flags.put("key " + before, last.replace('.', '/')); // a key the code pairs with a blocked class
                }
                if (op == 0xb8 && desc.startsWith("(Ljava/lang/String;") && desc.endsWith(")Z") && last != null) {
                    // a check that a class is there (isModLoaded, a helper): of a || b, the one naming a blocked class
                    String asked = slashed(last, only) ? last.replace('.', '/') : flags.get("key " + last);
                    loaded = loaded != null && only.contains(loaded) || asked == null ? loaded : asked;
                } else if ((op == 0xb2 || op == 0xb4) && flags.containsKey(owner(index) + "." + member)) {
                    loaded = flags.get(owner(index) + "." + member);
                } else if (loaded != null && (op == 0xb3 || op == 0xb5) && desc.equals("Z")) {
                    flags.put(owner(index) + "." + member, loaded);
                    loaded = null;
                } else if (loaded != null && (op == 0x99 || op == 0x9a)) {
                    int target = pc + (short) u2(pc + 1);
                    int[] span = op == 0x99 ? new int[] {next, target} : returns(next) ? new int[] {target,
                            bytes.length} : null;
                    // a guard holds only when it asks for a class of the blocked copy: that answer is false
                    if (span != null && span[1] > span[0] && only.contains(loaded)) {
                        spans.add(new Object[] {span[0], span[1], "under a check that " + loaded.replace('/', '.')
                                + " is there"});
                    }
                } else if (op == 0xac && loaded != null && only.contains(loaded)) {
                    answer = loaded;
                } else if (op == 0xb8 && desc.equals("(Ljava/lang/String;)Ljava/lang/String;")) {
                    text = last; // a name passed through a helper (InfSprites' workspaceFriendly) is still the name
                } else if (op != 0x12 && op != 0x13 && op != 0x03 && op != 0x04 && op != 0xa7) {
                    loaded = null; // the ask's answer is gone: anything but a boolean expression's own steps
                }
                before = op == 0x12 || op == 0x13 ? last : null;
                last = text;
                pc = next;
            }
            return answer;
        }

        private static boolean slashed(String text, Set<String> only) {
            return text != null && only.contains(text.replace('.', '/'));
        }

        /** Whether the code at {@code pc} returns or throws at once, a constant pushed first at most. */
        private boolean returns(int pc) {
            int op = pc < bytes.length ? bytes[pc] & 255 : 0;
            int after = op >= 0x01 && op <= 0x0f ? pc + 1 : op == 0x10 || op == 0x12 ? pc + 2 : pc;
            int end = after < bytes.length ? bytes[after] & 255 : 0;
            return end >= 0xac && end <= 0xb1 || end == 0xbf;
        }

        private String guard(int pc) {
            for (Object[] span : spans) {
                if (pc >= (Integer) span[0] && pc < (Integer) span[1]) {
                    return (String) span[2];
                }
            }
            return null;
        }

        private String owner(int index) {
            return element((String) pool[links[links[index][0]][0]]);
        }

        private String string(int index) {
            return tags[index] == 8 ? (String) pool[links[index][0]] : null;
        }

        private int length(int op, int pc) {
            if (op == 0xc4) {
                return (bytes[pc + 1] & 255) == 0x84 ? 6 : 4;
            }
            if (op == 0xaa || op == 0xab) {
                int at = (pc + 4) & ~3;
                int n = op == 0xaa ? u4(at + 8) - u4(at + 4) + 1 : u4(at + 4);
                return at - pc + (op == 0xaa ? 12 + 4 * n : 8 + 8 * n);
            }
            return op < LENGTH.length ? LENGTH[op] : 1;
        }

        private int u2(int at) {
            return (bytes[at] & 255) << 8 | bytes[at + 1] & 255;
        }

        private int u4(int at) {
            return u2(at) << 16 | u2(at + 2);
        }
    }

    /** The class an array type holds, or the type itself. */
    private static String element(String type) {
        String out = type.replaceFirst("^\\[+", "");
        return out.startsWith("L") && out.endsWith(";") ? out.substring(1, out.length() - 1) : out;
    }

    private static void skipMembers(DataInputStream in) throws IOException {
        int members = in.readUnsignedShort();
        for (int i = 0; i < members; i++) {
            in.skipBytes(6);
            skipAttributes(in);
        }
    }

    private static void skipAttributes(DataInputStream in) throws IOException {
        int attributes = in.readUnsignedShort();
        for (int a = 0; a < attributes; a++) {
            in.skipBytes(2);
            in.skipBytes(in.readInt());
        }
    }
}
