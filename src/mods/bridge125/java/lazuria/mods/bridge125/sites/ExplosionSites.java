package lazuria.mods.bridge125.sites;

import java.util.Collections;
import java.util.Set;
import lazuria.api.ClassTransform;
import lazuria.api.Mappings;
import lazuria.mods.bridge125.translate.Era125Members;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * Where Forge 1.2.5's explosion asks a Forge {@code ISpecialResistance} block for its resistance at
 * its place, Beta's asks the block's blast resistance: a {@code PATCH} registered only while 1.2.5
 * mods are installed sends that call in {@code Explosion.damageEntities} (which gathers the blocks
 * to break) to {@code api/era/Blocks.blastResistance} with the world, the block's place and the
 * explosion's centre.
 */
public final class ExplosionSites implements ClassTransform {
    private static final String U = "net/minecraft/unmapped/";
    /** The locals of the block's place in {@code damageEntities}. */
    private static final int[] PLACE = {22, 23, 24};
    private final String explosion;
    private final String gather;
    private final String block;
    private final String resistance;
    private final String entity;
    private final String world;
    private final String[] fields;

    public ExplosionSites(Mappings mappings) {
        String owner = U + "C_84651702";
        explosion = mappings.mapClass("intermediary", owner);
        gather = mappings.mapMethod("intermediary", owner, "m_81137402", "()V");
        block = mappings.mapClass("intermediary", U + "C_81592558");
        entity = mappings.mapClass("intermediary", U + "C_42232651");
        resistance = mappings.mapMethod("intermediary", U + "C_81592558", "m_54529911", "(L" + U + "C_42232651;)F");
        world = mappings.mapClass("intermediary", U + "C_64041439");
        fields = new String[] {
            mappings.mapField("intermediary", owner, "f_93868964", "L" + U + "C_64041439;"),
            mappings.mapField("intermediary", owner, "f_24480991", "D"),
            mappings.mapField("intermediary", owner, "f_71613510", "D"),
            mappings.mapField("intermediary", owner, "f_86404921", "D")};
    }

    /** The runtime names of the patched classes. */
    public Set<String> targets() {
        return Collections.singleton(explosion);
    }

    @Override
    public byte[] transform(String name, byte[] bytes) {
        if (!name.equals(explosion)) {
            return bytes;
        }
        ClassWriter writer = new ClassWriter(0);
        new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9, writer) {
            @Override
            public MethodVisitor visitMethod(int access, String n, String d, String sig, String[] ex) {
                MethodVisitor next = super.visitMethod(access, n, d, sig, ex);
                return n.equals(gather) && d.equals("()V") ? resistances(next) : next;
            }
        }, 0);
        return writer.toByteArray();
    }

    /** {@code block.getBlastResistance(source)} gains the world, the place and the centre. */
    private MethodVisitor resistances(MethodVisitor next) {
        return new MethodVisitor(Opcodes.ASM9, next) {
            @Override
            public void visitMethodInsn(int opcode, String owner, String n, String d, boolean itf) {
                if (opcode != Opcodes.INVOKEVIRTUAL || !owner.equals(block) || !n.equals(resistance)) {
                    super.visitMethodInsn(opcode, owner, n, d, itf);
                    return;
                }
                super.visitVarInsn(Opcodes.ALOAD, 0);
                super.visitFieldInsn(Opcodes.GETFIELD, explosion, fields[0], "L" + world + ";");
                for (int local : PLACE) {
                    super.visitVarInsn(Opcodes.ILOAD, local);
                }
                for (int i = 1; i <= 3; i++) {
                    super.visitVarInsn(Opcodes.ALOAD, 0);
                    super.visitFieldInsn(Opcodes.GETFIELD, explosion, fields[i], "D");
                }
                super.visitMethodInsn(Opcodes.INVOKESTATIC, Era125Members.HELPERS + "Blocks", "blastResistance",
                        "(L" + block + ";L" + entity + ";L" + world + ";IIIDDD)F", false);
            }

            @Override
            public void visitMaxs(int stackSize, int maxLocals) {
                super.visitMaxs(stackSize + 10, maxLocals);
            }
        };
    }
}
