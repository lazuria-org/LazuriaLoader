package lazuli.loader.adapter.bridge125;

import java.util.Collections;
import java.util.Set;
import lazuli.loader.spi.ClassTransform;
import lazuli.loader.spi.Mappings;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * Where 1.2.5's mobs heal up to their own most health ({@code getMaxHealth()}), Beta's heal up to 20: a
 * {@code PATCH} registered only while 1.2.5 mods are installed sends each 20 of {@code MobEntity.heal} to
 * {@code api/era/Mobs.maxHealth(this)}, which answers 20 for Beta's own mobs and players.
 */
final class MobSites implements ClassTransform {
    private static final String U = "net/minecraft/unmapped/";
    /** The most health Beta's {@code heal} lets a mob have. */
    private static final int MOST = 20;
    private final String mob;
    private final String heal;

    MobSites(Mappings mappings) {
        mob = mappings.mapClass("intermediary", U + "C_74425583");
        heal = mappings.mapMethod("intermediary", U + "C_74425583", "m_36201314", "(I)V");
    }

    /** The runtime names of the patched classes. */
    Set<String> targets() {
        return Collections.singleton(mob);
    }

    @Override
    public byte[] transform(String name, byte[] bytes) {
        if (!name.equals(mob)) {
            return bytes;
        }
        ClassWriter writer = new ClassWriter(0);
        new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9, writer) {
            @Override
            public MethodVisitor visitMethod(int access, String n, String d, String sig, String[] ex) {
                MethodVisitor next = super.visitMethod(access, n, d, sig, ex);
                return n.equals(heal) && d.equals("(I)V") ? most(next) : next;
            }
        }, 0);
        return writer.toByteArray();
    }

    /** {@code bipush 20} becomes {@code Mobs.maxHealth(this)}. */
    private MethodVisitor most(MethodVisitor next) {
        return new MethodVisitor(Opcodes.ASM9, next) {
            @Override
            public void visitIntInsn(int opcode, int operand) {
                if (opcode == Opcodes.BIPUSH && operand == MOST) {
                    super.visitVarInsn(Opcodes.ALOAD, 0);
                    super.visitMethodInsn(Opcodes.INVOKESTATIC, Era125Members.HELPERS + "Mobs", "maxHealth",
                            "(L" + mob + ";)I", false);
                } else {
                    super.visitIntInsn(opcode, operand);
                }
            }
        };
    }
}
