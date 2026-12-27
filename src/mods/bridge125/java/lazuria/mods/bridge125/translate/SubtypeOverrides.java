package lazuria.mods.bridge125.translate;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

/**
 * A mod item's override of the stack's name ({@code Item.getItemNameIS}) or of the sprite of a damage
 * ({@code getIconFromDamage}): Beta's mods that list items walk each item's damages and stop at the first that
 * fails with an index or null-pointer error, which is how Beta's own items fail one they have no subtype for. A 1.2.5
 * item may fail it otherwise (1.2.5's game asks it only for the damages of its creative list): the override moves to
 * {@code <name>$era125} and the class gets the method under its own name, which calls it and sends a runtime error
 * through {@code api/era/Subtypes.asIndexError}.
 */
public final class SubtypeOverrides {
    /** {1.2.5 item class, name, descriptor (1.2.5 names)}. */
    private static final String[][] ROWS = {{"yr", "a", "(Laan;)Ljava/lang/String;"}, {"yr", "b", "(I)I"}};
    public static final String SUFFIX = "$era125";

    private SubtypeOverrides() {
    }

    /** Wraps the remapped class's writer: each such override the class declares is guarded. */
    static ClassVisitor wrap(Era125Names names, byte[] bytes, ClassVisitor next) {
        String self = new ClassReader(bytes).getClassName();
        ClassVisitor out = next;
        for (String[] row : ROWS) {
            if (Era125Members.descends(names, self, row[0], 0) && RuntimeMembers.declares(bytes, row[1], row[2], true)) {
                out = guard(names.runtime(names.resolve(self, row[1], row[2], true), true), out);
            }
        }
        return out;
    }

    private static ClassVisitor guard(String[] target, ClassVisitor next) {
        return new ClassVisitor(Opcodes.ASM9, next) {
            private String owner;
            private boolean frames;
            private int access = -1;

            @Override
            public void visit(int version, int acc, String name, String sig, String superName, String[] itfs) {
                owner = name;
                frames = (version & 0xFFFF) >= Opcodes.V1_6;
                super.visit(version, acc, name, sig, superName, itfs);
            }

            @Override
            public MethodVisitor visitMethod(int acc, String name, String desc, String signature, String[] ex) {
                if (name.equals(target[1]) && desc.equals(target[2]) && (acc & Opcodes.ACC_STATIC) == 0) {
                    access = acc;
                    return super.visitMethod(acc, name + SUFFIX, desc, signature, ex);
                }
                return super.visitMethod(acc, name, desc, signature, ex);
            }

            @Override
            public void visitEnd() {
                if (access >= 0) {
                    added(super.visitMethod(access & ~(Opcodes.ACC_ABSTRACT | Opcodes.ACC_NATIVE), target[1],
                            target[2], null, null));
                }
                super.visitEnd();
            }

            /** {@code try { return this.<name>$era125(a); } catch (RuntimeException e) { throw Subtypes.asIndexError(this, e); }} */
            private void added(MethodVisitor m) {
                Type[] args = Type.getArgumentTypes(target[2]);
                Label start = new Label();
                Label end = new Label();
                Label handler = new Label();
                m.visitCode();
                m.visitTryCatchBlock(start, end, handler, "java/lang/RuntimeException");
                m.visitLabel(start);
                m.visitVarInsn(Opcodes.ALOAD, 0);
                int slot = 1;
                for (Type arg : args) {
                    m.visitVarInsn(arg.getOpcode(Opcodes.ILOAD), slot);
                    slot += arg.getSize();
                }
                // its own, not a subclass's: that one may be calling this as its super
                m.visitMethodInsn(Opcodes.INVOKESPECIAL, owner, target[1] + SUFFIX, target[2], false);
                m.visitLabel(end);
                m.visitInsn(Type.getReturnType(target[2]).getOpcode(Opcodes.IRETURN));
                m.visitLabel(handler);
                if (frames) {
                    m.visitFrame(Opcodes.F_SAME1, 0, null, 1, new Object[] {"java/lang/RuntimeException"});
                }
                m.visitVarInsn(Opcodes.ALOAD, 0);
                m.visitInsn(Opcodes.SWAP);
                m.visitMethodInsn(Opcodes.INVOKESTATIC, Era125Members.HELPERS + "Subtypes", "asIndexError",
                        "(Ljava/lang/Object;Ljava/lang/RuntimeException;)Ljava/lang/RuntimeException;", false);
                m.visitInsn(Opcodes.ATHROW);
                m.visitMaxs(Math.max(2, slot), slot);
                m.visitEnd();
            }
        };
    }
}
