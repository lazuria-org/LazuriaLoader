package lazuria.mods.bridge125.translate;

import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

/**
 * A mod entity's override of a 1.2.5 method that takes a {@code DamageSource} where Beta's takes the attacker, which
 * Beta never calls: {@code Entity.attackEntityFrom(source, amount)} (Beta's {@code takeDamage(attacker, amount)}) and
 * {@code EntityLiving.onDeath(source)} (Beta's {@code die(attacker)}). The mod class gets Beta's method, which calls the
 * override with the 1.2.5 source of that attacker ({@code api/era/Mobs.source}), so Beta's hits, falls, fire and deaths
 * reach the mod's code. The override's own {@code super} call goes to {@code Mobs.takeDamageSuper} or
 * {@code Mobs.dieSuper}, which marks the entity and calls Beta's method again: marked, the added method goes on to
 * its game parent's, as 1.2.5's {@code super} call does.
 */
final class DamageOverrides {
    private static final String U = "net/minecraft/unmapped/";
    /** {1.2.5 class, name, descriptor (1.2.5 names), Beta class, Beta method, Beta descriptor (intermediary), its mark}. */
    private static final String[][] ROWS = {
        {"nn", "a", "(Lmd;I)Z", U + "C_42232651", "m_40469716", "(L" + U + "C_42232651;I)Z", "passing"},
        {"acq", "a", "(Lmd;)V", U + "C_74425583", "m_21437816", "(L" + U + "C_42232651;)V", "dying"}};

    private DamageOverrides() {
    }

    /** Whether a mod class's method is such an override. */
    static boolean covers(Era125Names names, String type, String member) {
        for (String[] row : ROWS) {
            if (member.equals(row[1] + row[2]) && Era125Members.descends(names, type, row[0], 0)) {
                return true;
            }
        }
        return false;
    }

    /** Wraps the remapped class's writer: a class declaring an override gets Beta's method. */
    static ClassVisitor wrap(Era125Names names, byte[] bytes, ClassVisitor next) {
        String self = new org.objectweb.asm.ClassReader(bytes).getClassName();
        ClassVisitor out = next;
        for (String[] row : ROWS) {
            if (Era125Members.descends(names, self, row[0], 0) && RuntimeMembers.declares(bytes, row[1], row[2], true)) {
                out = wrap(names.runtime(names.resolve(self, row[1], row[2], true), true),
                        names.runtime(new Era125Names.Member(row[3], row[4], row[5]), true), row[6], out);
            }
        }
        return out;
    }

    private static ClassVisitor wrap(String[] target, String[] beta, String mark, ClassVisitor next) {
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

            /** {@code if (Mobs.<mark>(this)) return super.<beta>(a, ...); return this.<1.2.5>(Mobs.source(a), ...);} */
            private void added(MethodVisitor m) {
                String helpers = Era125Members.HELPERS + "Mobs";
                Type[] args = Type.getArgumentTypes(beta[2]);
                int returns = Type.getReturnType(beta[2]).getOpcode(Opcodes.IRETURN);
                Label own = new Label();
                m.visitCode();
                m.visitVarInsn(Opcodes.ALOAD, 0);
                m.visitMethodInsn(Opcodes.INVOKESTATIC, helpers, mark, "(Ljava/lang/Object;)Z", false);
                m.visitJumpInsn(Opcodes.IFEQ, own);
                m.visitVarInsn(Opcodes.ALOAD, 0);
                loads(m, args, 0);
                m.visitMethodInsn(Opcodes.INVOKESPECIAL, parent, beta[1], beta[2], false);
                m.visitInsn(returns);
                m.visitLabel(own);
                if (frames) {
                    m.visitFrame(Opcodes.F_SAME, 0, null, 0, null);
                }
                m.visitVarInsn(Opcodes.ALOAD, 0);
                m.visitVarInsn(Opcodes.ALOAD, 1);
                m.visitMethodInsn(Opcodes.INVOKESTATIC, helpers, "source", "(" + args[0].getDescriptor()
                        + ")Ljava/lang/Object;", false);
                m.visitTypeInsn(Opcodes.CHECKCAST, source);
                loads(m, args, 1);
                m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, owner, target[1], target[2], false);
                m.visitInsn(returns);
                m.visitMaxs(1 + args.length, 1 + args.length);
                m.visitEnd();
            }
        };
    }

    /** Loads the arguments from {@code from} on (each takes one slot: an entity or an int). */
    private static void loads(MethodVisitor m, Type[] args, int from) {
        for (int i = from; i < args.length; i++) {
            m.visitVarInsn(args[i].getOpcode(Opcodes.ILOAD), i + 1);
        }
    }
}
