package lazuria.core.mapping;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * A collection's {@code toArray()} cast straight to a typed array ({@code (Integer[]) list.toArray()}), as
 * Forge 1.0.x writes it, becomes {@code list.toArray(new Integer[0])}. On Java 8 the list of
 * {@code Arrays.asList} answered an array of its own type, so the cast held; on Java 9 and later every
 * {@code toArray()} answers an {@code Object[]} and the cast throws. Only on Java 9 and later
 * ({@link #needed}): on Java 8 nothing changes.
 */
public final class ArrayCasts {
    private static final String OWNERS = "java/util/List java/util/Collection java/util/ArrayList";

    private ArrayCasts() {
    }

    /** Whether this JVM answers {@code Object[]} for {@code Arrays.asList(...).toArray()}. */
    public static boolean needed() {
        return !System.getProperty("java.specification.version", "1.8").startsWith("1.");
    }

    /** The class with each such cast rewritten; null when it has none. */
    public static byte[] transform(byte[] bytes) {
        if (!new String(bytes, java.nio.charset.StandardCharsets.ISO_8859_1).contains("toArray")) {
            return null;
        }
        boolean[] changed = new boolean[1];
        ClassWriter writer = new ClassWriter(0);
        new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9, writer) {
            @Override
            public MethodVisitor visitMethod(int access, String name, String desc, String signature,
                    String[] exceptions) {
                return new Held(super.visitMethod(access, name, desc, signature, exceptions), changed);
            }
        }, 0);
        return changed[0] ? writer.toByteArray() : null;
    }

    /** Holds a {@code toArray()} call back until the next instruction shows whether a typed cast follows. */
    private static final class Held extends MethodVisitor {
        private final boolean[] changed;
        private String[] held;

        Held(MethodVisitor next, boolean[] changed) {
            super(Opcodes.ASM9, next);
            this.changed = changed;
        }

        @Override
        public void visitMethodInsn(int opcode, String owner, String name, String desc, boolean itf) {
            flush();
            if (name.equals("toArray") && desc.equals("()[Ljava/lang/Object;") && OWNERS.contains(owner)) {
                held = new String[] {String.valueOf(opcode), owner, String.valueOf(itf)};
                return;
            }
            super.visitMethodInsn(opcode, owner, name, desc, itf);
        }

        @Override
        public void visitTypeInsn(int opcode, String type) {
            if (held != null && opcode == Opcodes.CHECKCAST && type.startsWith("[")
                    && !type.equals("[Ljava/lang/Object;")) {
                String element = type.substring(1);
                super.visitInsn(Opcodes.ICONST_0);
                super.visitTypeInsn(Opcodes.ANEWARRAY, element.startsWith("L") && element.endsWith(";")
                        ? element.substring(1, element.length() - 1) : element);
                super.visitMethodInsn(Integer.parseInt(held[0]), held[1], "toArray",
                        "([Ljava/lang/Object;)[Ljava/lang/Object;", Boolean.parseBoolean(held[2]));
                held = null;
                changed[0] = true;
            } else {
                flush();
            }
            super.visitTypeInsn(opcode, type);
        }

        @Override
        public void visitMaxs(int maxStack, int maxLocals) {
            flush();
            super.visitMaxs(maxStack + 2, maxLocals);
        }

        @Override
        public void visitInsn(int opcode) {
            flush();
            super.visitInsn(opcode);
        }

        @Override
        public void visitVarInsn(int opcode, int var) {
            flush();
            super.visitVarInsn(opcode, var);
        }

        @Override
        public void visitFieldInsn(int opcode, String owner, String name, String desc) {
            flush();
            super.visitFieldInsn(opcode, owner, name, desc);
        }

        @Override
        public void visitJumpInsn(int opcode, org.objectweb.asm.Label label) {
            flush();
            super.visitJumpInsn(opcode, label);
        }

        @Override
        public void visitLabel(org.objectweb.asm.Label label) {
            flush();
            super.visitLabel(label);
        }

        @Override
        public void visitIntInsn(int opcode, int operand) {
            flush();
            super.visitIntInsn(opcode, operand);
        }

        @Override
        public void visitLdcInsn(Object value) {
            flush();
            super.visitLdcInsn(value);
        }

        @Override
        public void visitIincInsn(int var, int increment) {
            flush();
            super.visitIincInsn(var, increment);
        }

        @Override
        public void visitTableSwitchInsn(int min, int max, org.objectweb.asm.Label dflt,
                org.objectweb.asm.Label... labels) {
            flush();
            super.visitTableSwitchInsn(min, max, dflt, labels);
        }

        @Override
        public void visitLookupSwitchInsn(org.objectweb.asm.Label dflt, int[] keys, org.objectweb.asm.Label[] labels) {
            flush();
            super.visitLookupSwitchInsn(dflt, keys, labels);
        }

        @Override
        public void visitMultiANewArrayInsn(String desc, int dims) {
            flush();
            super.visitMultiANewArrayInsn(desc, dims);
        }

        @Override
        public void visitInvokeDynamicInsn(String name, String desc, org.objectweb.asm.Handle bsm, Object... args) {
            flush();
            super.visitInvokeDynamicInsn(name, desc, bsm, args);
        }

        @Override
        public void visitFrame(int type, int locals, Object[] local, int stack, Object[] onStack) {
            flush();
            super.visitFrame(type, locals, local, stack, onStack);
        }

        private void flush() {
            if (held != null) {
                super.visitMethodInsn(Integer.parseInt(held[0]), held[1], "toArray", "()[Ljava/lang/Object;",
                        Boolean.parseBoolean(held[2]));
                held = null;
            }
        }
    }
}
