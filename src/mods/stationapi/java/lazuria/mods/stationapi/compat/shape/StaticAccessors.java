package lazuria.mods.stationapi.compat.shape;

import java.lang.reflect.Modifier;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Setters StationAPI's accessors get on a field a jar-mod made static. A mixin accessor is an
 * instance method; when the field it names is static in the jar-mod's class (Forge's tessellator
 * shares its buffers), Mixin writes the setter as slot 0 ({@code this}) stored in the field,
 * which the JVM refuses. Here the setter stores its argument instead, as it would for the game's instance field;
 * a shared native buffer keeps the larger of the two ({@link #larger}).
 * Runs after the mixins, so it sees the generated setters.
 */
public final class StaticAccessors {
    private static final String SELF = "lazuria/mods/stationapi/compat/shape/StaticAccessors";

    private StaticAccessors() {
    }

    /** The class with its broken setters fixed; null when it has none. */
    public static byte[] patch(byte[] bytes) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        boolean changed = false;
        for (MethodNode method : node.methods) {
            changed |= fix(node.name, method);
        }
        if (!changed) {
            return null;
        }
        ClassWriter writer = new ClassWriter(0);
        node.accept(writer);
        return writer.toByteArray();
    }

    /** Fixes {@code LOAD 0; PUTSTATIC f; RETURN} in an instance method taking one value of f's type. */
    public static boolean fix(String owner, MethodNode method) {
        Type[] arguments = Type.getArgumentTypes(method.desc);
        if (Modifier.isStatic(method.access) || arguments.length != 1
                || Type.getReturnType(method.desc) != Type.VOID_TYPE) {
            return false;
        }
        AbstractInsnNode load = first(method.instructions.getFirst());
        AbstractInsnNode put = load == null ? null : first(load.getNext());
        AbstractInsnNode ret = put == null ? null : first(put.getNext());
        int loads = arguments[0].getOpcode(Opcodes.ILOAD);
        if (load == null || put == null || ret == null || load.getOpcode() != loads
                || ((VarInsnNode) load).var != 0 || put.getOpcode() != Opcodes.PUTSTATIC
                || ret.getOpcode() != Opcodes.RETURN) {
            return false;
        }
        FieldInsnNode field = (FieldInsnNode) put;
        if (!field.owner.equals(owner) || !field.desc.equals(arguments[0].getDescriptor())
                || field.desc.equals("L" + owner + ";")) {
            return false;
        }
        VarInsnNode argument = new VarInsnNode(loads, 1);
        method.instructions.set(load, argument);
        if (field.desc.startsWith("Ljava/nio/") && field.desc.endsWith("Buffer;")) {
            // field = (T) larger(field, argument): no branch, so the setter needs no stack map frame
            method.instructions.insertBefore(argument, new FieldInsnNode(Opcodes.GETSTATIC, field.owner, field.name,
                    field.desc));
            method.instructions.insert(argument, new TypeInsnNode(Opcodes.CHECKCAST, Type.getType(field.desc)
                    .getInternalName()));
            method.instructions.insert(argument, new MethodInsnNode(Opcodes.INVOKESTATIC, SELF, "larger",
                    "(Ljava/nio/Buffer;Ljava/nio/Buffer;)Ljava/nio/Buffer;", false));
        }
        method.maxStack = Math.max(method.maxStack, 2);
        method.maxLocals = Math.max(method.maxLocals, 1 + arguments[0].getSize());
        return true;
    }

    /**
     * The buffer a setter of a shared native buffer stores: the one it holds unless the offered one is as large.
     * Forge's tessellator draws in parts as large as its own buffer, and StationAPI's renderer, which grows the
     * tessellator's vertex array, would set a buffer only twice that array's size: the next part overflows it.
     */
    public static java.nio.Buffer larger(java.nio.Buffer held, java.nio.Buffer offered) {
        return held == null || offered.capacity() >= held.capacity() ? offered : held;
    }

    /** The first real instruction from {@code insn} on: labels, lines and frames skipped. */
    private static AbstractInsnNode first(AbstractInsnNode insn) {
        while (insn != null && insn.getOpcode() < 0) {
            insn = insn.getNext();
        }
        return insn;
    }
}
