package lazuria.mods.patches.forestry;

import java.lang.reflect.Proxy;
import lazuria.api.Mappings;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

public final class TreeHeightTests implements Opcodes {
    private TreeHeightTests() {
    }

    public static void testClearanceUsesTheWorldHeight() {
        Mappings names = (Mappings) Proxy.newProxyInstance(TreeHeightTests.class.getClassLoader(),
                new Class<?>[] {Mappings.class}, (p, method, args) ->
                        args[1].toString().replace("Lfd;", "LWorld;").replace("Lxp;", "LView;"));
        ClassNode node = new ClassNode();
        MethodNode m = new MethodNode(ACC_STATIC, "getWorldHeigth", "(LWorld;)I", null, null);
        m.visitIntInsn(SIPUSH, 256);
        m.visitInsn(IRETURN);
        node.methods.add(m);
        if (!TreeHeightPatch.height(node, names) || TreeHeightPatch.height(node, names)) {
            throw new AssertionError("replace just the fixed ceiling");
        }
        MethodInsnNode height = (MethodInsnNode) m.instructions.get(1);
        if (m.instructions.size() != 3 || m.instructions.getFirst().getOpcode() != ALOAD
                || !height.owner.endsWith("/era/Lights") || !height.name.equals("height")
                || !height.desc.equals("(LView;)I") || m.instructions.getLast().getOpcode() != IRETURN) {
            throw new AssertionError("the same height a mod gets by asking the world");
        }
    }
}
