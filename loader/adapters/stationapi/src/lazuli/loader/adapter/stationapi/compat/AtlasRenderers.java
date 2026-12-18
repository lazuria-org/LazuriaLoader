package lazuli.loader.adapter.stationapi.compat;

import java.util.Iterator;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Who draws the terrain and item sprites when classic mods and StationAPI share the game
 * (loader/docs/RESOLVER.md, "Textures"): the game's own renderers, with StationAPI's mixins. InfSprites draws the
 * classic indices past the game's 256 from more images of 256 sprites each: it puts a subclass of its own in the place
 * of each renderer of the game (its {@code *Proxy} classes: the world, its chunks, blocks, dropped, held and shown
 * items, particles, the texture manager), whose methods are copies of the game's that read such images. With
 * StationAPI there is one atlas, where the classic indices have sprites of their own numbers
 * ({@link ClassicSprites}), and StationAPI and its mods mix into the game's methods, which the copies hide: an item
 * shows a piece of the atlas, a chunk distance a mod chose never arrives and the world is laid out again each frame.
 * Here the copies give way: the subclasses keep the game's methods, and InfSprites leaves the game's renderers in
 * place. Its longer index tables stay, as the classic mods take their indices from them.
 */
final class AtlasRenderers {
    private static final String PACKAGE = "net/mine_diver/infsprites/";
    private static final String GAME = "net/minecraft/";

    private AtlasRenderers() {
    }

    static boolean applies(String name) {
        return name.startsWith(PACKAGE);
    }

    /** The class with its copies of the game's methods gone, or its putting renderers in place; else null. */
    static byte[] patch(String name, byte[] bytes) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        boolean changed = false;
        if (name.startsWith(PACKAGE + "proxy/") && name.endsWith("Proxy") && node.superName.startsWith(GAME)) {
            for (Iterator<MethodNode> methods = node.methods.iterator(); methods.hasNext();) {
                MethodNode method = methods.next();
                // the game's methods run under intermediary names; the mod's own keep the names it gave them
                if (method.name.matches("m_\\d+") && (method.access & (Opcodes.ACC_STATIC | Opcodes.ACC_ABSTRACT)) == 0) {
                    methods.remove();
                    changed = true;
                }
            }
        }
        for (MethodNode method : node.methods) {
            if (name.equals(PACKAGE + "proxy/transform/ProxyTransformer") && method.name.equals("createProxy")) {
                body(method, new VarInsnNode(Opcodes.ALOAD, 1), new InsnNode(Opcodes.ARETURN)); // the renderer it was given
                changed = true;
            } else if (name.equals(PACKAGE + "Core") && method.name.equals("postInit")) {
                body(method, new InsnNode(Opcodes.RETURN));
                changed = true;
            }
        }
        if (!changed) {
            return null;
        }
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        node.accept(writer);
        return writer.toByteArray();
    }

    private static void body(MethodNode method, org.objectweb.asm.tree.AbstractInsnNode... code) {
        method.instructions = new InsnList();
        for (org.objectweb.asm.tree.AbstractInsnNode insn : code) {
            method.instructions.add(insn);
        }
        method.tryCatchBlocks.clear();
        method.localVariables = null;
    }
}
