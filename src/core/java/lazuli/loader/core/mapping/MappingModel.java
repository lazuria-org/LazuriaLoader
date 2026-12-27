package lazuli.loader.core.mapping;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

/**
 * Every class and member name of the loaded Tiny v2 files, joined on one pivot namespace
 * ({@code intermediary}). Descriptors are kept in the pivot namespace.
 */
public final class MappingModel {
    /** One class: its name in each namespace. */
    public static final class ClassEntry {
        final Map<String, String> names = new HashMap<>();
        final Map<String, MemberEntry> members = new HashMap<>();
        /** Fields by namespace and name; several when an obfuscated name is shared. */
        final Map<String, List<MemberEntry>> fieldsByName = new HashMap<>();

        public String name(String namespace) {
            return names.get(namespace);
        }
    }

    /** One field or method: its pivot descriptor and its name in each namespace. */
    public static final class MemberEntry {
        final boolean method;
        final String pivotDescriptor;
        final Map<String, String> names = new HashMap<>();

        MemberEntry(boolean method, String pivotDescriptor) {
            this.method = method;
            this.pivotDescriptor = pivotDescriptor;
        }

        public String name(String namespace) {
            return names.get(namespace);
        }
    }

    private final String pivot;
    private final TreeSet<String> namespaces = new TreeSet<>();
    private final Map<String, ClassEntry> byPivot = new HashMap<>();
    private final Map<String, Map<String, ClassEntry>> byName = new HashMap<>();

    public MappingModel(String pivot) {
        this.pivot = pivot;
        namespaces.add(pivot);
    }

    public String pivot() {
        return pivot;
    }

    public List<String> namespaces() {
        return Collections.unmodifiableList(new ArrayList<>(namespaces));
    }

    public boolean knows(String namespace) {
        return namespaces.contains(namespace);
    }

    /** The class with this name in {@code namespace}, or {@code null}. */
    public ClassEntry classNamed(String namespace, String name) {
        Map<String, ClassEntry> index = byName.get(namespace);
        return index == null ? null : index.get(name);
    }

    /** The one field of {@code entry} with this name in {@code namespace}, or {@code null} when none or several. */
    public MemberEntry field(ClassEntry entry, String namespace, String name) {
        List<MemberEntry> found = entry.fieldsByName.get(namespace + ":" + name);
        return found == null || found.size() != 1 ? null : found.get(0);
    }

    /** The member of {@code entry} with this name and pivot descriptor in {@code namespace}. */
    public MemberEntry member(ClassEntry entry, String namespace, String name, String pivotDesc,
            boolean method) {
        return entry.members.get(key(namespace, name, pivotDesc, method));
    }

    /**
     * Reads a Tiny v2 file. Its namespace list must contain the pivot; other namespaces are added.
     * Empty names (a class absent on one side) are skipped.
     */
    public void read(InputStream in) throws IOException {
        BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
        String[] header = reader.readLine().split("\t");
        if (header.length < 5 || !"tiny".equals(header[0]) || !"2".equals(header[1])) {
            throw new IOException("not a Tiny v2 file");
        }
        String[] spaces = new String[header.length - 3];
        System.arraycopy(header, 3, spaces, 0, spaces.length);
        int pivotIndex = indexOf(spaces, pivot);
        if (pivotIndex < 0) {
            throw new IOException("Tiny file lacks namespace " + pivot);
        }
        Collections.addAll(namespaces, spaces);
        ClassEntry current = null;
        String[] currentNames = null;
        for (String line = reader.readLine(); line != null; line = reader.readLine()) {
            String[] f = line.split("\t", -1);
            if (f.length > 1 && "c".equals(f[0])) {
                currentNames = slice(f, 1, spaces.length);
                current = classFor(spaces, currentNames, pivotIndex);
            } else if (current != null && f.length > 3 && f[0].isEmpty()
                    && ("m".equals(f[1]) || "f".equals(f[1]))) {
                addMember(current, spaces, "m".equals(f[1]), f[2], slice(f, 3, spaces.length),
                        pivotIndex, spaces[0]);
            }
        }
    }

    private ClassEntry classFor(String[] spaces, String[] names, int pivotIndex) {
        String pivotName = names[pivotIndex];
        ClassEntry entry = byPivot.get(pivotName);
        if (entry == null) {
            entry = new ClassEntry();
            byPivot.put(pivotName, entry);
        }
        for (int i = 0; i < spaces.length; i++) {
            if (!names[i].isEmpty()) {
                entry.names.put(spaces[i], names[i]);
                byName.computeIfAbsent(spaces[i], k -> new HashMap<>()).put(names[i], entry);
            }
        }
        return entry;
    }

    private void addMember(ClassEntry owner, String[] spaces, boolean method, String descriptor,
            String[] names, int pivotIndex, String descriptorSpace) {
        String pivotDesc = descriptorSpace.equals(pivot) ? descriptor
                : DescriptorMapper.map(descriptor, n -> mapClassName(descriptorSpace, pivot, n));
        MemberEntry member = owner.members.get(key(pivot, names[pivotIndex], pivotDesc, method));
        if (member == null) {
            member = new MemberEntry(method, pivotDesc);
        }
        for (int i = 0; i < spaces.length; i++) {
            if (!names[i].isEmpty()) {
                member.names.put(spaces[i], names[i]);
                owner.members.put(key(spaces[i], names[i], pivotDesc, method), member);
                List<MemberEntry> same = method ? null
                        : owner.fieldsByName.computeIfAbsent(spaces[i] + ":" + names[i], k -> new ArrayList<>());
                if (same != null && !same.contains(member)) {
                    same.add(member);
                }
            }
        }
    }

    /** Maps a class name between namespaces, or returns it unchanged. */
    public String mapClassName(String from, String to, String name) {
        int dollar = name.indexOf('$');
        ClassEntry entry = classNamed(from, name);
        if (entry != null && entry.name(to) != null) {
            return entry.name(to);
        }
        if (dollar > 0) {
            String outer = mapClassName(from, to, name.substring(0, dollar));
            return outer + name.substring(dollar);
        }
        return name;
    }

    private static String key(String namespace, String name, String pivotDesc, boolean method) {
        return (method ? "m:" : "f:") + namespace + ":" + name + ":" + pivotDesc;
    }

    private static int indexOf(String[] values, String value) {
        for (int i = 0; i < values.length; i++) {
            if (values[i].equals(value)) {
                return i;
            }
        }
        return -1;
    }

    private static String[] slice(String[] fields, int from, int count) {
        String[] out = new String[count];
        for (int i = 0; i < count; i++) {
            out[i] = from + i < fields.length ? fields[from + i] : "";
        }
        return out;
    }
}
