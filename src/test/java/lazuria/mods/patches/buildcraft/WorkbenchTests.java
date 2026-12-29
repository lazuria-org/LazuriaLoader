package lazuria.mods.patches.buildcraft;

import java.lang.reflect.Method;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

public final class WorkbenchTests extends ClassLoader {
    private WorkbenchTests() {
        super(WorkbenchTests.class.getClassLoader());
    }

    public static final class Payment {
        public Object item;
    }

    public static final class Table {
        public Payment getNearbyItem(Payment source) {
            return source;
        }

        public Object grid(Object pattern, Payment source, boolean nearby) {
            java.util.LinkedList<Payment> reserved = new java.util.LinkedList<>();
            if (nearby) {
                Payment paid = getNearbyItem(source);
                if (paid == null) {
                    return null;
                }
                reserved.add(paid);
            } else {
                Payment paid = source;
                pattern = paid.item;
            }
            return pattern;
        }
    }

    public static void testTheGridUsesTheActualWithdrawal() throws Exception {
        ClassNode node = new ClassNode();
        try (java.io.InputStream in = Table.class.getResourceAsStream("WorkbenchTests$Table.class")) {
            new ClassReader(in).accept(node, ClassReader.SKIP_DEBUG);
        }
        for (MethodNode m : node.methods) {
            if (m.name.equals("grid") && !WorkbenchPatch.paidGrid(m, "Ljava/lang/Object;")) {
                throw new AssertionError("missed the neighbour payment");
            }
        }
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        node.accept(writer);
        byte[] bytes = writer.toByteArray();
        Class<?> type = new WorkbenchTests().defineClass(null, bytes, 0, bytes.length);
        Object table = type.getConstructor().newInstance();
        Method grid = type.getMethod("grid", Object.class, Payment.class, boolean.class);
        Payment paid = new Payment();
        paid.item = new Object();
        if (grid.invoke(table, "empty", paid, true) != paid.item || grid.invoke(table, "empty", paid, false) != paid.item
                || grid.invoke(table, "empty", null, true) != null) {
            throw new AssertionError("pattern hid the actual charge");
        }
    }
}
