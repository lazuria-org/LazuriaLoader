package lazuria.mods.bridge125.translate;

import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * Rule {@code ids.era125-own-file} (docs/resolver/ids.md, "Ids"): a 1.2.5 mod that keeps its numbers in a file format of
 * its own (Equivalent Exchange's {@code mod_EE.props}) reads each by name with a default, and writes the default when
 * the file has none. Before it is written, the default goes through {@code OwnFiles.number}, so it is chosen as a Forge
 * configuration's is. Known by its shape: a method {@code (String, int)} that gives a number and hands both to a method
 * of its own class that keeps them.
 */
final class OwnFileAsks extends ClassVisitor {
    private static final String FILES = Api125.ROOT + "OwnFiles";
    private String self;

    OwnFileAsks(ClassVisitor next) {
        super(Opcodes.ASM9, next);
    }

    @Override
    public void visit(int version, int access, String name, String signature, String superName, String[] interfaces) {
        self = name;
        super.visit(version, access, name, signature, superName, interfaces);
    }

    @Override
    public MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] exceptions) {
        MethodVisitor out = super.visitMethod(access, name, desc, signature, exceptions);
        if ((access & Opcodes.ACC_STATIC) != 0 || !desc.equals("(Ljava/lang/String;I)I")) {
            return out;
        }
        return new MethodVisitor(Opcodes.ASM9, out) {
            private boolean asked;

            @Override
            public void visitMethodInsn(int opcode, String owner, String n, String d, boolean itf) {
                if (opcode == Opcodes.INVOKEVIRTUAL && owner.equals(self) && d.equals("(Ljava/lang/String;I)V")) {
                    super.visitInsn(Opcodes.POP);
                    super.visitVarInsn(Opcodes.ALOAD, 1);
                    super.visitVarInsn(Opcodes.ILOAD, 2);
                    super.visitMethodInsn(Opcodes.INVOKESTATIC, FILES, "number", "(Ljava/lang/String;I)I", false);
                    super.visitInsn(Opcodes.DUP);
                    super.visitVarInsn(Opcodes.ISTORE, 2); // what the method gives back
                    asked = true;
                }
                super.visitMethodInsn(opcode, owner, n, d, itf);
            }

            @Override
            public void visitMaxs(int maxStack, int maxLocals) {
                super.visitMaxs(asked ? maxStack + 1 : maxStack, maxLocals);
            }
        };
    }
}
