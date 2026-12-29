package lazuria.multiplayer.modcode;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import lazuria.api.AdapterContext;
import lazuria.api.ClassTransform;
import lazuria.api.Mappings;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;

/**
 * A mod can copy Minecraft.player at a tick and read that copy from another class during a use.
 * Only a direct copy means the local player. Machines keep their own artificial players too.
 */
public final class PlayerCache {
    private static final String SELF = "lazuria/multiplayer/modcode/PlayerCache";
    private static final Set<String> COPIES = ConcurrentHashMap.newKeySet();
    private static final ThreadLocal<Object> ACTOR = new ThreadLocal<>();

    private PlayerCache() {
    }

    /** A guest's action can call another guest's code and then carry on. */
    public static Object enter(Object player) {
        Object previous = ACTOR.get();
        if (player == null) {
            ACTOR.remove();
        } else {
            ACTOR.set(player);
        }
        return previous;
    }

    public static void wrote(String field, boolean copy) {
        if (copy) {
            COPIES.add(field);
        } else {
            COPIES.remove(field);
        }
    }

    public static Object read(Object saved, String field) {
        Object actor = ACTOR.get();
        return actor != null && saved != null && COPIES.contains(field) ? actor : saved;
    }

    public static void register(AdapterContext context) {
        Mappings names = context.mappings();
        String game = "net/minecraft/client/Minecraft";
        String owner = names.mapClass("official", game);
        String field = names.mapField("official", game, "h", "Ldc;");
        String local = names.mapDescriptor("official", "Ldc;");
        String player = names.mapDescriptor("official", "Lgs;");
        // See the assignment before the rewrite of an entity's read inserts its own question.
        context.transforms().register("player-cache", ClassTransform.Phase.PATCH, -1, ClassTransform.Scope.MOD, null,
                NetworkWorldTest.naming((name, bytes) -> rewrite(bytes, owner, field, local, player), local, player));
    }

    static byte[] rewrite(byte[] bytes, String game, String field, String local, String player) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        boolean changed = false;
        for (MethodNode m : node.methods) {
            for (AbstractInsnNode i : m.instructions.toArray()) {
                if (i.getOpcode() != Opcodes.GETSTATIC && i.getOpcode() != Opcodes.PUTSTATIC) {
                    continue;
                }
                FieldInsnNode f = (FieldInsnNode) i;
                if (!f.desc.equals(player) && !f.desc.equals(local)) {
                    continue;
                }
                InsnList call = new InsnList();
                call.add(new LdcInsnNode(f.owner + "." + f.name + ":" + f.desc));
                if (i.getOpcode() == Opcodes.PUTSTATIC) {
                    boolean copy = direct(i.getPrevious(), game, field, local);
                    call.add(new InsnNode(copy ? Opcodes.ICONST_1 : Opcodes.ICONST_0));
                    call.add(new MethodInsnNode(Opcodes.INVOKESTATIC, SELF, "wrote", "(Ljava/lang/String;Z)V", false));
                } else {
                    call.add(new MethodInsnNode(Opcodes.INVOKESTATIC, SELF, "read",
                            "(Ljava/lang/Object;Ljava/lang/String;)Ljava/lang/Object;", false));
                    call.add(new TypeInsnNode(Opcodes.CHECKCAST, Type.getType(f.desc).getInternalName()));
                }
                m.instructions.insert(i, call);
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

    private static boolean direct(AbstractInsnNode i, String game, String field, String local) {
        if (i == null || i.getOpcode() != Opcodes.GETFIELD) {
            return false;
        }
        FieldInsnNode f = (FieldInsnNode) i;
        return f.owner.equals(game) && f.name.equals(field) && f.desc.equals(local);
    }
}
