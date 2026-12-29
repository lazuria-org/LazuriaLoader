package lazuria.mods.patches.commands;

import lazuria.api.AdapterContext;
import lazuria.mods.patches.GuestMessages;
import lazuria.mods.patches.HostedMod;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** A command helper is built before the guest's first tick, when the game still points at another player. */
public final class CommandFilesPatch extends HostedMod {
    static final String BASE = "27d594a9c449cae6fad8c6e353f479062ee032d014f7438c7771b433cd6db7fd";
    static final String COPY = "b7dc6bc722348cf16f5970980d6da7ade5204870ba70dbf2864804bdb0a7024f";

    @Override
    public String id() {
        return "mod-patch.command-files";
    }

    @Override
    public void configure(AdapterContext context) {
        patch(context, GuestMessages.plays(context, BASE) ? BASE : COPY, CommandFilesPatch::separate, "PlayerHelper");
    }

    static boolean separate(ClassNode node) {
        String player = node.fields.stream().filter(f -> f.name.equals("ep")).map(f -> f.desc).findFirst().orElse(null);
        if (player == null) {
            return false;
        }
        int maps = 0;
        int files = 0;
        for (MethodNode m : node.methods) {
            if ((m.access & Opcodes.ACC_STATIC) != 0) {
                continue;
            }
            for (AbstractInsnNode i : m.instructions.toArray()) {
                if (i instanceof FieldInsnNode && ((FieldInsnNode) i).owner.equals(node.name)
                        && ((FieldInsnNode) i).name.equals("WAYPOINTS")) {
                    boolean put = i.getOpcode() == Opcodes.PUTSTATIC;
                    m.instructions.insertBefore(i, new VarInsnNode(Opcodes.ALOAD, 0));
                    if (put) {
                        m.instructions.insertBefore(i, new InsnNode(Opcodes.SWAP));
                    }
                    m.instructions.set(i, new FieldInsnNode(put ? Opcodes.PUTFIELD : Opcodes.GETFIELD, node.name,
                            "lazuria$places", ((FieldInsnNode) i).desc));
                    maps++;
                } else if (i.getOpcode() == Opcodes.INVOKESPECIAL && file((MethodInsnNode) i)
                        && (m.name.endsWith("Settings") || m.name.contains("Waypoints"))) {
                    InsnList own = new InsnList();
                    own.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    own.add(new FieldInsnNode(Opcodes.GETFIELD, node.name, "ep", player));
                    own.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "lazuria/multiplayer/modcode/PlayerOwnFiles",
                            "of", "(Ljava/io/File;Ljava/lang/Object;)Ljava/io/File;", false));
                    m.instructions.insert(i, own);
                    files++;
                }
            }
        }
        node.visitField(Opcodes.ACC_PRIVATE, "lazuria$places", "Ljava/util/HashMap;", null, null).visitEnd();
        return maps > 1 && files > 0;
    }

    private static boolean file(MethodInsnNode call) {
        return call.owner.equals("java/io/File") && call.desc.equals("(Ljava/io/File;Ljava/lang/String;)V");
    }
}
