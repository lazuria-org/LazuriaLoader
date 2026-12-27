package lazuli.loader.adapter.stationapi.bridge;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Remaps one class file through its constant pool. Names, descriptors, signatures, string constants
 * and annotation values live in the pool's UTF-8 entries and are addressed by index, so the bridge
 * rewrites those entries with {@link NameRemapper} and copies the rest of the file byte for byte: no
 * frame recomputation, no reordering. A field or method reference to an owner-bound class (the argo
 * library, whose member names are not Babric tokens) gets a new name-and-type entry with the member's
 * Calamus name. It fails closed on two members that come to share a name and descriptor (Calamus
 * merges a few Babric names), on a class extending an owner-bound class, and on a Mixin into one.
 */
public final class ClassFileRemapper {
    private final NameRemapper names;
    private final BridgeMappings mappings;

    public ClassFileRemapper(NameRemapper names) {
        this.names = names;
        this.mappings = names.mappings();
    }

    /** What one class file held: whether it changed, and whether it already names Calamus classes. */
    public static final class Result {
        public final byte[] bytes;
        public final boolean changed;
        public final boolean calamus;

        Result(byte[] bytes, boolean changed, boolean calamus) {
            this.bytes = bytes;
            this.changed = changed;
            this.calamus = calamus;
        }
    }

    public Result remap(byte[] bytes, String entry) {
        try {
            return rewrite(bytes, entry);
        } catch (IOException | RuntimeException error) {
            if (error instanceof BridgeException) {
                throw (BridgeException) error;
            }
            throw new BridgeException(entry + " is not a class file: " + error);
        }
    }

    private Result rewrite(byte[] bytes, String entry) throws IOException {
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(bytes));
        if (in.readInt() != 0xCAFEBABE) {
            throw new BridgeException(entry + " is not a class file");
        }
        int version = in.readInt();
        ConstantPool pool = ConstantPool.read(in, entry);
        int rest = in.available();
        int restStart = bytes.length - rest;
        ClassLayout layout = ClassLayout.read(bytes, restStart, pool);
        for (String type : layout.supers) {
            if (mappings.ownerBound(type)) {
                throw new BridgeException(entry + " extends " + type + ", whose member names the bridge cannot follow");
            }
        }
        for (String type : layout.mixinTargets) {
            if (mappings.ownerBound(type)) {
                throw new BridgeException(entry + " is a Mixin into " + type
                        + ", whose member names the bridge cannot follow");
            }
        }
        boolean changed = ownedReferences(pool, entry);
        boolean calamus = false;
        for (int index = 1; index < pool.count(); index++) {
            if (pool.tag(index) == ConstantPool.UTF8) {
                String text = pool.utf8(index);
                String mapped = names.remap(text);
                calamus |= NameRemapper.mentionsCalamus(text);
                changed |= mapped != text;
                pool.setUtf8(index, mapped);
            }
        }
        if (!changed) {
            return new Result(bytes, false, calamus);
        }
        checkMembers(pool, layout.fields, "field", entry);
        checkMembers(pool, layout.methods, "method", entry);
        ByteArrayOutputStream buffer = new ByteArrayOutputStream(bytes.length + 256);
        DataOutputStream out = new DataOutputStream(buffer);
        out.writeInt(0xCAFEBABE);
        out.writeInt(version);
        pool.write(out);
        out.write(bytes, restStart, rest);
        return new Result(buffer.toByteArray(), true, calamus);
    }

    /** Points references to owner-bound classes at their Calamus member names; true when one changed. */
    private boolean ownedReferences(ConstantPool pool, String entry) {
        Map<String, Integer> added = new HashMap<>();
        int count = pool.count();
        for (int index = 1; index < count; index++) {
            int tag = pool.tag(index);
            if (tag != ConstantPool.FIELD && tag != ConstantPool.METHOD && tag != ConstantPool.INTERFACE_METHOD) {
                continue;
            }
            String owner = pool.className(pool.ref(index, 0));
            if (!mappings.ownerBound(owner)) {
                continue;
            }
            int nat = pool.ref(index, 1);
            String name = pool.utf8(pool.ref(nat, 0));
            String desc = pool.utf8(pool.ref(nat, 1));
            String mapped = mappings.mapOwnedMember(owner, tag == ConstantPool.FIELD ? 'f' : 'm', name, desc, entry);
            if (mapped.equals(name)) {
                continue;
            }
            Integer target = added.get(mapped + " " + nat);
            if (target == null) {
                target = pool.addNameAndType(pool.addUtf8(mapped), pool.ref(nat, 1));
                added.put(mapped + " " + nat, target);
            }
            pool.setRef(index, 1, target);
        }
        return !added.isEmpty();
    }

    private static void checkMembers(ConstantPool pool, List<int[]> members, String kind, String entry) {
        Set<String> seen = new HashSet<>();
        for (int[] member : members) {
            String key = pool.utf8(member[0]) + " " + pool.utf8(member[1]);
            if (!seen.add(key)) {
                throw new BridgeException(entry + ": two " + kind + "s become " + key + " in Calamus names");
            }
        }
    }
}
