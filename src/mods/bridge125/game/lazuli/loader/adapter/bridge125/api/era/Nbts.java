package lazuli.loader.adapter.bridge125.api.era;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtList;

/** 1.2.5's NBT members Beta's NBT classes lack: copy, equality, and whole-compound byte arrays. */
public final class Nbts {
    /** The name a 1.2.5 NBT constructor took, until its Beta element is built ({@code Ctors}). */
    private static final ThreadLocal<String> NAME = new ThreadLocal<>();

    private Nbts() {
    }

    /** Takes the name a 1.2.5 NBT element is built with, for {@link #named}. */
    public static void name(String name) {
        NAME.set(name);
    }

    /** Sets the taken name on the element just built. */
    public static void named(NbtElement element) {
        element.setName(NAME.get());
        NAME.remove();
    }

    /** 1.2.5's {@code NBTTagCompound.getTag(key)}: the element of that name, or {@code null}. */
    public static NbtElement get(NbtCompound compound, String key) {
        for (Object element : compound.getValues()) {
            if (key.equals(((NbtElement) element).getName())) {
                return (NbtElement) element;
            }
        }
        return null;
    }

    /** 1.2.5's {@code NBTBase.copy()}: a deep copy, name included (through Beta's own encoding). */
    public static NbtElement copy(NbtElement element) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        NbtElement.serialize(element, new DataOutputStream(bytes));
        return NbtElement.deserialize(new DataInputStream(new ByteArrayInputStream(bytes.toByteArray())));
    }

    /**
     * 1.2.5's {@code equals} of NBT elements: the same type and name, and for a compound the same
     * named elements, for a list the same elements in order, else the same value.
     */
    public static boolean equal(NbtElement a, NbtElement b) {
        if (a.getType() != b.getType() || !String.valueOf(a.getName()).equals(String.valueOf(b.getName()))) {
            return false;
        }
        if (a instanceof NbtCompound) {
            Map<String, NbtElement> x = byName((NbtCompound) a);
            Map<String, NbtElement> y = byName((NbtCompound) b);
            if (!x.keySet().equals(y.keySet())) {
                return false;
            }
            for (Map.Entry<String, NbtElement> e : x.entrySet()) {
                if (!equal(e.getValue(), y.get(e.getKey()))) {
                    return false;
                }
            }
            return true;
        }
        if (a instanceof NbtList) {
            NbtList x = (NbtList) a;
            NbtList y = (NbtList) b;
            if (x.size() != y.size()) {
                return false;
            }
            for (int i = 0; i < x.size(); i++) {
                if (!equal(x.get(i), y.get(i))) {
                    return false;
                }
            }
            return true;
        }
        return Arrays.equals(payload(a), payload(b));
    }

    private static Map<String, NbtElement> byName(NbtCompound compound) {
        Map<String, NbtElement> out = new HashMap<>();
        for (Object element : compound.getValues()) {
            out.put(((NbtElement) element).getName(), (NbtElement) element);
        }
        return out;
    }

    private static byte[] payload(NbtElement element) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        element.write(new DataOutputStream(bytes));
        return bytes.toByteArray();
    }

    /** 1.2.5's {@code CompressedStreamTools.compress}: the compound, gzipped, as bytes. */
    public static byte[] compress(NbtCompound compound) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        NbtIo.writeCompressed(compound, bytes);
        return bytes.toByteArray();
    }

    /** 1.2.5's {@code CompressedStreamTools.decompress}. */
    public static NbtCompound decompress(byte[] bytes) throws IOException {
        return NbtIo.readCompressed(new ByteArrayInputStream(bytes));
    }
}
