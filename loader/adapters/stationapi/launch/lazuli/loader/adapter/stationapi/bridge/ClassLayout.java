package lazuli.loader.adapter.stationapi.bridge;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The parts of a class file after the constant pool that the bridge checks: the super class and
 * interfaces, the name and descriptor indexes of the fields and methods, and the classes a Mixin
 * annotation ({@code @Mixin(value = ..., targets = ...)}) targets, in the names the pool held when read.
 */
final class ClassLayout {
    private static final String MIXIN = "Lorg/spongepowered/asm/mixin/Mixin;";

    final List<String> supers = new ArrayList<>();
    final List<int[]> fields = new ArrayList<>();
    final List<int[]> methods = new ArrayList<>();
    final List<String> mixinTargets = new ArrayList<>();

    static ClassLayout read(byte[] bytes, int start, ConstantPool pool) throws IOException {
        ClassLayout layout = new ClassLayout();
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(bytes, start, bytes.length - start));
        in.skipBytes(4); // access, this
        int superIndex = in.readUnsignedShort();
        if (superIndex != 0) {
            layout.supers.add(pool.className(superIndex));
        }
        for (int count = in.readUnsignedShort(); count > 0; count--) {
            layout.supers.add(pool.className(in.readUnsignedShort()));
        }
        for (List<int[]> members : Arrays.asList(layout.fields, layout.methods)) {
            for (int count = in.readUnsignedShort(); count > 0; count--) {
                in.skipBytes(2);
                members.add(new int[] {in.readUnsignedShort(), in.readUnsignedShort()});
                skipAttributes(in);
            }
        }
        for (int count = in.readUnsignedShort(); count > 0; count--) {
            String name = pool.utf8(in.readUnsignedShort());
            int length = in.readInt();
            if (name.equals("RuntimeInvisibleAnnotations") || name.equals("RuntimeVisibleAnnotations")) {
                for (int annotations = in.readUnsignedShort(); annotations > 0; annotations--) {
                    layout.annotation(in, pool, true);
                }
            } else {
                in.skipBytes(length);
            }
        }
        return layout;
    }

    private static void skipAttributes(DataInputStream in) throws IOException {
        for (int count = in.readUnsignedShort(); count > 0; count--) {
            in.skipBytes(2);
            in.skipBytes(in.readInt());
        }
    }

    private void annotation(DataInputStream in, ConstantPool pool, boolean top) throws IOException {
        boolean mixin = top && pool.utf8(in.readUnsignedShort()).equals(MIXIN);
        if (!top) {
            in.skipBytes(2);
        }
        for (int pairs = in.readUnsignedShort(); pairs > 0; pairs--) {
            String key = pool.utf8(in.readUnsignedShort());
            value(in, pool, mixin && (key.equals("value") || key.equals("targets")));
        }
    }

    private void value(DataInputStream in, ConstantPool pool, boolean target) throws IOException {
        int tag = in.readUnsignedByte();
        if (tag == '[') {
            for (int count = in.readUnsignedShort(); count > 0; count--) {
                value(in, pool, target);
            }
        } else if (tag == '@') {
            annotation(in, pool, false);
        } else if (tag == 'e') {
            in.skipBytes(4);
        } else {
            String text = tag == 'c' || tag == 's' ? pool.utf8(in.readUnsignedShort()) : null;
            if (text == null) {
                in.skipBytes(2);
            } else if (target) {
                mixinTargets.add(tag == 'c' ? text.substring(1, text.length() - 1) : text.replace('.', '/'));
            }
        }
    }
}
