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
import org.objectweb.asm.tree.FrameNode;
import org.objectweb.asm.tree.IincInsnNode;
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

    /** (the game's statistics, the object whose method reads them) to those of the player it means; set as {@link #nearest}. */
    public static volatile BinaryOperator<Object> stats;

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

    /** A mod's creature that asks what "the player" has reached asks it of the one it means (rule guest.own-statistics). */
    public static Object stats(Object own, Object reader) {
        BinaryOperator<Object> to = stats;
        return to == null ? own : to.apply(own, reader);
    }

    public static void register(AdapterContext context) {
        Mappings names = context.mappings();
        String game = names.mapClass("official", "net/minecraft/client/Minecraft");
        String field = names.mapField("official", "net/minecraft/client/Minecraft", "h", "Ldc;");
        String type = names.mapDescriptor("official", "Ldc;");
        String world = names.mapDescriptor("official", "Lfd;");
        String stats = names.mapField("official", "net/minecraft/client/Minecraft", "I", "Lxi;");
        String kept = names.mapDescriptor("official", "Lxi;");
        NetworkWorldTest.register(context, "mod-local-player", (name, bytes) -> rewrite(bytes, game, field, type, world), game);
        NetworkWorldTest.register(context, "mod-local-stats", (name, bytes) -> statistics(bytes, game, stats, kept), names.mapClass(
                "official", "xi"));
    }

    /** A mod class with each read of the game's player in its instance methods rewritten, else null. */
    public static byte[] rewrite(byte[] bytes, String game, String field, String type) {
        return rewrite(bytes, game, field, type, "Lfd;");
    }

    static byte[] rewrite(byte[] bytes, String game, String field, String type, String world) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, ClassReader.EXPAND_FRAMES);
        boolean changed = false;
        for (MethodNode method : node.methods) {
            if ((method.access & Opcodes.ACC_STATIC) != 0 || method.name.equals("<init>")
                    || !kept(method, 0, 0)) {
                continue; // no reader, or one not built yet
            }
            InsnList code = method.instructions;
            boolean place = method.desc.startsWith("(" + world + "III") && kept(method, 1, 4);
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

    /** A mod class with each read of the game's statistics in its instance methods rewritten, else null. */
    public static byte[] statistics(byte[] bytes, String game, String field, String type) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, ClassReader.EXPAND_FRAMES);
        boolean changed = false;
        for (MethodNode method : node.methods) {
            boolean own = (method.access & Opcodes.ACC_STATIC) == 0 && !method.name.equals("<init>") && kept(method, 0, 0);
            for (AbstractInsnNode insn : own ? method.instructions.toArray() : new AbstractInsnNode[0]) {
                if (insn.getOpcode() == Opcodes.GETFIELD && read(insn, game, field, type)) {
                    InsnList call = new InsnList();
                    call.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    call.add(new MethodInsnNode(Opcodes.INVOKESTATIC, SELF, "stats",
                            "(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;", false));
                    call.add(new TypeInsnNode(Opcodes.CHECKCAST, Type.getType(type).getInternalName()));
                    method.instructions.insert(insn, call);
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

    /** Only reload arguments the mod left intact. A long or double also takes the next slot.
     * A stack map can discard an unused argument even without a store. These signatures start with
     * single-slot arguments, a reference at first and any following coordinates as ints.
     */
    static boolean kept(MethodNode method, int first, int last) {
        for (AbstractInsnNode i : method.instructions) {
            int op = i.getOpcode();
            if (op >= Opcodes.ISTORE && op <= Opcodes.ASTORE) {
                int slot = ((VarInsnNode) i).var;
                int end = op == Opcodes.LSTORE || op == Opcodes.DSTORE ? slot + 1 : slot;
                if (slot <= last && end >= first) {
                    return false;
                }
            } else if (i instanceof IincInsnNode) {
                int slot = ((IincInsnNode) i).var;
                if (slot >= first && slot <= last) {
                    return false;
                }
            } else if (i instanceof FrameNode) {
                java.util.List<Object> locals = ((FrameNode) i).local;
                if (locals.size() <= last || !(locals.get(first) instanceof String)) {
                    return false;
                }
                for (int slot = first + 1; slot <= last; slot++) {
                    if (!Opcodes.INTEGER.equals(locals.get(slot))) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    private static boolean read(AbstractInsnNode insn, String game, String field, String type) {
        FieldInsnNode f = (FieldInsnNode) insn;
        return f.owner.equals(game) && f.name.equals(field) && f.desc.equals(type);
    }
}
