package lazuli.loader.adapter.stationapi.compat;

import java.lang.reflect.Modifier;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Setters StationAPI's accessors get on a field a jar-mod made static. A mixin accessor is an
 * instance method; when the field it names is static in the jar-mod's class (Forge's tessellator
 * shares its buffers), Mixin writes the setter as slot 0 ({@code this}) stored in the field,
 * which the JVM refuses. Here the setter stores its argument instead, as it would for the game's instance field.
 * Runs after the mixins, so it sees the generated setters.
 */
final class StaticAccessors {
    private StaticAccessors() {
    }

    /** The class with its broken setters fixed; null when it has none. */
    static byte[] patch(byte[] bytes) {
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
    static boolean fix(String owner, MethodNode method) {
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
        method.instructions.set(load, new VarInsnNode(loads, 1));
        method.maxStack = Math.max(method.maxStack, arguments[0].getSize());
        method.maxLocals = Math.max(method.maxLocals, 1 + arguments[0].getSize());
        return true;
    }

    /** The first real instruction from {@code insn} on: labels, lines and frames skipped. */
    private static AbstractInsnNode first(AbstractInsnNode insn) {
        while (insn != null && insn.getOpcode() < 0) {
            insn = insn.getNext();
        }
        return insn;
    }
}
