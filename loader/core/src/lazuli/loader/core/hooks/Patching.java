package lazuli.loader.core.hooks;

import java.util.ArrayList;
import java.util.List;
import lazuli.loader.spi.LoaderException;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** The helpers generated hook patches use to find their methods and injection points. */
public final class Patching {
    private Patching() {
    }

    public static MethodNode method(ClassNode c, String name, String descriptor, String site) {
        for (MethodNode method : c.methods) {
            if (method.name.equals(name) && method.desc.equals(descriptor)) {
                return method;
            }
        }
        throw new LoaderException("hooks.no-method", site + ": " + c.name + "#" + name + descriptor);
    }

    /**
     * The instructions a site patches: the first instruction ({@code head}), every return
     * ({@code return}), matching calls ({@code before-invoke}, {@code after-invoke}) or opcodes
     * ({@code before-insn}). {@code ordinal} picks one match; -1 keeps every match.
     */
    public static List<AbstractInsnNode> points(MethodNode m, String point, String owner, String name,
            String descriptor, int opcode, int ordinal, String site) {
        List<AbstractInsnNode> found = new ArrayList<>();
        for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
            if (matches(insn, point, owner, name, descriptor, opcode)) {
                found.add(insn);
                if (point.equals("head")) {
                    break;
                }
            }
        }
        if (ordinal >= 0) {
            if (ordinal >= found.size()) {
                throw new LoaderException("hooks.no-point", site + ": " + point + " #" + ordinal + " in "
                        + m.name + m.desc + " has " + found.size() + " matches");
            }
            AbstractInsnNode one = found.get(ordinal);
            found.clear();
            found.add(one);
        }
        if (found.isEmpty()) {
            throw new LoaderException("hooks.no-point", site + ": no " + point + " in " + m.name + m.desc);
        }
        return found;
    }

    private static boolean matches(AbstractInsnNode insn, String point, String owner, String name,
            String descriptor, int opcode) {
        switch (point) {
            case "head":
                return insn.getOpcode() >= 0;
            case "return":
                return insn.getOpcode() >= Opcodes.IRETURN && insn.getOpcode() <= Opcodes.RETURN;
            case "before-insn":
                return insn.getOpcode() == opcode;
            default:
                if (!(insn instanceof MethodInsnNode)) {
                    return false;
                }
                MethodInsnNode call = (MethodInsnNode) insn;
                return call.owner.equals(owner) && call.name.equals(name) && call.desc.equals(descriptor);
        }
    }

    /** Loads parameter {@code index} (1-based) of the method with the opcode its type needs. */
    public static AbstractInsnNode loadArg(MethodNode m, int index) {
        Type[] params = Type.getArgumentTypes(m.desc);
        int slot = (m.access & Opcodes.ACC_STATIC) != 0 ? 0 : 1;
        for (int i = 0; i < index - 1; i++) {
            slot += params[i].getSize();
        }
        return new VarInsnNode(params[index - 1].getOpcode(Opcodes.ILOAD), slot);
    }

    /**
     * Branching patches add no stack map frame. Class files up to version 50 still verify: 49 has no
     * frames, and the JVM verifies 50 by inference when its frames do not check (Mixin raises the
     * game's 49 to 50 when it applies).
     */
    public static void requireNoFrames(ClassNode c, String site) {
        if ((c.version & 0xFFFF) > Opcodes.V1_6) {
            throw new LoaderException("hooks.frames", site + ": " + c.name + " has class file version "
                    + (c.version & 0xFFFF) + "; branching patches need version 50 or lower");
        }
    }
}
