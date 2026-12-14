package lazuli.loader.adapter.bridge125;

import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

/**
 * A mod entity's override of 1.2.5's {@code Entity.attackEntityFrom(DamageSource, amount)}, which Beta never calls:
 * Beta damages an entity by its attacker ({@code takeDamage(attacker, amount)}). The mod class gets Beta's method,
 * which calls the override with the 1.2.5 source of that attacker ({@code api/era/Mobs.source}), so Beta's hits,
 * falls and fire reach the mod's damage code. The override's own {@code super} call goes to
 * {@code Mobs.takeDamageSuper}, which marks the entity and calls Beta's method again: marked, the added method
 * goes on to its game parent's damage, as 1.2.5's {@code super} call does.
 */
final class DamageOverrides {
    private static final String U = "net/minecraft/unmapped/";
    /** 1.2.5's {@code Entity} and the override's name and descriptor in 1.2.5 names. */
    private static final String ENTITY = "nn";
    private static final String NAME = "a";
    private static final String DESC = "(Lmd;I)Z";

    private DamageOverrides() {
    }

    /** Whether a mod class's method is such an override. */
    static boolean covers(Era125Names names, String type, String member) {
        return member.equals(NAME + DESC) && Era125Members.descends(names, type, ENTITY, 0);
    }

    /** Wraps the remapped class's writer: a class declaring the override gets Beta's damage method. */
    static ClassVisitor wrap(Era125Names names, byte[] bytes, ClassVisitor next) {
        String self = new org.objectweb.asm.ClassReader(bytes).getClassName();
        if (!Era125Members.descends(names, self, ENTITY, 0) || !RuntimeMembers.declares(bytes, NAME, DESC, true)) {
            return next;
        }
        String[] target = names.runtime(names.resolve(self, NAME, DESC, true), true);
        String[] beta = names.runtime(new Era125Names.Member(U + "C_42232651", "m_40469716",
                "(L" + U + "C_42232651;I)Z"), true);
        String source = Type.getArgumentTypes(target[2])[0].getInternalName();
        return new ClassVisitor(Opcodes.ASM9, next) {
            private String owner;
            private String parent;
            private boolean declared;
            private boolean frames;

            @Override
            public void visit(int version, int access, String name, String sig, String superName, String[] itfs) {
                owner = name;
                parent = superName;
                frames = (version & 0xFFFF) >= Opcodes.V1_6;
                super.visit(version, access, name, sig, superName, itfs);
            }

            @Override
            public MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] ex) {
                declared |= name.equals(beta[1]) && desc.equals(beta[2]);
                return super.visitMethod(access, name, desc, signature, ex);
            }

            @Override
            public void visitEnd() {
                if (!declared) {
                    added(super.visitMethod(Opcodes.ACC_PUBLIC, beta[1], beta[2], null, null));
                }
                super.visitEnd();
            }

            /** {@code if (Mobs.passing(this)) return super.takeDamage(a, n); return this.<1.2.5>(Mobs.source(a), n);} */
            private void added(MethodVisitor m) {
                String helpers = Era125Members.HELPERS + "Mobs";
                String entity = Type.getArgumentTypes(beta[2])[0].getInternalName();
                Label own = new Label();
                m.visitCode();
                m.visitVarInsn(Opcodes.ALOAD, 0);
                m.visitMethodInsn(Opcodes.INVOKESTATIC, helpers, "passing", "(Ljava/lang/Object;)Z", false);
                m.visitJumpInsn(Opcodes.IFEQ, own);
                m.visitVarInsn(Opcodes.ALOAD, 0);
                m.visitVarInsn(Opcodes.ALOAD, 1);
                m.visitVarInsn(Opcodes.ILOAD, 2);
                m.visitMethodInsn(Opcodes.INVOKESPECIAL, parent, beta[1], beta[2], false);
                m.visitInsn(Opcodes.IRETURN);
                m.visitLabel(own);
                if (frames) {
                    m.visitFrame(Opcodes.F_SAME, 0, null, 0, null);
                }
                m.visitVarInsn(Opcodes.ALOAD, 0);
                m.visitVarInsn(Opcodes.ALOAD, 1);
                m.visitMethodInsn(Opcodes.INVOKESTATIC, helpers, "source", "(L" + entity + ";)Ljava/lang/Object;", false);
                m.visitTypeInsn(Opcodes.CHECKCAST, source);
                m.visitVarInsn(Opcodes.ILOAD, 2);
                m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, owner, target[1], target[2], false);
                m.visitInsn(Opcodes.IRETURN);
                m.visitMaxs(3, 3);
                m.visitEnd();
            }
        };
    }
}
