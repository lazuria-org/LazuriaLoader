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
 * A {@code PATCH} of {@code ParticleManager}: each particle it draws, and the end of each layer, go through
 * {@code api/era/digs/BlockBits}, which draws the bits of a block with a texture file of its own from that file.
 */
public final class ParticleSites implements ClassTransform {
    private static final String U = "net/minecraft/unmapped/";
    private static final String BITS = Era125Members.HELPERS + "digs/BlockBits";
    private final String manager;
    private final String layers;
    private final String particle;
    private final String draw;
    private final String tesselator;
    private final String end;

    public ParticleSites(Mappings m) {
        manager = m.mapClass("intermediary", U + "C_16190149");
        String of = "(L" + U + "C_42232651;F)V";
        layers = m.mapMethod("intermediary", U + "C_16190149", "m_00221171", of) + m.mapDescriptor("intermediary", of);
        particle = m.mapClass("intermediary", U + "C_47540058");
        String how = "(L" + U + "C_96603444;FFFFFF)V";
        draw = m.mapMethod("intermediary", U + "C_47540058", "m_32469004", how) + m.mapDescriptor("intermediary", how);
        tesselator = m.mapClass("intermediary", U + "C_96603444");
        end = m.mapMethod("intermediary", U + "C_96603444", "m_70070273", "()V") + "()V";
    }

    public Set<String> targets() {
        return Collections.singleton(manager);
    }

    @Override
    public byte[] transform(String name, byte[] bytes) {
        ClassWriter writer = new ClassWriter(0);
        new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9, writer) {
            @Override
            public MethodVisitor visitMethod(int access, String n, String d, String sig, String[] ex) {
                MethodVisitor next = super.visitMethod(access, n, d, sig, ex);
                return !(n + d).equals(layers) ? next : new MethodVisitor(Opcodes.ASM9, next) {
                    @Override
                    public void visitMethodInsn(int opcode, String owner, String called, String desc, boolean itf) {
                        if (opcode == Opcodes.INVOKEVIRTUAL && owner.equals(particle) && (called + desc).equals(draw)) {
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, BITS, "draw", "(L" + particle + ";" + desc.substring(1), false);
                        } else if (opcode == Opcodes.INVOKEVIRTUAL && owner.equals(tesselator) && (called + desc).equals(end)) {
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, BITS, "end", "(L" + tesselator + ";)V", false);
                        } else {
                            super.visitMethodInsn(opcode, owner, called, desc, itf);
                        }
                    }
                };
            }
        }, 0);
        return writer.toByteArray();
    }
}
