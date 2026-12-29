package lazuria.mods.patches.netherstorage;

import java.io.InputStream;
import java.lang.reflect.Method;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.tree.ClassNode;

public final class StorageTests extends ClassLoader {
    private StorageTests() {
        super(StorageTests.class.getClassLoader());
    }

    public static final class Labels {
        private static long prevSaveTime;
        public static int writes;
        public static String saved;

        public static void saveStorage(String value) {
            if (prevSaveTime != 10L) {
                prevSaveTime = 10L;
                writes++;
                saved = value;
            }
        }
    }

    public static void testTwoInventoryEditsInOneTickOutliveTheNextChunkSave() throws Exception {
        ClassNode node = new ClassNode();
        try (InputStream in = Labels.class.getResourceAsStream("StorageTests$Labels.class")) {
            new ClassReader(in).accept(node, 0);
        }
        if (!StoragePatch.changes(node)) {
            throw new AssertionError("save throttle missed");
        }
        ClassWriter out = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        node.accept(out);
        byte[] bytes = out.toByteArray();
        Class<?> labels = new StorageTests().defineClass(null, bytes, 0, bytes.length);
        Method write = labels.getMethod("lazuria$changed", String.class);
        write.invoke(null, "first");
        write.invoke(null, "both");
        labels.getMethod("saveStorage", String.class).invoke(null, "both");
        if (labels.getField("writes").getInt(null) != 2 || !"both".equals(labels.getField("saved").get(null))) {
            throw new AssertionError("stale labels or repeated chunk write");
        }
    }
}
