package lazuli.loader.adapter.bridge125;

import java.util.Collections;
import java.util.Set;
import lazuli.loader.spi.ClassTransform;
import lazuli.loader.spi.Mappings;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * Where Forge 1.2.5's patched game code tells the handlers mods register with {@code MinecraftForge},
 * Beta's code tells {@code api/era/ForgeEvents}, as a {@code PATCH} registered only while 1.2.5 mods
 * are installed:
 *
 * <ul>
 *   <li>{@code BucketItem.startUsing} first asks the bucket handlers
 *       ({@code registerCustomBucketHandler}) for the full bucket an empty one becomes, and answers
 *       it when one does.
 * </ul>
 */
final class HandlerSites implements ClassTransform {
    private static final String U = "net/minecraft/unmapped/";
    private final String bucket;
    private final String use;
    private final String stack;
    private final String world;
    private final String player;
    private final String item;

    HandlerSites(Mappings mappings) {
        bucket = mappings.mapClass("intermediary", U + "C_90901456");
        String useDesc = "(L" + U + "C_88708284;L" + U + "C_64041439;L" + U + "C_40996800;)L" + U + "C_88708284;";
        use = mappings.mapMethod("intermediary", U + "C_98888256", "m_94551825", useDesc)
                + mappings.mapDescriptor("intermediary", useDesc);
        stack = mappings.mapClass("intermediary", U + "C_88708284");
        world = mappings.mapClass("intermediary", U + "C_64041439");
        player = mappings.mapClass("intermediary", U + "C_40996800");
        item = mappings.mapClass("intermediary", U + "C_98888256");
    }

    /** The runtime names of the patched classes. */
    Set<String> targets() {
        return Collections.singleton(bucket);
    }

    @Override
    public byte[] transform(String name, byte[] bytes) {
        ClassReader reader = new ClassReader(bytes);
        int version = reader.readInt(4);
        ClassWriter writer = new ClassWriter(0);
        reader.accept(new ClassVisitor(Opcodes.ASM9, writer) {
            @Override
            public MethodVisitor visitMethod(int access, String n, String d, String sig, String[] ex) {
                MethodVisitor next = super.visitMethod(access, n, d, sig, ex);
                return name.equals(bucket) && (n + d).equals(use) ? bucketFirst(next, version) : next;
            }
        }, 0);
        return writer.toByteArray();
    }

    /** Opens with {@code ItemStack filled = ForgeEvents.bucket(this, stack, world, player); if (filled != null) return filled;}. */
    private MethodVisitor bucketFirst(MethodVisitor next, int version) {
        return new MethodVisitor(Opcodes.ASM9, next) {
            @Override
            public void visitCode() {
                super.visitCode();
                Label beta = new Label();
                for (int local = 0; local <= 3; local++) {
                    super.visitVarInsn(Opcodes.ALOAD, local);
                }
                super.visitMethodInsn(Opcodes.INVOKESTATIC, Era125Members.HELPERS + "ForgeEvents", "bucket",
                        "(L" + item + ";L" + stack + ";L" + world + ";L" + player + ";)L" + stack + ";", false);
                super.visitInsn(Opcodes.DUP);
                super.visitJumpInsn(Opcodes.IFNULL, beta);
                super.visitInsn(Opcodes.ARETURN);
                super.visitLabel(beta);
                if ((version & 0xFFFF) >= Opcodes.V1_6) {
                    super.visitFrame(Opcodes.F_SAME1, 0, null, 1, new Object[] {stack});
                }
                super.visitInsn(Opcodes.POP);
            }

            @Override
            public void visitMaxs(int stackSize, int locals) {
                super.visitMaxs(Math.max(stackSize, 4), locals);
            }
        };
    }
}
