package lazuli.loader.adapter.stationapi.bridge;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * A Tiny v2 mapping file: classes with their fields and methods, one name per namespace column.
 * Parameters, locals and comments are skipped. Escaped names are refused.
 */
public final class TinyFile {
    /** A field ({@code f}) or method ({@code m}) row; the descriptor is in the first namespace. */
    public static final class Member {
        public final char kind;
        public final String desc;
        private final String[] names;

        Member(char kind, String desc, String[] names) {
            this.kind = kind;
            this.desc = desc;
            this.names = names;
        }

        /** The name in a column, or "" when the row leaves that column empty. */
        public String name(int column) {
            return column < names.length ? names[column] : "";
        }
    }

    /** A class row and its member rows. */
    public static final class Type {
        private final String[] names;
        public final List<Member> members = new ArrayList<>();

        Type(String[] names) {
            this.names = names;
        }

        public String name(int column) {
            return column < names.length ? names[column] : "";
        }
    }

    public final List<String> namespaces;
    public final List<Type> types;

    private TinyFile(List<String> namespaces, List<Type> types) {
        this.namespaces = Collections.unmodifiableList(namespaces);
        this.types = Collections.unmodifiableList(types);
    }

    /** The column of a namespace; fails when the file has no such namespace. */
    public int column(String namespace) {
        int column = namespaces.indexOf(namespace);
        if (column < 0) {
            throw new BridgeException("mappings have no namespace " + namespace + ": " + namespaces);
        }
        return column;
    }

    public static TinyFile parse(String text) {
        String[] lines = text.split("\r?\n");
        String[] header = lines.length == 0 ? new String[0] : lines[0].split("\t", -1);
        if (header.length < 5 || !header[0].equals("tiny") || !header[1].equals("2")) {
            throw new BridgeException("not a Tiny v2 file");
        }
        List<String> namespaces = new ArrayList<>(Arrays.asList(header).subList(3, header.length));
        List<Type> types = new ArrayList<>();
        Type current = null;
        for (int index = 1; index < lines.length; index++) {
            String[] part = lines[index].split("\t", -1);
            if (part[0].equals("c")) {
                current = new Type(Arrays.copyOfRange(part, 1, part.length));
                types.add(current);
            } else if (part.length > 2 && part[0].isEmpty() && (part[1].equals("f") || part[1].equals("m"))) {
                if (current == null) {
                    throw new BridgeException("member row before any class row, line " + (index + 1));
                }
                current.members.add(new Member(part[1].charAt(0), part[2], Arrays.copyOfRange(part, 3, part.length)));
            } else if (current == null && part.length > 1 && part[0].isEmpty() && part[1].equals("escaped-names")) {
                throw new BridgeException("escaped Tiny v2 names are not supported");
            }
        }
        return new TinyFile(namespaces, types);
    }

    /** Reads {@code mappings/mappings.tiny} from a mappings archive. */
    public static TinyFile fromJar(Path jar) throws IOException {
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            ZipEntry entry = zip.getEntry("mappings/mappings.tiny");
            if (entry == null) {
                throw new BridgeException(jar + " has no mappings/mappings.tiny");
            }
            try (InputStream in = zip.getInputStream(entry)) {
                return parse(new String(readAll(in), StandardCharsets.UTF_8));
            }
        }
    }

    static byte[] readAll(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[1 << 16];
        for (int n = in.read(buffer); n > 0; n = in.read(buffer)) {
            out.write(buffer, 0, n);
        }
        return out.toByteArray();
    }
}
