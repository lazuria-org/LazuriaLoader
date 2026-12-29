package lazuria.launch;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * What one class file names: each class, member, text and number in its constants and each member it declares. Two
 * copies of a class are compared by it: what a mod's copy names and the game's does not is what the mod added.
 */
final class ClassNames {
    /** Every name, with its kind in front. */
    final Set<String> all = new HashSet<>();
    /** The classes among them. */
    final Set<String> classes = new HashSet<>();
    /** The members it declares, each name with its descriptor. */
    final Set<String> members = new HashSet<>();
    /** The members of other classes it uses: the class, a line end, the name with its descriptor. */
    final Set<String> uses = new HashSet<>();
    String parent = "";

    static final class Broken extends IOException {
        private static final long serialVersionUID = 1L;

        Broken(ZipFile zip, ZipEntry entry, Exception cause) {
            super(new java.io.File(zip.getName()).getName() + "!" + entry.getName(), cause);
        }
    }

    /** Match ModArchives.baseMod125 without loading a mod or requiring ASM in the standalone launch JAR. */
    static boolean era125(ZipFile zip, ZipEntry entry) throws IOException {
        boolean load = false;
        boolean version = false;
        for (int depth = 0; entry != null && depth < 16; depth++) {
            ClassNames type;
            try {
                type = read(Resolve.text(zip, entry).getBytes(java.nio.charset.StandardCharsets.ISO_8859_1));
                if (type.parent.isEmpty()) {
                    throw new IOException("missing class header");
                }
            } catch (IOException | RuntimeException invalid) {
                throw new Broken(zip, entry, invalid);
            }
            load |= type.members.contains("load()V");
            version |= type.members.contains("getVersion()Ljava/lang/String;");
            entry = zip.getEntry(type.parent + ".class");
        }
        return load && version;
    }

    /** The super class and interfaces a class file names, read from its header. */
    static List<String> supers(DataInputStream in) throws IOException {
        List<String> out = new ArrayList<>();
        if (in.readInt() != 0xCAFEBABE) {
            return out;
        }
        in.readInt();
        int count = in.readUnsignedShort();
        String[] utf8 = new String[count];
        int[] classIndex = new int[count];
        for (int i = 1; i < count; i++) {
            int tag = in.readUnsignedByte();
            if (tag == 1) {
                utf8[i] = in.readUTF();
            } else if (tag == 7) {
                classIndex[i] = in.readUnsignedShort();
            } else if (tag == 5 || tag == 6) {
                in.readLong();
                i++;
            } else {
                in.skipBytes(tag == 15 ? 3 : tag == 8 || tag == 16 || tag == 19 || tag == 20 ? 2 : 4);
            }
        }
        in.readUnsignedShort();
        in.readUnsignedShort();
        int parent = in.readUnsignedShort();
        if (parent != 0) {
            out.add(utf8[classIndex[parent]]);
        }
        int interfaces = in.readUnsignedShort();
        for (int i = 0; i < interfaces; i++) {
            out.add(utf8[classIndex[in.readUnsignedShort()]]);
        }
        return out;
    }

    static ClassNames read(byte[] file) throws IOException {
        ClassNames out = new ClassNames();
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(file));
        if (file.length < 10 || in.readInt() != 0xCAFEBABE) {
            return out;
        }
        in.readInt();
        int count = in.readUnsignedShort();
        String[] text = new String[count];
        int[][] links = new int[count][];
        int[] tags = new int[count];
        for (int i = 1; i < count; i++) {
            int tag = tags[i] = in.readUnsignedByte();
            if (tag == 1) {
                text[i] = in.readUTF();
            } else if (tag == 5 || tag == 6) {
                out.all.add("number " + tag + ' ' + in.readLong());
                i++;
            } else if (tag == 3 || tag == 4) {
                out.all.add("number " + tag + ' ' + in.readInt());
            } else if (tag == 7 || tag == 8 || tag == 16 || tag == 19 || tag == 20) {
                links[i] = new int[] {in.readUnsignedShort()};
            } else if (tag == 15) {
                in.skipBytes(3);
            } else {
                links[i] = new int[] {in.readUnsignedShort(), in.readUnsignedShort()};
            }
        }
        for (int i = 1; i < count; i++) {
            if (tags[i] == 7) {
                String name = text[links[i][0]];
                out.all.add("class " + name);
                out.classes.add(name.startsWith("[") ? name.replaceAll("^\\[+L?|;$", "") : name);
            } else if (tags[i] == 8) {
                out.all.add("text " + text[links[i][0]]);
            } else if (tags[i] >= 9 && tags[i] <= 11) {
                int[] member = links[links[i][1]];
                out.all.add("use " + text[links[links[i][0]][0]] + '.' + text[member[0]] + text[member[1]]);
                out.uses.add(text[links[links[i][0]][0]] + '\n' + text[member[0]] + text[member[1]]);
            }
        }
        in.readUnsignedShort();
        in.readUnsignedShort();
        int parent = in.readUnsignedShort();
        out.parent = parent == 0 ? "" : text[links[parent][0]];
        in.skipBytes(2 * in.readUnsignedShort());
        for (String kind : Arrays.asList("field ", "method ")) {
            for (int members = in.readUnsignedShort(); members > 0; members--) {
                in.readUnsignedShort();
                String name = text[in.readUnsignedShort()];
                String type = text[in.readUnsignedShort()];
                out.all.add(kind + name + ' ' + type);
                out.members.add(name + type);
                for (int attributes = in.readUnsignedShort(); attributes > 0; attributes--) {
                    in.readUnsignedShort();
                    for (int left = in.readInt(); left > 0; ) {
                        int skipped = in.skipBytes(left);
                        if (skipped == 0) {
                            throw new java.io.EOFException("truncated class attribute");
                        }
                        left -= skipped;
                    }
                }
            }
        }
        return out;
    }
}
