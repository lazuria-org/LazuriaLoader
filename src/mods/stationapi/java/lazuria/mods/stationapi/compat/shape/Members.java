package lazuria.mods.stationapi.compat.shape;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * The game's members a jar-mod's copy holds under another shape, given back for StationAPI's shadows and
 * accessors. A private field the copy renamed and narrowed (ItemNBT's compound keeps its tags in {@code
 * HashMap tagMap} where the game has {@code Map a}) takes the game's name and type, its reads cast back
 * to the copy's type: nothing outside the class could reach it. An enum copy whose constructor repeats
 * the enum's name and ordinal (a decompiled and recompiled enum: the Aether paxels' tool materials) gets
 * the game's constructor, which passes them twice.
 */
public final class Members {
    private static final String NAME_ORDINAL = "(Ljava/lang/String;I";

    private Members() {
    }

    /** Gives the copy the game's fields and enum constructors; returns how many. */
    public static int patch(ClassNode copy, ClassNode game) {
        return fields(copy, game) + enumConstructors(copy, game);
    }

    private static int fields(ClassNode copy, ClassNode game) {
        Set<String> copyFields = new HashSet<>();
        Set<String> gameNames = new HashSet<>();
        for (FieldNode field : copy.fields) {
            copyFields.add(field.name + field.desc);
        }
        for (FieldNode field : game.fields) {
            gameNames.add(field.name);
        }
        int count = 0;
        for (FieldNode missing : game.fields) {
            if (copyFields.contains(missing.name + missing.desc) || !missing.desc.startsWith("L")) {
                continue;
            }
            List<FieldNode> candidates = new ArrayList<>();
            for (FieldNode field : copy.fields) {
                if ((field.access & Opcodes.ACC_PRIVATE) != 0 && !gameNames.contains(field.name)
                        && (field.access & Opcodes.ACC_STATIC) == (missing.access & Opcodes.ACC_STATIC)
                        && assignable(field.desc, missing.desc)) {
                    candidates.add(field);
                }
            }
            if (candidates.size() == 1) {
                rename(copy, candidates.get(0), missing);
                gameNames.add(missing.name);
                count++;
            }
        }
        return count;
    }

    private static void rename(ClassNode copy, FieldNode field, FieldNode game) {
        String oldName = field.name;
        String oldDesc = field.desc;
        field.name = game.name;
        field.desc = game.desc;
        field.signature = null;
        for (MethodNode method : copy.methods) {
            for (AbstractInsnNode insn : method.instructions.toArray()) {
                if (!(insn instanceof FieldInsnNode) || !((FieldInsnNode) insn).owner.equals(copy.name)
                        || !((FieldInsnNode) insn).name.equals(oldName) || !((FieldInsnNode) insn).desc.equals(oldDesc)) {
                    continue;
                }
                FieldInsnNode access = (FieldInsnNode) insn;
                access.name = game.name;
                access.desc = game.desc;
                if ((access.getOpcode() == Opcodes.GETFIELD || access.getOpcode() == Opcodes.GETSTATIC)
                        && !oldDesc.equals(game.desc)) {
                    method.instructions.insert(access, new TypeInsnNode(Opcodes.CHECKCAST,
                            Type.getType(oldDesc).getInternalName()));
                }
            }
        }
    }

    /** Whether a value of the copy's type fits the game's: the same, or a JDK class below it. */
    private static boolean assignable(String from, String to) {
        if (from.equals(to)) {
            return true;
        }
        if (!from.startsWith("Ljava/") || !to.startsWith("Ljava/")) {
            return false;
        }
        try {
            return Class.forName(Type.getType(to).getClassName(), false, null).isAssignableFrom(
                    Class.forName(Type.getType(from).getClassName(), false, null));
        } catch (ClassNotFoundException error) {
            return false;
        }
    }

    private static int enumConstructors(ClassNode copy, ClassNode game) {
        if ((copy.access & Opcodes.ACC_ENUM) == 0) {
            return 0;
        }
        Set<String> copyConstructors = new HashSet<>();
        for (MethodNode method : copy.methods) {
            if (method.name.equals("<init>")) {
                copyConstructors.add(method.desc);
            }
        }
        List<MethodNode> added = new ArrayList<>();
        for (MethodNode constructor : game.methods) {
            String twice = constructor.desc.startsWith(NAME_ORDINAL) ? NAME_ORDINAL + "Ljava/lang/String;I"
                    + constructor.desc.substring(NAME_ORDINAL.length()) : null;
            if (constructor.name.equals("<init>") && twice != null && !copyConstructors.contains(constructor.desc)
                    && copyConstructors.contains(twice)) {
                added.add(passesTwice(copy.name, constructor.desc, twice));
            }
        }
        copy.methods.addAll(added);
        return added.size();
    }

    /** {@code <init>(name, ordinal, rest)}, calling {@code <init>(name, ordinal, name, ordinal, rest)}. */
    private static MethodNode passesTwice(String owner, String desc, String twice) {
        MethodNode method = new MethodNode(Opcodes.ACC_PRIVATE, "<init>", desc, null, null);
        method.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        method.instructions.add(new VarInsnNode(Opcodes.ALOAD, 1));
        method.instructions.add(new VarInsnNode(Opcodes.ILOAD, 2));
        int slot = 1;
        for (Type argument : Type.getArgumentTypes(desc)) {
            method.instructions.add(new VarInsnNode(argument.getOpcode(Opcodes.ILOAD), slot));
            slot += argument.getSize();
        }
        method.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, owner, "<init>", twice, false));
        method.instructions.add(new InsnNode(Opcodes.RETURN));
        method.maxLocals = slot;
        method.maxStack = slot + 3;
        return method;
    }
}
