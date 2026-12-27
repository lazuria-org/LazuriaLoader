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
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * Where Forge 1.2.5's bonemeal and tall grass ask its grass lists, Beta's ask {@code api/era/Grass}, as a
 * {@code PATCH} registered only while 1.2.5 mods are installed:
 *
 * <ul>
 *   <li>{@code DyeItem.useOn} first asks {@code Grass.bonemeal}: the Forge bonemeal handlers, the first
 *       that answers true using the bonemeal up;
 *   <li>its flower pick while bonemeal grows grass ({@code random.nextInt(3)}) asks {@code Grass.flowerChoice},
 *       and its flower placements ({@code World.setBlock}) {@code Grass.flower}, which sets a mod plant the
 *       pick chose;
 *   <li>{@code TallPlantBlock.getDropItem}'s seeds go through {@code Grass.seed}, which picks among the mods'.
 * </ul>
 *
 * Until a mod adds a plant or a seed, the helpers answer as Beta does and draw the same random numbers.
 */
public final class BonemealSites implements ClassTransform {
    private static final String U = "net/minecraft/unmapped/";
    private static final String GRASS = Era125Members.HELPERS + "Grass";
    private final String dye;
    private final String useOn;
    private final String world;
    private final String setBlock;
    private final String tallPlant;
    private final String dropItem;
    private final String item;
    private final String itemId;

    public BonemealSites(Mappings mappings) {
        dye = mappings.mapClass("intermediary", U + "C_75630531");
        world = mappings.mapClass("intermediary", U + "C_64041439");
        String use = "(L" + U + "C_88708284;L" + U + "C_40996800;L" + U + "C_64041439;IIII)Z";
        useOn = mappings.mapMethod("intermediary", U + "C_98888256", "m_93921076", use)
                + mappings.mapDescriptor("intermediary", use);
        setBlock = mappings.mapMethod("intermediary", U + "C_64041439", "m_41448427", "(IIII)Z");
        tallPlant = mappings.mapClass("intermediary", U + "C_21700931");
        dropItem = mappings.mapMethod("intermediary", U + "C_81592558", "m_78174230", "(ILjava/util/Random;)I")
                + "(ILjava/util/Random;)I";
        item = mappings.mapClass("intermediary", U + "C_98888256");
        itemId = mappings.mapField("intermediary", U + "C_98888256", "f_57562535", "I");
    }

    /** The runtime names of the patched classes. */
    public Set<String> targets() {
        return new HashSet<>(Arrays.asList(dye, tallPlant));
    }

    @Override
    public byte[] transform(String name, byte[] bytes) {
        ClassReader reader = new ClassReader(bytes);
        boolean frames = (reader.readInt(4) & 0xFFFF) >= Opcodes.V1_6;
        ClassWriter writer = new ClassWriter(0);
        reader.accept(new ClassVisitor(Opcodes.ASM9, writer) {
            @Override
            public MethodVisitor visitMethod(int access, String n, String d, String sig, String[] ex) {
                MethodVisitor next = super.visitMethod(access, n, d, sig, ex);
                if (name.equals(dye) && (n + d).equals(useOn)) {
                    return bonemeal(next, d, frames);
                }
                return name.equals(tallPlant) && (n + d).equals(dropItem) ? seed(next) : next;
            }
        }, 0);
        return writer.toByteArray();
    }

    /** Opens with the handlers' answer, then sends the flower pick and placements to {@code Grass}. */
    private MethodVisitor bonemeal(MethodVisitor next, String desc, boolean frames) {
        String args = "Ljava/lang/Object;" + desc.substring(1, desc.indexOf(')'));
        return new MethodVisitor(Opcodes.ASM9, next) {
            private boolean three;

            @Override
            public void visitCode() {
                super.visitCode();
                Label beta = new Label();
                for (int local = 0; local <= 3; local++) {
                    super.visitVarInsn(Opcodes.ALOAD, local);
                }
                for (int local = 4; local <= 7; local++) {
                    super.visitVarInsn(Opcodes.ILOAD, local);
                }
                super.visitMethodInsn(Opcodes.INVOKESTATIC, GRASS, "bonemeal", "(" + args + ")I", false);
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
            public void visitInsn(int opcode) {
                three = opcode == Opcodes.ICONST_3;
                super.visitInsn(opcode);
            }

            @Override
            public void visitMethodInsn(int opcode, String owner, String n, String d, boolean itf) {
                boolean pick = three && owner.equals("java/util/Random") && n.equals("nextInt") && d.equals("(I)I");
                three = false;
                if (pick) {
                    super.visitMethodInsn(Opcodes.INVOKESTATIC, GRASS, "flowerChoice", "(Ljava/util/Random;I)I", false);
                } else if (opcode == Opcodes.INVOKEVIRTUAL && owner.equals(world) && n.equals(setBlock)
                        && d.equals("(IIII)Z")) {
                    super.visitMethodInsn(Opcodes.INVOKESTATIC, GRASS, "flower", "(L" + world + ";IIII)Z", false);
                } else {
                    super.visitMethodInsn(opcode, owner, n, d, itf);
                }
            }

            @Override
            public void visitMaxs(int stackSize, int locals) {
                super.visitMaxs(Math.max(stackSize, 9), locals);
            }
        };
    }

    /** Beta's seeds id becomes {@code Grass.seed(id, random)}. */
    private MethodVisitor seed(MethodVisitor next) {
        return new MethodVisitor(Opcodes.ASM9, next) {
            @Override
            public void visitFieldInsn(int opcode, String owner, String n, String d) {
                super.visitFieldInsn(opcode, owner, n, d);
                if (opcode == Opcodes.GETFIELD && owner.equals(item) && n.equals(itemId)) {
                    super.visitVarInsn(Opcodes.ALOAD, 2);
                    super.visitMethodInsn(Opcodes.INVOKESTATIC, GRASS, "seed", "(ILjava/util/Random;)I", false);
                }
            }

            @Override
            public void visitMaxs(int stackSize, int locals) {
                super.visitMaxs(Math.max(stackSize, 2), locals);
            }
        };
    }
}
