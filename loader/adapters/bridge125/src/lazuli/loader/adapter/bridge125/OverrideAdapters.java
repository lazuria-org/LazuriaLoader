package lazuli.loader.adapter.bridge125;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * Mod methods overriding a 1.2.5 game method Beta lacks, which Beta's code would never call. Each is
 * either adapted here, so Beta calls it, or left out because 1.2.5's game only calls it for what
 * Beta has no form of; any other is refused by the reference check.
 *
 * <ul>
 *   <li>{@code GuiContainer.drawGuiContainerBackgroundLayer(partial, mouseX, mouseY)} (1.2.5): the mod
 *       class gets Beta's {@code renderMenuBackground(partial)}, which calls it with the mouse
 *       position Beta's menu screen had when it began drawing ({@code api/era/Screens}).
 *   <li>{@code TileEntity.receiveClientEvent(a, b)}: Beta's block with a block entity hands a block
 *       event to it ({@link ForgeSites}).
 * </ul>
 */
final class OverrideAdapters {
    private static final String U = "net/minecraft/unmapped/";
    /** 1.2.5's menu screen and its background method, by 1.2.5 name and descriptor. */
    private static final String MENU = "gb";
    private static final String BACKGROUND = "a(FII)V";

    /**
     * 1.2.5 methods (declaring class, name, descriptor) whose override Beta never needs: 1.2.5 calls
     * them only for what Beta lacks: an inventory's item on closing (1.2.5 asks its own crafting
     * grids only), an item's rarity colour, enchantment glint, enchantability and whether its tag
     * goes to multiplayer clients.
     */
    private static final Set<String> UNUSED = new HashSet<>(Arrays.asList("io.b(I)Laan;", "yr.f(Laan;)Lfo;",
            "yr.e(Laan;)Z", "yr.b()I", "yr.k()Z"));

    private OverrideAdapters() {
    }

    /** Whether Beta reaches a mod class's override of this 1.2.5 method, or does not need to. */
    static boolean covered(Era125Names names, String type, String name, String desc) {
        String member = name + desc;
        return member.equals(BACKGROUND) && Era125Members.descends(names, type, MENU, 0)
                || member.equals("b(II)V") && Era125Members.descends(names, type, Era125Members.TILE_ENTITY, 0)
                || unused(names, type, member, 0);
    }

    /** Whether a parent declares the member as one Beta does not need or the bridge's helper calls by name. */
    private static boolean unused(Era125Names names, String type, String member, int depth) {
        if (UNUSED.contains(type + "." + member) || Era125Members.redirects().contains(type + "." + member)) {
            return true;
        }
        for (String parent : depth > 64 ? java.util.Collections.<String>emptyList() : names.parents(type)) {
            if (unused(names, parent, member, depth + 1)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Wraps the remapped class's writer: a menu screen declaring 1.2.5's background method gets Beta's
     * {@code renderMenuBackground(float)} calling it. {@code bytes} is the class in 1.2.5 names.
     */
    static ClassVisitor wrap(Era125Names names, byte[] bytes, ClassVisitor next) {
        ClassReader reader = new ClassReader(bytes);
        String self = reader.getClassName();
        if (!Era125Members.descends(names, self, MENU, 0) || !RuntimeMembers.declares(bytes, "a", "(FII)V", true)) {
            return next;
        }
        Era125Names.Member own = names.resolve(self, "a", "(FII)V", true);
        String[] target = names.runtime(own, true);
        String[] beta = names.runtime(new Era125Names.Member(U + "C_87711245", "m_98661498", "(F)V"), true);
        String runtimeSelf = names.runtimeClass(self);
        return new ClassVisitor(Opcodes.ASM9, next) {
            @Override
            public void visitEnd() {
                MethodVisitor m = super.visitMethod(Opcodes.ACC_PUBLIC, beta[1], beta[2], null, null);
                m.visitCode();
                m.visitVarInsn(Opcodes.ALOAD, 0);
                m.visitVarInsn(Opcodes.FLOAD, 1);
                m.visitMethodInsn(Opcodes.INVOKESTATIC, Era125Members.HELPERS + "Screens", "mouseX", "()I", false);
                m.visitMethodInsn(Opcodes.INVOKESTATIC, Era125Members.HELPERS + "Screens", "mouseY", "()I", false);
                m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, runtimeSelf, target[1], target[2], false);
                m.visitInsn(Opcodes.RETURN);
                m.visitMaxs(4, 2);
                m.visitEnd();
                super.visitEnd();
            }
        };
    }
}
