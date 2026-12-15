package lazuli.loader.launch;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Which classes of a blocked copy an archive's code needs (loader/docs/RESOLVER.md, "The same mod"): each field,
 * method and class reference of its methods, read from the bytecode. A reference the code reaches only under
 * {@code isModLoaded("<mod class>")} (its branch, a flag stored from it, the rest of a method that returns when it
 * answers false) or inside a catch of a linkage error is soft: the code never runs it without the copy. A class the
 * archive's start reaches (its mod classes and the game classes it replaces, then each class their code names out
 * of such guards) with a hard reference needs the copy; one only a guarded reference reaches does not.
 */
final class ResolveRefs {
    /** The outcome: the first hard reference ({@code from}, {@code to}), and the soft ones' guards. */
    static final class Found {
        String[] hard;
        final TreeSet<String> soft = new TreeSet<>();
    }

    private ResolveRefs() {
    }

    /** The archive's references into {@code only}, the classes only blocked archives of its family define. */
    static Found hardReference(Path gameDir, ResolveModFiles file, Set<String> only) throws IOException {
        Map<String, ResolveCode> codes = new HashMap<>();
        Map<String, String> flags = new HashMap<>();
        try (ZipFile zip = new ZipFile(gameDir.resolve(file.archive).toFile())) {
            for (int pass = 0; pass < 2; pass++) { // the first pass finds the flags stored from isModLoaded
                for (String type : file.classes) {
                    ZipEntry entry = zip.getEntry(type + ".class");
                    if (entry == null) {
                        continue;
                    }
                    try (InputStream in = zip.getInputStream(entry)) {
                        ResolveCode code = ResolveCode.read(new DataInputStream(in), only, file.classes, flags);
                        codes.put(type, code);
                    } catch (java.io.EOFException | RuntimeException cut) {
                        codes.put(type, new ResolveCode()); // no class file: the game could not load it either
                    }
                }
            }
        }
        Set<String> reached = new HashSet<>();
        ArrayDeque<String> queue = new ArrayDeque<>();
        boolean starts = file.classes.stream().anyMatch(t -> file.entryClasses.contains(t) || game(t));
        file.classes.stream().filter(t -> !starts || file.entryClasses.contains(t) || game(t)).forEach(queue::add);
        while (!queue.isEmpty()) {
            String type = queue.poll();
            if (reached.add(type) && codes.containsKey(type)) {
                codes.get(type).names.stream().filter(file.classes::contains).forEach(queue::add);
            }
        }
        Found out = new Found();
        for (Map.Entry<String, ResolveCode> c : codes.entrySet()) {
            for (String[] ref : c.getValue().refs) {
                if (ref[1] == null && reached.contains(c.getKey())) {
                    out.hard = out.hard == null || c.getKey().compareTo(out.hard[0]) < 0 ? new String[] {c.getKey(),
                            ref[0]} : out.hard;
                } else {
                    out.soft.add(ref[0].replace('/', '.') + (ref[1] != null ? " only " + ref[1]
                            : " only from classes the start does not reach (" + c.getKey().replace('/', '.') + ")"));
                }
            }
        }
        return out;
    }

    /** How many fields and methods the archive's class declares; 0 without it. */
    static int members(Path gameDir, String archive, String type) throws IOException {
        try (ZipFile zip = new ZipFile(gameDir.resolve(archive).toFile())) {
            ZipEntry entry = zip.getEntry(type + ".class");
            if (entry == null) {
                return 0;
            }
            try (DataInputStream in = new DataInputStream(zip.getInputStream(entry))) {
                in.skipBytes(8);
                int pool = in.readUnsignedShort();
                for (int i = 1; i < pool; i++) {
                    int tag = in.readUnsignedByte();
                    if (tag == 1) {
                        in.skipBytes(in.readUnsignedShort());
                    } else {
                        in.skipBytes(tag == 7 || tag == 8 || tag == 16 || tag == 19 || tag == 20 ? 2 : tag == 15 ? 3
                                : tag == 5 || tag == 6 ? 8 : 4);
                        i += tag == 5 || tag == 6 ? 1 : 0;
                    }
                }
                in.skipBytes(6);
                in.skipBytes(2 * in.readUnsignedShort());
                int fields = in.readUnsignedShort();
                for (int f = 0; f < fields; f++) {
                    in.skipBytes(6);
                    for (int a = in.readUnsignedShort(); a > 0; a--) {
                        in.skipBytes(2);
                        in.skipBytes(in.readInt());
                    }
                }
                return fields + in.readUnsignedShort();
            }
        } catch (java.io.EOFException | java.util.zip.ZipException cut) {
            return 0;
        }
    }

    private static boolean game(String type) {
        return type.matches("[a-z]{1,3}(\\$.*)?") || type.startsWith("net/minecraft/");
    }
}
