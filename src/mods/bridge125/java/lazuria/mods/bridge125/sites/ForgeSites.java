package lazuria.mods.bridge125.sites;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import lazuria.api.ClassTransform;
import lazuria.api.Mappings;
import lazuria.mods.bridge125.translate.Era125Members;
import lazuria.mods.bridge125.translate.Era125Names;
import lazuria.mods.bridge125.translate.OverrideAdapters;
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
 *       {@code onItemUseFirst} and stops there when it answers true, as Forge does;
 *   <li>{@code BlockWithBlockEntity} passes a block event on to its block entity's 1.2.5
 *       {@code receiveClientEvent}, as 1.2.5's block container does;
 *   <li>{@code InventoryMenuScreen.render} records the mouse position for a 1.2.5 menu's background
 *       ({@link OverrideAdapters}).
 * </ul>
 */
public final class ForgeSites implements ClassTransform {
    private static final String U = "net/minecraft/unmapped/";
    private static final String CONTAINER = U + "C_73452336";
    private static final String INTERACTION = U + "C_34267874";
    /** The Forge hooks the patched sites call, by 1.2.5 name and descriptor, with the class whose descendants override them. */
    private static final String[][] HOOKED = {{"getBlockEntity(I)Lkw;", "agy"}, {"onItemUseFirst(Laan;Lyw;Lxd;IIII)Z", "yr"},
        // asked by the mining and drop sites of CallSites, and by Beta's dropItems (OverrideAdapters)
        {"getHardness(I)F", "pb"}, {"blockStrength(Lyw;I)F", "pb"}, {"blockStrength(Lxd;Lyw;III)F", "pb"},
        {"canHarvestBlock(Lyw;I)Z", "pb"}, {"getStrVsBlock(Laan;Lpb;I)F", "yr"},
        {"getBlockDropped(Lxd;IIIII)Ljava/util/ArrayList;", "pb"}, {"quantityDropped(IILjava/util/Random;)I", "pb"},
        {"removeBlockByPlayer(Lxd;Lyw;III)Z", "pb"},
        // asked by Beta's item drawing for an item drawn in passes (ItemModelSites)
        {"getRenderPasses(I)I", "yr"},
        // asked by Beta's light updates (LightSites)
        {"getLightValue(Lali;III)I", "pb"},
        // asked by Beta's placement and update of attached blocks (SolidSites)
        {"isBlockSolidOnSide(Lxd;IIII)Z", "pb"},
        // asked by Beta's test of a place a block may go and of a normal cube there (PlacementSites)
        {"isBlockReplaceable(Lxd;III)Z", "pb"}, {"isBlockNormalCube(Lxd;III)Z", "pb"},
        // asked by a chunk's unload (HandlerSites) and before a mined block breaks (CallSites)
        {"onChunkUnload()V", "kw"}, {"onBlockStartBreak(Laan;IIILyw;)Z", "yr"},
        // asked by fire's tick of the block under it (CallSites)
        {"isFireSource(Lxd;IIIII)Z", "pb"},
        // asked by Beta's fire for its neighbours (FireSites)
        {"getFlammability(Lali;IIIII)I", "pb"}, {"isFlammable(Lali;IIIII)Z", "pb"},
        {"getFireSpreadSpeed(Lxd;IIIII)I", "pb"}, {"hasTileEntity(I)Z", "pb"},
        // asked by Beta's climbing test (MobSites)
        {"isLadder(Lxd;III)Z", "pb"},
        // asked as a timed use ends (api/era/Players), by Beta's riding test (EntitySites) and by Beta's shears (Shears)
        {"onUsingItemTick(Laan;Lyw;I)V", "yr"}, {"shouldRiderSit()Z", "nn"}, {"isShearable(Laan;Lxd;III)Z", "pb"},
        {"onSheared(Laan;Lxd;IIII)Ljava/util/ArrayList;", "pb"},
        // asked on a guest as its host sends a block entity's update packet (api/TileUpdates)
        {"onDataPacket(Llg;Lait;)V", "kw"},
        // the sprite of an item in use: never asked, as nothing is in use on Beta (api/era/Players.usingItem)
        {"getIconIndex(Laan;ILyw;Laan;I)I", "yr"}};
    private final String container;
    private final String interaction;
    private final String onAdded;
    private final String create;
    private final String useBlock;
    private final String stack;
    private final String player;
    private final String world;

