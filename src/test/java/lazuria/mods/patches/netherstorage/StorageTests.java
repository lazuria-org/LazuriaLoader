package lazuria.mods.patches.netherstorage;

import java.io.File;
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

        public static File getWorldSaveLocation(String value) {
            return value.equals("joined") ? null : new File("world");
        }

        public static void loadStorage(String value) {
            saved = getWorldSaveLocation(value).getName();
        }

        public static void saveStorage(String value) {
            if (prevSaveTime != 10L) {
                getWorldSaveLocation(value).getName();
                prevSaveTime = 10L;
                writes++;
                saved = value;
            }
        }
    }

    private static Class<?> patched() throws Exception {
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
        return new StorageTests().defineClass(null, bytes, 0, bytes.length);
    }

    public static void testJoinedLabelsHaveNoLocalFile() throws Exception {
        Class<?> labels = patched();
        labels.getMethod("loadStorage", String.class).invoke(null, "joined");
        labels.getMethod("lazuria$changed", String.class).invoke(null, "joined");
        if (labels.getField("writes").getInt(null) != 0 || labels.getField("saved").get(null) != null) {
            throw new AssertionError("network storage touched a local file");
        }
        labels.getMethod("loadStorage", String.class).invoke(null, "local");
        if (!"world".equals(labels.getField("saved").get(null))) {
            throw new AssertionError("local storage was skipped");
        }
    }

    public static void testTwoInventoryEditsInOneTickOutliveTheNextChunkSave() throws Exception {
        Class<?> labels = patched();
        Method write = labels.getMethod("lazuria$changed", String.class);
        write.invoke(null, "first");
        write.invoke(null, "both");
        labels.getMethod("saveStorage", String.class).invoke(null, "both");
        if (labels.getField("writes").getInt(null) != 2 || !"both".equals(labels.getField("saved").get(null))) {
            throw new AssertionError("stale labels or repeated chunk write");
        }
    }
}
