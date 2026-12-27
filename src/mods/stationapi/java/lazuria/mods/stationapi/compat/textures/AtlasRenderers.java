package lazuria.mods.stationapi.compat.textures;

import java.util.Iterator;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Who draws the terrain and item sprites when classic mods and StationAPI share the game
 * (docs/resolver/screen.md, "Textures"): the game's own renderers, with StationAPI's mixins. InfSprites draws the
 * classic indices past the game's 256 from more images of 256 sprites each: it puts a subclass of its own in the place
 * of each renderer of the game (its {@code *Proxy} classes: the world, its chunks, blocks, dropped, held and shown
 * items, particles, the texture manager), whose methods are copies of the game's that read such images. With
 * StationAPI there is one atlas, where the classic indices have sprites of their own numbers
 * ({@link ClassicSprites}), and StationAPI and its mods mix into the game's methods, which the copies hide: an item
 * shows a piece of the atlas, a chunk distance a mod chose never arrives and the world is laid out again each frame.
 * Here the copies give way: the subclasses keep the game's methods, and InfSprites leaves the game's renderers in
 * place. Its longer index tables stay, as the classic mods take their indices from them. A mod that draws an index past
 * 256 itself asks InfSprites for the image or for the tessellator of its sheet, which nobody draws here: it gets the
 * game's, and {@link OwnSheets} keeps which sheet its coordinates name.
 */
public final class AtlasRenderers {
    private static final String PACKAGE = "net/mine_diver/infsprites/";
    private static final String GAME = "net/minecraft/";
    private static final String TESSELLATOR = GAME + "unmapped/C_96603444";

    private AtlasRenderers() {
    }

    public static boolean applies(String name) {
        return name.startsWith(PACKAGE);
    }

    /** The class with its copies of the game's methods gone, or its putting renderers in place; else null. */
    public static byte[] patch(String name, byte[] bytes) {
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
            } else if (name.equals(PACKAGE + "render/Tessellators") && method.name.equals("getWorldTessellator")) {
                body(method, new VarInsnNode(Opcodes.ILOAD, 0), further(),
                        new FieldInsnNode(Opcodes.GETSTATIC, TESSELLATOR, "f_99414865", "L" + TESSELLATOR + ";"),
                        new InsnNode(Opcodes.ARETURN));
                changed = true;
            } else if (name.equals(PACKAGE + "render/TextureManager")
                    && (method.name.equals("getTerrain") || method.name.equals("getGuiItems"))) {
                gameSheet(method);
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

    /** The method asked for the game's own sheet, whichever it was asked for, and the one asked for kept. */
    private static void gameSheet(MethodNode method) {
        for (AbstractInsnNode insn : method.instructions.toArray()) {
            if (insn.getOpcode() == Opcodes.ILOAD && ((VarInsnNode) insn).var == 0) {
                method.instructions.set(insn, new InsnNode(Opcodes.ICONST_0));
            } else if (insn.getOpcode() == Opcodes.IRETURN) {
                method.instructions.insertBefore(insn, new VarInsnNode(Opcodes.ILOAD, 0));
                method.instructions.insertBefore(insn, further());
            }
        }
    }

    private static MethodInsnNode further() {
        return new MethodInsnNode(Opcodes.INVOKESTATIC, OwnSheets.class.getName().replace('.', '/'), "furtherSheet",
                "(I)V", false);
    }

    private static void body(MethodNode method, AbstractInsnNode... code) {
        method.instructions = new InsnList();
        for (AbstractInsnNode insn : code) {
            method.instructions.add(insn);
        }
        method.tryCatchBlocks.clear();
        method.localVariables = null;
    }
}
