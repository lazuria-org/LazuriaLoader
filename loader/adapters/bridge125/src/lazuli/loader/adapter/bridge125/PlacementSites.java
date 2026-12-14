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
 * Where Forge 1.2.5's placement asks the block in the way whether it may be replaced
 * ({@code isBlockReplaceable}, BuildCraft's oil answers yes as water does), Beta's asks the bridge: a
 * {@code PATCH} registered only while 1.2.5 mods are installed sends {@code World.canPlace}'s read of
 * the block in the way to {@code api/era/Blocks.placedOver}, which answers no block for a block whose
 * class answers that it may be replaced. Beta's own replaceable blocks (water, lava, fire, snow) stay
 * Beta's test.
 */
final class PlacementSites implements ClassTransform {
    private static final String U = "net/minecraft/unmapped/";
    private final String world;
    private final String canPlace;
    private final String getBlock;

    PlacementSites(Mappings mappings) {
        world = mappings.mapClass("intermediary", U + "C_64041439");
        canPlace = mappings.mapMethod("intermediary", U + "C_64041439", "m_84267582", "(IIIIZI)Z");
        getBlock = mappings.mapMethod("intermediary", U + "C_46108969", "m_33234383", "(III)I");
    }

    /** The runtime names of the patched classes. */
    Set<String> targets() {
        return Collections.singleton(world);
    }

    @Override
    public byte[] transform(String name, byte[] bytes) {
        if (!name.equals(world)) {
            return bytes;
        }
        ClassWriter writer = new ClassWriter(0);
        new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9, writer) {
            @Override
            public MethodVisitor visitMethod(int access, String n, String d, String sig, String[] ex) {
                MethodVisitor next = super.visitMethod(access, n, d, sig, ex);
                return n.equals(canPlace) && d.equals("(IIIIZI)Z") ? placement(next) : next;
            }
        }, 0);
        return writer.toByteArray();
    }

    /** The first {@code getBlock(x, y, z)} becomes {@code Blocks.placedOver(world, x, y, z)}: the same stack. */
    private MethodVisitor placement(MethodVisitor next) {
        return new MethodVisitor(Opcodes.ASM9, next) {
            private boolean done;

            @Override
            public void visitMethodInsn(int opcode, String owner, String n, String d, boolean itf) {
                if (!done && opcode == Opcodes.INVOKEVIRTUAL && owner.equals(world) && n.equals(getBlock)
                        && d.equals("(III)I")) {
                    done = true;
                    super.visitMethodInsn(Opcodes.INVOKESTATIC, Era125Members.HELPERS + "Blocks", "placedOver",
                            "(L" + world + ";III)I", false);
                } else {
                    super.visitMethodInsn(opcode, owner, n, d, itf);
                }
            }
        };
    }
}
