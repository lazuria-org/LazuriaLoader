package lazuli.loader.adapter.bridge125;

import java.util.Arrays;
import java.util.HashSet;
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
 * Where Forge 1.2.5's patched game code calls a mod's override of a Forge hook, Beta's code calls the
 * bridge, as a {@code PATCH} registered only while 1.2.5 mods are installed:
 *
 * <ul>
 *   <li>{@code BlockWithBlockEntity.onAdded} makes its block entity through
 *       {@code api/era/Blocks.placed}, which asks a mod block's {@code getBlockEntity(metadata)};
 *   <li>{@code ClientPlayerInteractionManager.useBlock} (single player's right click on a block)
 *       first asks {@code api/era/Items.useFirst}, which calls a mod item's
 *       {@code onItemUseFirst} and stops there when it answers true, as Forge does.
 * </ul>
 */
final class ForgeSites implements ClassTransform {
    private static final String U = "net/minecraft/unmapped/";
    private static final String CONTAINER = U + "C_73452336";
    private static final String INTERACTION = U + "C_34267874";
    /** The Forge hooks the patched sites call, by 1.2.5 name and descriptor, with the class whose descendants override them. */
    private static final String[][] HOOKED = {{"getBlockEntity(I)Lkw;", "agy"}, {"onItemUseFirst(Laan;Lyw;Lxd;IIII)Z", "yr"}};
    private final String container;
    private final String interaction;
    private final String onAdded;
    private final String create;
    private final String useBlock;
    private final String stack;
    private final String player;
    private final String world;

    ForgeSites(Mappings mappings) {
        container = mappings.mapClass("intermediary", CONTAINER);
        interaction = mappings.mapClass("intermediary", INTERACTION);
        world = mappings.mapClass("intermediary", U + "C_64041439");
        stack = mappings.mapClass("intermediary", U + "C_88708284");
        player = mappings.mapClass("intermediary", U + "C_40996800");
        String onAddedDesc = "(L" + U + "C_64041439;III)V";
        onAdded = mappings.mapMethod("intermediary", U + "C_81592558", "m_69334720", onAddedDesc)
                + mappings.mapDescriptor("intermediary", onAddedDesc);
        create = mappings.mapMethod("intermediary", CONTAINER, "m_22794655", "()L" + U + "C_40735137;");
        String useDesc = "(L" + U + "C_40996800;L" + U + "C_64041439;L" + U + "C_88708284;IIII)Z";
        useBlock = mappings.mapMethod("intermediary", INTERACTION, "m_10759796", useDesc)
                + mappings.mapDescriptor("intermediary", useDesc);
    }

    /** The runtime names of the patched classes. */
    /** Whether the bridge's game patches call this Forge hook (1.2.5 name and descriptor) of the class. */
    static boolean hooked(Era125Names names, String type, String hook) {
        for (String[] site : HOOKED) {
            if (site[0].equals(hook) && Era125Members.descends(names, type, site[1], 0)) {
                return true;
            }
        }
        return false;
    }

    Set<String> targets() {
        return new HashSet<>(Arrays.asList(container, interaction));
    }

    @Override
    public byte[] transform(String name, byte[] bytes) {
        ClassReader reader = new ClassReader(bytes);
        String type = reader.getClassName();
        int version = reader.readInt(4);
        ClassWriter writer = new ClassWriter(0);
        reader.accept(new ClassVisitor(Opcodes.ASM9, writer) {
            @Override
            public MethodVisitor visitMethod(int access, String n, String d, String sig, String[] ex) {
                MethodVisitor next = super.visitMethod(access, n, d, sig, ex);
                if (type.equals(container) && (n + d).equals(onAdded)) {
                    return placed(next);
                }
                return type.equals(interaction) && (n + d).equals(useBlock) ? useFirst(next, version) : next;
            }
        }, 0);
        return writer.toByteArray();
    }

    /** {@code createBlockEntity()} becomes {@code Blocks.placed(this, world, x, y, z)}. */
    private MethodVisitor placed(MethodVisitor next) {
        return new MethodVisitor(Opcodes.ASM9, next) {
            @Override
            public void visitMethodInsn(int opcode, String owner, String member, String desc, boolean itf) {
                if (opcode == Opcodes.INVOKEVIRTUAL && member.equals(create) && desc.startsWith("()")) {
                    super.visitVarInsn(Opcodes.ALOAD, 1);
                    super.visitVarInsn(Opcodes.ILOAD, 2);
                    super.visitVarInsn(Opcodes.ILOAD, 3);
                    super.visitVarInsn(Opcodes.ILOAD, 4);
                    super.visitMethodInsn(Opcodes.INVOKESTATIC, Era125Members.HELPERS + "Blocks", "placed",
                            "(L" + container + ";L" + world + ";III)" + desc.substring(2), false);
                } else {
                    super.visitMethodInsn(opcode, owner, member, desc, itf);
                }
            }

            @Override
            public void visitMaxs(int stackSize, int locals) {
                super.visitMaxs(stackSize + 4, locals);
            }
        };
    }

    /** Opens with {@code if (Items.useFirst(stack, player, world, x, y, z, side)) return true;}. */
    private MethodVisitor useFirst(MethodVisitor next, int version) {
        return new MethodVisitor(Opcodes.ASM9, next) {
            @Override
            public void visitCode() {
                super.visitCode();
                Label beta = new Label();
                super.visitVarInsn(Opcodes.ALOAD, 3);
                super.visitVarInsn(Opcodes.ALOAD, 1);
                super.visitVarInsn(Opcodes.ALOAD, 2);
                for (int local = 4; local <= 7; local++) {
                    super.visitVarInsn(Opcodes.ILOAD, local);
                }
                super.visitMethodInsn(Opcodes.INVOKESTATIC, Era125Members.HELPERS + "Items", "useFirst",
                        "(L" + stack + ";L" + player + ";L" + world + ";IIII)Z", false);
                super.visitJumpInsn(Opcodes.IFEQ, beta);
                super.visitInsn(Opcodes.ICONST_1);
                super.visitInsn(Opcodes.IRETURN);
                super.visitLabel(beta);
                if ((version & 0xFFFF) >= Opcodes.V1_6) {
                    super.visitFrame(Opcodes.F_SAME, 0, null, 0, null);
                }
                super.visitInsn(Opcodes.NOP); // the method's own first frame, if any, follows
            }

            @Override
            public void visitMaxs(int stackSize, int locals) {
                super.visitMaxs(Math.max(stackSize, 7), locals);
            }
        };
    }
}
