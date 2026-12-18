package lazuli.loader.core.pipeline;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Rule {@code classes.mixin-abstract} (loader/docs/RESOLVER.md, "Class ownership"): an abstract method a mixin adds
 * to a game class answers with nothing where a subclass never heard of it. The mixin's mod writes the method for
 * each subclass it knows, the game's. Another ecosystem's mod brings subclasses of its own, and the first call on
 * one ends the game: Better Than Modern asks each animal for its breeding food as a player clicks it, and
 * Thaumcraft's travelling trunk is an animal. The method gets a body: an empty list, set or map, zero or null.
 */
public final class MixinAbstracts {
    private static final String COLLECTIONS = "java/util/Collections";
    /** Per class being transformed: the methods it had before its mixins. */
    private static final Map<String, Set<String>> OWN = new ConcurrentHashMap<>();

    private MixinAbstracts() {
    }

    /** Before Mixin applies the class's mixins: notes the class's own methods. */
    public static void before(ClassNode target) {
        if ((target.access & Opcodes.ACC_ABSTRACT) == 0 || (target.access & Opcodes.ACC_INTERFACE) != 0) {
            return;
        }
        Set<String> own = new HashSet<>();
        for (MethodNode method : target.methods) {
            own.add(method.name + method.desc);
        }
        OWN.put(target.name, own);
    }

    /** Once the mixins are in: each abstract method they added answers with nothing. */
    public static void after(ClassNode target) {
        Set<String> own = OWN.remove(target.name);
        if (own == null) {
            return;
        }
        for (MethodNode method : target.methods) {
            if ((method.access & Opcodes.ACC_ABSTRACT) != 0 && !own.contains(method.name + method.desc)) {
                method.access &= ~Opcodes.ACC_ABSTRACT;
                answerNothing(method);
                System.err.println("lazuli-loader: classes.mixin-abstract: " + target.name + ": a mixin's "
                        + method.name + method.desc + " answers nothing in a subclass that lacks it");
            }
        }
    }

    private static void answerNothing(MethodNode method) {
        Type type = Type.getReturnType(method.desc);
        int locals = 1;
        for (Type argument : Type.getArgumentTypes(method.desc)) {
            locals += argument.getSize();
        }
        method.instructions.clear();
        String empty = emptyOf(type);
        if (empty != null) {
            method.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, COLLECTIONS, empty,
                    "()" + type.getDescriptor(), false));
        } else if (type.getSort() != Type.VOID) {
            method.instructions.add(new InsnNode(zero(type)));
        }
        method.instructions.add(new InsnNode(type.getOpcode(Opcodes.IRETURN)));
        method.maxStack = type.getSize();
        method.maxLocals = locals;
    }

    private static String emptyOf(Type type) {
        switch (type.getDescriptor()) {
            case "Ljava/util/List;":
                return "emptyList";
            case "Ljava/util/Set;":
                return "emptySet";
            case "Ljava/util/Map;":
                return "emptyMap";
            default:
                return null;
        }
    }

    private static int zero(Type type) {
        switch (type.getSort()) {
            case Type.LONG:
                return Opcodes.LCONST_0;
            case Type.FLOAT:
                return Opcodes.FCONST_0;
            case Type.DOUBLE:
                return Opcodes.DCONST_0;
            case Type.OBJECT:
            case Type.ARRAY:
                return Opcodes.ACONST_NULL;
            default:
                return Opcodes.ICONST_0;
        }
    }
}
