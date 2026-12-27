package lazuria.multiplayer.modcode;

import java.io.File;
import java.util.function.BiFunction;
import lazuria.api.AdapterContext;
import lazuria.api.Mappings;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * The files a mod's player base keeps beside the game's save (rule {@code players.own-mod-files}). Single
 * player has one player, so the Aether writes "the player's" worn accessories to {@code aether.dat} in the
 * world's folder and MangoTweaks the crafting grid to {@code mangotweaks.dat}. On a host each player's save
 * wrote over the one before: a guest came back with no accessories, or with those of the player saved last.
 * A file a player base names there is the player's own for a guest; the host's own player, single player
 * and files elsewhere keep theirs.
 */
public final class PlayerOwnFiles {
    /** The player and the file its mod names, answering the file to use; null while no host runs. */
    public static volatile BiFunction<Object, File, File> own;

    private static final String SELF = "lazuria/multiplayer/modcode/PlayerOwnFiles";
    private static final String BASE = "PlayerBase";

    private PlayerOwnFiles() {
    }

    /** The rewritten {@code new File(...)}: the file as it is, or the guest's own. */
    public static File of(File file, Object player) {
        BiFunction<Object, File, File> owner = own;
        return owner == null ? file : owner.apply(player, file);
    }

    public static void register(AdapterContext context) {
        Mappings names = context.mappings();
        String player = "L" + names.mapClass("official", "dc") + ";";
        NetworkWorldTest.register(context, "player-own-files", (name, bytes) -> rewrite(bytes, player), BASE);
    }

    /** A class extending PlayerAPI's base with each file it names asking {@link #of} for its player, else null. */
    public static byte[] rewrite(byte[] bytes, String player) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        if (!BASE.equals(node.superName)) {
            return null;
        }
        boolean changed = false;
        for (MethodNode method : node.methods) {
            if ((method.access & Opcodes.ACC_STATIC) != 0 || method.name.equals("<init>")) {
                continue;
            }
            InsnList code = method.instructions;
            for (AbstractInsnNode insn = code.getFirst(); insn != null; insn = insn.getNext()) {
                if (names(insn)) {
                    InsnList ask = new InsnList();
                    ask.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    ask.add(new FieldInsnNode(Opcodes.GETFIELD, node.name, "player", player));
                    ask.add(new MethodInsnNode(Opcodes.INVOKESTATIC, SELF, "of",
                            "(Ljava/io/File;Ljava/lang/Object;)Ljava/io/File;", false));
                    AbstractInsnNode last = ask.getLast();
                    code.insert(insn, ask);
                    insn = last;
                    changed = true;
                }
            }
        }
        if (!changed) {
            return null;
        }
        ClassWriter out = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        node.accept(out);
        return out.toByteArray();
    }

    /** Whether {@code insn} builds a file of a folder and a name. */
    private static boolean names(AbstractInsnNode insn) {
        return insn.getOpcode() == Opcodes.INVOKESPECIAL && ((MethodInsnNode) insn).owner.equals("java/io/File")
                && ((MethodInsnNode) insn).desc.equals("(Ljava/io/File;Ljava/lang/String;)V");
    }
}
