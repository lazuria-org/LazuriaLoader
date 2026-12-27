package lazuria.mods.bridge125.sites;

import java.util.Arrays;
import java.util.HashSet;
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
 * Where Forge 1.2.5's placement asks the block in the way whether it may be replaced
 * ({@code isBlockReplaceable}, BuildCraft's oil answers yes as water does), Beta's asks the bridge: a
 * {@code PATCH} registered only while 1.2.5 mods are installed sends {@code World.canPlace}'s read of
 * the block in the way to {@code api/era/Blocks.placedOver}, which answers no block for a block whose
 * class answers that it may be replaced. Beta's own replaceable blocks (water, lava, fire, snow) stay
 * Beta's test. Where Forge's {@code World.isBlockNormalCube} asks the block
 * ({@code isBlockNormalCube(world, x, y, z)}), Beta's {@code World.isSolidBlock} first asks
 * {@code Blocks.normalCube}, which answers for a block whose class overrides it and leaves any other
 * block to Beta's test. Beta's {@code WheatSeedsItem.useOn} first asks {@code Items.plant}, which plants
 * 1.2.5 seeds of a soil other than farmland (nether wart's soul sand) and leaves Beta's seeds alone.
 */
public final class PlacementSites implements ClassTransform {
    private static final String U = "net/minecraft/unmapped/";
    private final String world;
    private final String canPlace;
    private final String getBlock;
    private final String solid;
    private final String seeds;
    private final String useOn;

    public PlacementSites(Mappings mappings) {
        world = mappings.mapClass("intermediary", U + "C_64041439");
        canPlace = mappings.mapMethod("intermediary", U + "C_64041439", "m_84267582", "(IIIIZI)Z");
        getBlock = mappings.mapMethod("intermediary", U + "C_46108969", "m_33234383", "(III)I");
        solid = mappings.mapMethod("intermediary", U + "C_46108969", "m_95839246", "(III)Z");
        seeds = mappings.mapClass("intermediary", U + "C_49594631");
        String use = "(L" + U + "C_88708284;L" + U + "C_40996800;L" + U + "C_64041439;IIII)Z";
        useOn = mappings.mapMethod("intermediary", U + "C_98888256", "m_93921076", use)
                + mappings.mapDescriptor("intermediary", use);
    }

    /** The runtime names of the patched classes. */
    public Set<String> targets() {
        return new HashSet<>(Arrays.asList(world, seeds));
    }

    @Override
    public byte[] transform(String name, byte[] bytes) {
        ClassWriter writer = new ClassWriter(0);
        ClassReader reader = new ClassReader(bytes);
        boolean frames = (reader.readInt(4) & 0xFFFF) >= Opcodes.V1_6;
        reader.accept(new ClassVisitor(Opcodes.ASM9, writer) {
            @Override
            public MethodVisitor visitMethod(int access, String n, String d, String sig, String[] ex) {
                MethodVisitor next = super.visitMethod(access, n, d, sig, ex);
                if (name.equals(seeds)) {
                    return (n + d).equals(useOn) ? first(next, frames, "Items", "plant", "Ljava/lang/Object;"
                            + d.substring(1, d.indexOf(')')), 3) : next;
                } else if (n.equals(solid) && d.equals("(III)Z")) {
                    return first(next, frames, "Blocks", "normalCube", "L" + world + ";III", 0);
                }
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

    /**
     * Opens with {@code int own = <helper>(this, arguments...); if (own >= 0) return own != 0;}: {@code refs}
     * object arguments, then ints.
     */
    private MethodVisitor first(MethodVisitor next, boolean frames, String helper, String method, String args,
            int refs) {
        int ints = org.objectweb.asm.Type.getArgumentTypes("(" + args + ")V").length - 1 - refs;
        return new MethodVisitor(Opcodes.ASM9, next) {
            @Override
            public void visitCode() {
                super.visitCode();
                org.objectweb.asm.Label beta = new org.objectweb.asm.Label();
                for (int local = 0; local <= refs; local++) {
                    super.visitVarInsn(Opcodes.ALOAD, local);
                }
                for (int local = refs + 1; local <= refs + ints; local++) {
                    super.visitVarInsn(Opcodes.ILOAD, local);
                }
                super.visitMethodInsn(Opcodes.INVOKESTATIC, Era125Members.HELPERS + helper, method, "(" + args + ")I",
                        false);
                super.visitInsn(Opcodes.DUP);
                super.visitJumpInsn(Opcodes.IFLT, beta);
                super.visitInsn(Opcodes.IRETURN);
                super.visitLabel(beta);
                if (frames) {
                    super.visitFrame(Opcodes.F_SAME1, 0, null, 1, new Object[] {Opcodes.INTEGER});
                }
                super.visitInsn(Opcodes.POP);
            }

            @Override
            public void visitMaxs(int stackSize, int locals) {
                super.visitMaxs(Math.max(stackSize, refs + ints + 1) + 1, locals);
            }
        };
    }
}
