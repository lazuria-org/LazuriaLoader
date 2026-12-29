package lazuria.core.hooks;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lazuria.api.LoaderException;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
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
                        + m.name + m.desc + " has " + found.size() + " matches" + takenBy(m));
            }
            AbstractInsnNode one = found.get(ordinal);
            found.clear();
            found.add(one);
        }
        if (found.isEmpty()) {
            throw new LoaderException("hooks.no-point", site + ": no " + point + " in " + m.name + m.desc + takenBy(m));
        }
        return found;
    }

    /** The names Mixin gives what it puts in for a mod: what it does, a number, the mod's id, the mod's own name for it. */
    private static final Pattern MIXED_IN = Pattern.compile("[a-zA-Z]+\\$[a-z0-9]{6}\\$([^$]+)\\$.+");

    /**
     * Whose changes the method carries: a call a site looks for and does not find was most likely taken over by one of
     * them. StationAPI took the call in the game's connection that a site of the host's wrapped, and the error named
     * neither.
     */
    private static String takenBy(MethodNode m) {
        Set<String> mods = new TreeSet<>();
        for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
            Matcher mixed = insn instanceof MethodInsnNode ? MIXED_IN.matcher(((MethodInsnNode) insn).name) : null;
            if (mixed != null && mixed.matches()) {
                mods.add(mixed.group(1));
            }
        }
        return mods.isEmpty() ? "" : "; changed there by " + String.join(", ", mods);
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

    /**
     * Moves an instance call's receiver and arguments from the stack into fresh locals, just before
     * the call; returns their slots. {@code descriptor} lists the receiver first, as {@code Object}.
     */
    public static int[] spill(MethodNode m, AbstractInsnNode call, String descriptor) {
        if (call.getOpcode() == Opcodes.INVOKESTATIC) {
            throw new LoaderException("hooks.wrap", m.name + m.desc + ": wrap-invoke needs an instance call");
        }
        Type[] types = Type.getArgumentTypes(descriptor);
        int[] slots = new int[types.length];
        for (int i = 0; i < types.length; i++) {
            slots[i] = m.maxLocals;
            m.maxLocals += types[i].getSize();
        }
        InsnList stores = new InsnList();
        for (int i = types.length - 1; i >= 0; i--) {
            stores.add(new VarInsnNode(types[i].getOpcode(Opcodes.ISTORE), slots[i]));
        }
        m.instructions.insertBefore(call, stores);
        return slots;
    }

    /** Loads the values {@link #spill} stored, in order. */
    public static InsnList reload(MethodNode m, int[] slots, String descriptor) {
        Type[] types = Type.getArgumentTypes(descriptor);
        InsnList loads = new InsnList();
        for (int i = 0; i < types.length; i++) {
            loads.add(new VarInsnNode(types[i].getOpcode(Opcodes.ILOAD), slots[i]));
        }
        return loads;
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

    /** Stores the int on the stack into parameter {@code index} (1-based), the counterpart of {@link #loadArg}. */
    public static AbstractInsnNode storeArg(MethodNode m, int index) {
        Type[] params = Type.getArgumentTypes(m.desc);
        int slot = (m.access & Opcodes.ACC_STATIC) != 0 ? 0 : 1;
        for (int i = 0; i < index - 1; i++) {
            slot += params[i].getSize();
        }
        return new VarInsnNode(params[index - 1].getOpcode(Opcodes.ISTORE), slot);
    }

    /** Returns from the method with its return type's zero value: a {@code cancel} result. */
    public static InsnList returnDefault(MethodNode m) {
        Type type = Type.getReturnType(m.desc);
        InsnList out = new InsnList();
        switch (type.getSort()) {
            case Type.VOID:
                break;
            case Type.LONG:
                out.add(new InsnNode(Opcodes.LCONST_0));
                break;
            case Type.FLOAT:
                out.add(new InsnNode(Opcodes.FCONST_0));
                break;
            case Type.DOUBLE:
                out.add(new InsnNode(Opcodes.DCONST_0));
                break;
            case Type.OBJECT:
            case Type.ARRAY:
                out.add(new InsnNode(Opcodes.ACONST_NULL));
                break;
            default:
                out.add(new InsnNode(Opcodes.ICONST_0));
        }
        out.add(new InsnNode(type.getOpcode(Opcodes.IRETURN)));
        return out;
    }

    /** Set by a host that writes patched classes with their frames computed anew ({@code Host.computesFrames}). */
    public static volatile boolean framesComputed;

    /**
     * Branching patches add no stack map frame. Class files up to version 50 still verify: 49 has no
     * frames, and the JVM verifies 50 by inference when its frames do not check (Mixin raises the
     * game's 49 to 50 when it applies). A newer class (a jar-mod's build of a game class) takes a
     * branching patch only on a host that computes frames when it writes the class.
     */
    public static void requireNoFrames(ClassNode c, String site) {
        if ((c.version & 0xFFFF) > Opcodes.V1_6 && !framesComputed) {
            throw new LoaderException("hooks.frames", site + ": " + c.name + " has class file version "
                    + (c.version & 0xFFFF) + "; branching patches need version 50 or lower");
        }
    }
}