    public ForgeSites(Mappings mappings) {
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
        menu = mappings.mapClass("intermediary", U + "C_87711245");
        render = mappings.mapMethod("intermediary", U + "C_85740840", "m_93956703", "(IIF)V") + "(IIF)V";
        block = mappings.mapClass("intermediary", U + "C_81592558");
        String eventDesc = "(L" + U + "C_64041439;IIIII)V";
        event = new String[] {mappings.mapMethod("intermediary", U + "C_81592558", "m_95985470", eventDesc),
            mappings.mapDescriptor("intermediary", eventDesc)};
        String entityDesc = "(III)L" + U + "C_40735137;";
        blockEntity = new String[] {mappings.mapMethod("intermediary", U + "C_64041439", "m_40611090", entityDesc),
            mappings.mapDescriptor("intermediary", entityDesc)};
    }

    private final String menu;
    private final String render;
    private final String block;
    private final String[] event;
    private final String[] blockEntity;

    /** Whether the bridge's game patches call this Forge hook (1.2.5 name and descriptor) of the class. */
    public static boolean hooked(Era125Names names, String type, String hook) {
        for (String[] site : HOOKED) {
            if (site[0].equals(hook) && Era125Members.descends(names, type, site[1], 0)) {
                return true;
            }
        }
        return false;
    }

    /** The runtime names of the patched classes. */
    public Set<String> targets() {
        return new HashSet<>(Arrays.asList(container, interaction, menu));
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
                } else if (type.equals(menu) && (n + d).equals(render)) {
                    return mouse(next);
                }
                return type.equals(interaction) && (n + d).equals(useBlock) ? useFirst(next, version) : next;
            }

            @Override
            public void visitEnd() {
                if (type.equals(container)) {
                    blockEvent(super.visitMethod(Opcodes.ACC_PUBLIC, event[0], event[1], null, null));
                }
                super.visitEnd();
            }
        }, 0);
        return writer.toByteArray();
    }

    /** Opens with {@code Screens.mouse(mouseX, mouseY)}. */
    private static MethodVisitor mouse(MethodVisitor next) {
        return new MethodVisitor(Opcodes.ASM9, next) {
            @Override
            public void visitCode() {
                super.visitCode();
                super.visitVarInsn(Opcodes.ILOAD, 1);
                super.visitVarInsn(Opcodes.ILOAD, 2);
                super.visitMethodInsn(Opcodes.INVOKESTATIC, Era125Members.HELPERS + "Screens", "mouse", "(II)V", false);
            }

            @Override
            public void visitMaxs(int stackSize, int locals) {
                super.visitMaxs(Math.max(stackSize, 2), locals);
            }
        };
    }

    /**
     * {@code BlockWithBlockEntity}'s block event: Beta's {@code Block} one, then the block entity's 1.2.5
     * {@code receiveClientEvent} ({@code BlockEntities.event}).
     */
    private void blockEvent(MethodVisitor m) {
        m.visitCode();
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitVarInsn(Opcodes.ALOAD, 1);
        for (int local = 2; local <= 6; local++) {
            m.visitVarInsn(Opcodes.ILOAD, local);
        }
        m.visitMethodInsn(Opcodes.INVOKESPECIAL, block, event[0], event[1], false);
        m.visitVarInsn(Opcodes.ALOAD, 1);
        for (int local = 2; local <= 4; local++) {
            m.visitVarInsn(Opcodes.ILOAD, local);
        }
        m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, world, blockEntity[0], blockEntity[1], false);
        m.visitVarInsn(Opcodes.ILOAD, 5);
        m.visitVarInsn(Opcodes.ILOAD, 6);
        String entity = blockEntity[1].substring(blockEntity[1].indexOf(')') + 1);
        m.visitMethodInsn(Opcodes.INVOKESTATIC, Era125Members.HELPERS + "BlockEntities", "event", "(" + entity + "II)V",
                false);
        m.visitInsn(Opcodes.RETURN);
        m.visitMaxs(7, 7);
        m.visitEnd();
    }

    /**
     * {@code createBlockEntity()} becomes {@code Blocks.placed(this, world, x, y, z)}, and the world's
     * {@code setBlockEntity} that takes it {@code Blocks.setPlaced}, which sets none for a mod block that makes none
     * for its metadata, as Forge's world takes no {@code null} block entity.
     */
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
                } else if (opcode == Opcodes.INVOKEVIRTUAL && owner.equals(world) && desc.startsWith("(IIIL")
                        && desc.endsWith(";)V")) {
                    super.visitMethodInsn(Opcodes.INVOKESTATIC, Era125Members.HELPERS + "Blocks", "setPlaced",
                            "(L" + world + ";" + desc.substring(1), false);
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
