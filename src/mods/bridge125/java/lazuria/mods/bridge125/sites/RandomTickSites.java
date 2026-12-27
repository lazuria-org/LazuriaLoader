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
 * 1.2.5's random tick rate for its blocks in Beta's world, as a {@code PATCH} registered only while 1.2.5 mods are
 * installed: the block tick {@code World.tickChunks} gives a random place goes to {@code api/era/RandomTicks},
 * which lets a 1.2.5 block take 3 in 10 of them (1.2.5 ticks 3 places a section, Beta 80 a chunk) and Beta's own
 * blocks all. Scheduled ticks ({@code doScheduledTicks}) stay as they are.
 */
final class RandomTickSites implements ClassTransform {
    private static final String U = "net/minecraft/unmapped/";
    private final String world;
    private final String tickChunks;
    private final String block;
    private final String tick;
    private final String tickDesc;

    RandomTickSites(Mappings m) {
        world = m.mapClass("intermediary", U + "C_64041439");
        tickChunks = m.mapMethod("intermediary", U + "C_64041439", "m_82871853", "()V") + "()V";
        block = m.mapClass("intermediary", U + "C_81592558");
        String desc = "(L" + U + "C_64041439;IIILjava/util/Random;)V";
        tick = m.mapMethod("intermediary", U + "C_81592558", "m_56075420", desc);
        tickDesc = m.mapDescriptor("intermediary", desc);
    }

    Set<String> targets() {
        return Collections.singleton(world);
    }

    @Override
    public byte[] transform(String name, byte[] bytes) {
        ClassWriter writer = new ClassWriter(0);
        new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9, writer) {
            @Override
            public MethodVisitor visitMethod(int access, String n, String d, String sig, String[] ex) {
                MethodVisitor next = super.visitMethod(access, n, d, sig, ex);
                return !(n + d).equals(tickChunks) ? next : new MethodVisitor(Opcodes.ASM9, next) {
                    @Override
                    public void visitMethodInsn(int op, String owner, String m, String desc, boolean itf) {
                        if (op == Opcodes.INVOKEVIRTUAL && owner.equals(block) && m.equals(tick)
                                && desc.equals(tickDesc)) {
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, Era125Members.HELPERS + "RandomTicks",
                                    "tick", "(L" + block + ";" + tickDesc.substring(1), false);
                            return;
                        }
                        super.visitMethodInsn(op, owner, m, desc, itf);
                    }
                };
            }
        }, 0);
        return writer.toByteArray();
    }
}
