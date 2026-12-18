package lazuli.loader.adapter.stationapi.compat;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodNode;

/** What classic mods draw under StationAPI's renderer keeps its texture. */
public final class SheetTests {
    private static final String MANAGER = "net/minecraft/unmapped/C_82920792";

    private SheetTests() {
    }

    /** InfSprites' copy of a game method leaves its subclass; a method the mod named itself stays. */
    public static void testInfSpritesCopiesOfTheGameLeave() {
        String name = "net/mine_diver/infsprites/proxy/RenderGlobalProxy";
        ClassNode proxy = node(name, "net/minecraft/unmapped/C_85125467");
        proxy.methods.add(empty("m_12345678"));
        proxy.methods.add(empty("pages"));
        ClassNode out = read(AtlasRenderers.patch(name, bytes(proxy)));
        check(out.methods.size() == 1 && out.methods.get(0).name.equals("pages"), "the copy stayed or its own left");
        check(AtlasRenderers.patch(name, bytes(node(name, "java/lang/Object"))) == null, "a class of its own changed");
    }

    /** A binder that binds an image of its own is no terrain binder. */
    public static void testABinderOfItsOwnImageKeepsIt() {
        ClassNode binder = node("forestry/LiquidFX", ClassicTextures.BINDER);
        check(!OwnImages.replacesBind(binder), "a terrain binder was taken for one with its own image");
        binder.methods.add(new MethodNode(Opcodes.ACC_PUBLIC, "m_84964034", "(L" + MANAGER + ";)V", null, null));
        check(OwnImages.replacesBind(binder), "the binder's own image was not seen");
    }

    private static MethodNode empty(String name) {
        MethodNode method = new MethodNode(Opcodes.ACC_PUBLIC, name, "()V", null, null);
        method.instructions.add(new InsnNode(Opcodes.RETURN));
        return method;
    }

    private static ClassNode node(String name, String superName) {
        ClassNode node = new ClassNode();
        node.version = Opcodes.V1_8;
        node.access = Opcodes.ACC_PUBLIC;
        node.name = name;
        node.superName = superName;
        return node;
    }

    private static byte[] bytes(ClassNode node) {
        ClassWriter writer = new ClassWriter(0);
        node.accept(writer);
        return writer.toByteArray();
    }

    private static ClassNode read(byte[] bytes) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, ClassReader.SKIP_FRAMES);
        return node;
    }

    private static void check(boolean holds, String message) {
        if (!holds) {
            throw new AssertionError(message);
        }
    }
}
