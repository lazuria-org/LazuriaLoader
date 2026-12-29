package lazuria.multiplayer.modcode;

import java.util.function.BinaryOperator;
import lazuria.api.AdapterContext;
import lazuria.api.Mappings;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * The player a mod's code means when it reads the game's own player (rule {@code mods.local-player}).
 * Single player has one player, and a mod's entity reads it to follow it, spare it or fight beside it. On
 * a host the game's player is the host's own (on a dedicated host one that stands for no one), so an
 * entity ticking next to a guest reads a player far away: an ally that should let go of its player keeps
 * it as its target. A read in a mod's instance method answers the real player nearest that object when it
 * is an entity, a block entity or a block at a known place and no guest's action runs.
 */
public final class ModLocalPlayer {
    /** (the game's player, the object whose method reads it) to the player it means; set while a host runs. */
    public static volatile BinaryOperator<Object> nearest;

    /** A block is shared by every place it stands, so only its method arguments give its place. */
    public interface BlockRead {
        Object at(Object player, Object reader, Object world, int x, int y, int z);
    }

    public static volatile BlockRead block;

    public static Object at(Object player, Object reader, Object world, int x, int y, int z) {
        BlockRead read = block;
        return read == null ? of(player, reader) : read.at(player, reader, world, x, y, z);
    }

    private static final String SELF = "lazuria/multiplayer/modcode/ModLocalPlayer";

    private ModLocalPlayer() {
    }

    /** The rewritten read: the game's player, or the one {@link #nearest} names for this reader. */
    public static Object of(Object player, Object reader) {
        BinaryOperator<Object> to = nearest;
        return to == null ? player : to.apply(player, reader);
    }

    public static void register(AdapterContext context) {
        Mappings names = context.mappings();
        String game = names.mapClass("official", "net/minecraft/client/Minecraft");
        String field = names.mapField("official", "net/minecraft/client/Minecraft", "h", "Ldc;");
        String type = names.mapDescriptor("official", "Ldc;");
        String world = names.mapDescriptor("official", "Lfd;");
        NetworkWorldTest.register(context, "mod-local-player", (name, bytes) -> rewrite(bytes, game, field, type, world), game);
    }

    /** A mod class with each read of the game's player in its instance methods rewritten, else null. */
    public static byte[] rewrite(byte[] bytes, String game, String field, String type) {
        return rewrite(bytes, game, field, type, "Lfd;");
    }

    static byte[] rewrite(byte[] bytes, String game, String field, String type, String world) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        boolean changed = false;
        for (MethodNode method : node.methods) {
            if ((method.access & Opcodes.ACC_STATIC) != 0 || method.name.equals("<init>")) {
                continue; // no reader, or one not built yet
            }
            InsnList code = method.instructions;
            boolean place = method.desc.startsWith("(" + world + "III") && keptArguments(method);
            for (AbstractInsnNode insn = code.getFirst(); insn != null; insn = insn.getNext()) {
                if (insn.getOpcode() == Opcodes.GETFIELD && read(insn, game, field, type)) {
                    InsnList call = new InsnList();
                    call.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    if (place) {
                        call.add(new VarInsnNode(Opcodes.ALOAD, 1));
                        for (int axis = 2; axis <= 4; axis++) {
                            call.add(new VarInsnNode(Opcodes.ILOAD, axis));
                        }
                    }
                    String args = place ? "Ljava/lang/Object;III" : "";
                    call.add(new MethodInsnNode(Opcodes.INVOKESTATIC, SELF, place ? "at" : "of",
                            "(Ljava/lang/Object;Ljava/lang/Object;" + args + ")Ljava/lang/Object;", false));
                    call.add(new TypeInsnNode(Opcodes.CHECKCAST, Type.getType(type).getInternalName()));
                    AbstractInsnNode last = call.getLast();
                    code.insert(insn, call);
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

    /** A mod may reuse a parameter slot for another type or move the coordinates while it works. */
    private static boolean keptArguments(MethodNode method) {
        for (AbstractInsnNode i : method.instructions) {
            if (i instanceof VarInsnNode && ((VarInsnNode) i).var <= 4
                    && i.getOpcode() >= Opcodes.ISTORE && i.getOpcode() <= Opcodes.ASTORE) {
                return false;
            }
            if (i instanceof org.objectweb.asm.tree.IincInsnNode && ((org.objectweb.asm.tree.IincInsnNode) i).var <= 4) {
                return false;
            }
        }
        return true;
    }

    private static boolean read(AbstractInsnNode insn, String game, String field, String type) {
        FieldInsnNode f = (FieldInsnNode) insn;
        return f.owner.equals(game) && f.name.equals(field) && f.desc.equals(type);
    }
}
