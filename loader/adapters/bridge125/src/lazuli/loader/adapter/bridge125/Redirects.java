package lazuli.loader.adapter.bridge125;

import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * Rewrites, in 1.2.5 names and before the class is renamed, each reference to a member the bridge
 * redirects ({@link Era125Members}) into a static call of its helper, receiver first. The reference
 * check has already proven the helper exists.
 */
final class Redirects extends ClassVisitor {
    private final Era125Names names;

    Redirects(Era125Names names, ClassVisitor next) {
        super(Opcodes.ASM9, next);
        this.names = names;
    }

    @Override
    public MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] exceptions) {
        return new MethodVisitor(Opcodes.ASM9, super.visitMethod(access, name, desc, signature, exceptions)) {
            @Override
            public void visitMethodInsn(int opcode, String owner, String member, String methodDesc, boolean itf) {
                String[] helper = name(owner, member, methodDesc, true);
                if (helper == null) {
                    super.visitMethodInsn(opcode, owner, member, methodDesc, itf);
                } else {
                    super.visitMethodInsn(Opcodes.INVOKESTATIC, helper[0], helper[1],
                            Era125Members.helperDesc(helper[2], methodDesc, opcode), false);
                }
            }

            @Override
            public void visitFieldInsn(int opcode, String owner, String member, String fieldDesc) {
                String[] helper = name(owner, member, fieldDesc, false);
                if (helper == null) {
                    super.visitFieldInsn(opcode, owner, member, fieldDesc);
                } else {
                    super.visitMethodInsn(Opcodes.INVOKESTATIC, helper[0], helper[1],
                            Era125Members.helperDesc(helper[2], fieldDesc, opcode), false);
                }
            }
        };
    }

    /** The helper of a reference to a game member Beta lacks, or {@code null}. */
    private String[] name(String owner, String member, String desc, boolean method) {
        if (member.startsWith("<") || owner.startsWith("[")) {
            return null;
        }
        return Era125Members.redirect(names, owner, member, desc, method);
    }
}
