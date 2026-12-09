package lazuli.loader.adapter.host;

import java.util.function.BinaryOperator;
import lazuli.loader.spi.AdapterContext;
import lazuli.loader.spi.ClassTransform;
import lazuli.loader.spi.Mappings;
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
 * is an entity of a host's world and no guest's action runs; every other read is the original one.
 */
public final class ModLocalPlayer {
    /** (the game's player, the object whose method reads it) to the player it means; set while a host runs. */
    public static volatile BinaryOperator<Object> nearest;

    private static final String SELF = "lazuli/loader/adapter/host/ModLocalPlayer";

    private ModLocalPlayer() {
    }

    /** The rewritten read: the game's player, or the one {@link #nearest} names for this reader. */
    public static Object of(Object player, Object reader) {
        BinaryOperator<Object> to = nearest;
        return to == null ? player : to.apply(player, reader);
    }

    static void register(AdapterContext context) {
        Mappings names = context.mappings();
        String game = names.mapClass("official", "net/minecraft/client/Minecraft");
        String field = names.mapField("official", "net/minecraft/client/Minecraft", "h", "Ldc;");
        String type = names.mapDescriptor("official", "Ldc;");
        context.transforms().register("mod-local-player", ClassTransform.Phase.PATCH, 0, ClassTransform.Scope.ANY,
                NetworkWorldTest.targets(context, game), (name, bytes) -> rewrite(bytes, game, field, type));
    }

    /** A mod class with each read of the game's player in its instance methods rewritten, else null. */
    static byte[] rewrite(byte[] bytes, String game, String field, String type) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        boolean changed = false;
        for (MethodNode method : node.methods) {
            if ((method.access & Opcodes.ACC_STATIC) != 0 || method.name.equals("<init>")) {
                continue; // no reader, or one not built yet
            }
            InsnList code = method.instructions;
            for (AbstractInsnNode insn = code.getFirst(); insn != null; insn = insn.getNext()) {
                if (insn.getOpcode() == Opcodes.GETFIELD && read(insn, game, field, type)) {
                    InsnList call = new InsnList();
                    call.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    call.add(new MethodInsnNode(Opcodes.INVOKESTATIC, SELF, "of",
                            "(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;", false));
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

    private static boolean read(AbstractInsnNode insn, String game, String field, String type) {
        FieldInsnNode f = (FieldInsnNode) insn;
        return f.owner.equals(game) && f.name.equals(field) && f.desc.equals(type);
    }
}
