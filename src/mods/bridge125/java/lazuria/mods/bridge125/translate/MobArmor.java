package lazuria.mods.bridge125.translate;

import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * A 1.2.5 mod mob that declares its armor ({@code getTotalArmorValue()}): Beta has no armor for mobs, so the mod
 * class gets Beta's {@code applyDamage(amount)}, which takes the armor off the amount ({@code api/era/Mobs.armored})
 * and goes on to its parent's. A class with its own {@code applyDamage} keeps it.
 */
public final class MobArmor {
    private MobArmor() {
    }

    /** {@code apply}: Beta's {@code applyDamage} runtime name and descriptor; {@code mob}: Beta's mob class. */
    static ClassVisitor wrap(String parent, String[] apply, String mob, ClassVisitor next) {
        return new ClassVisitor(Opcodes.ASM9, next) {
            private boolean declared;

            @Override
            public MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] ex) {
                declared |= name.equals(apply[1]) && desc.equals(apply[2]);
                return super.visitMethod(access, name, desc, signature, ex);
            }

            @Override
            public void visitEnd() {
                if (!declared) {
                    MethodVisitor m = super.visitMethod(Opcodes.ACC_PUBLIC, apply[1], apply[2], null, null);
                    m.visitCode();
                    m.visitVarInsn(Opcodes.ALOAD, 0);
                    m.visitVarInsn(Opcodes.ALOAD, 0);
                    m.visitVarInsn(Opcodes.ILOAD, 1);
                    m.visitMethodInsn(Opcodes.INVOKESTATIC, Era125Members.HELPERS + "Mobs", "armored",
                            "(L" + mob + ";I)I", false);
                    m.visitMethodInsn(Opcodes.INVOKESPECIAL, parent, apply[1], apply[2], false);
                    m.visitInsn(Opcodes.RETURN);
                    m.visitMaxs(3, 2);
                    m.visitEnd();
                }
                super.visitEnd();
            }
        };
    }
}
