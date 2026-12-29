package lazuria.mods.patches.buildcraft;

import lazuria.api.AdapterContext;
import lazuria.mods.patches.HostedMod;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** The library completes an import long after its depositor may have closed the screen. */
public final class BlueprintPatch extends HostedMod {
    private static final String SHA = "8bdc1bd2798ef1ead0570f19a61b1db3c776644ffeb2978da28941d976c0a085";
    private static final String TILE = "buildcraft/builders/TileBlueprintLibrary";
    private static final String INDEX = "lazuria$depositor";

    @Override
    public String id() {
        return "mod-patch.blueprint-depositor";
    }

    @Override
    public void configure(AdapterContext context) {
        patch(context, SHA, BlueprintPatch::remember, TILE, "era125/" + TILE);
    }

    /** Keep the index, not a reference to the player and the world it was in. */
    static boolean remember(ClassNode node) {
        MethodNode start = null;
        MethodNode finish = null;
        AbstractInsnNode progress = null;
        MethodInsnNode index = null;
        MethodInsnNode game = null;
        FieldInsnNode player = null;
        for (MethodNode method : node.methods) {
            for (AbstractInsnNode i : method.instructions) {
                if (method.desc.startsWith("(IL") && i.getOpcode() == Opcodes.PUTFIELD
                        && ((FieldInsnNode) i).name.equals("progressIn") && i.getPrevious().getOpcode() == Opcodes.ICONST_1) {
                    start = method;
                    progress = i;
                }
                if (!method.desc.equals("()V")) {
                    continue;
                }
                if (i.getOpcode() == Opcodes.INVOKESTATIC && ((MethodInsnNode) i).name.equals("getPlayerIndex")) {
                    finish = method;
                    index = (MethodInsnNode) i;
                    for (AbstractInsnNode p = i.getPrevious(); p != null; p = p.getPrevious()) {
                        if (p.getOpcode() == Opcodes.GETFIELD && p.getPrevious() instanceof MethodInsnNode
                                && p.getPrevious().getOpcode() == Opcodes.INVOKESTATIC) {
                            player = (FieldInsnNode) p;
                            game = (MethodInsnNode) p.getPrevious();
                            break;
                        }
                    }
                }
            }
        }
        if (start == null || finish == null || game == null || !finish.instructions.contains(game)
                || !game.desc.equals("()L" + player.owner + ";")) {
            return false;
        }
        String type = Type.getReturnType(index.desc).getDescriptor();
        node.visitField(Opcodes.ACC_PRIVATE | Opcodes.ACC_TRANSIENT, INDEX, type, null, null).visitEnd();
        InsnList save = new InsnList();
        save.add(new VarInsnNode(Opcodes.ALOAD, 0));
        save.add(game.clone(null));
        save.add(player.clone(null));
        save.add(index.clone(null));
        save.add(new FieldInsnNode(Opcodes.PUTFIELD, node.name, INDEX, type));
        start.instructions.insert(progress, save);
        // Leave the other lookups alone. Paging a list is still a question for the viewer.
        InsnList load = new InsnList();
        load.add(new InsnNode(Opcodes.POP));
        load.add(new VarInsnNode(Opcodes.ALOAD, 0));
        load.add(new FieldInsnNode(Opcodes.GETFIELD, node.name, INDEX, type));
        finish.instructions.insertBefore(index, load);
        finish.instructions.remove(index);
        return true;
    }
}
