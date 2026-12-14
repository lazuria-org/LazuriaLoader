package lazuli.loader.adapter.stationapi.compat;

import java.util.Arrays;
import java.util.List;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * A jar-mod's call or test that means what the game's does, put back in the game's form where StationAPI's
 * mixins look for it:
 *
 * <ul>
 *   <li>ItemNBT builds an item stack with its tag in the constructor ({@code new ItemStack(id, count, damage,
 *       tag)}, which sets the same fields as the game's three-argument constructor and the tag). It becomes
 *       the game's constructor, then the tag: StationAPI wraps that constructor and starts its own stack
 *       data there, and ItemNBT's tag is kept as before.</li>
 *   <li>ID Resolver tests "a block's item" as {@code item instanceof ItemBlock}; the game tests the id
 *       ({@code Item.byId[i]} as {@code i < Block.byId.length}, any other item as {@code item.id < 256}).
 *       In the two methods where StationAPI redirects the game's test to its block item forms (the
 *       crafting statistics, the player's held block), the game's test comes back and StationAPI answers
 *       it: every ItemBlock is a block item form, and a StationAPI mod's block items are too.</li>
 * </ul>
 */
final class GameCalls {
    private static final String STACK = "net/minecraft/unmapped/C_88708284";
    private static final String NBT = "Lnet/minecraft/unmapped/C_74087615;";
    private static final String ITEM = "net/minecraft/unmapped/C_98888256";
    private static final String ITEM_BLOCK = "net/minecraft/unmapped/C_71827890";
    private static final String BLOCK = "net/minecraft/unmapped/C_81592558";
    /** The statistics' block item loop and the player renderer's held item, by class and method. */
    private static final List<String> TESTS = Arrays.asList(
            "net/minecraft/unmapped/C_95106612.m_83660087",
            "net/minecraft/unmapped/C_34859172.m_52625690");

    private GameCalls() {
    }

    /** Puts the copy's calls and tests in the game's form; returns how many. */
    static int patch(ClassNode copy) {
        int count = 0;
        for (MethodNode method : copy.methods) {
            count += stacks(method);
            if (TESTS.contains(copy.name + "." + method.name)) {
                count += blockItemTests(method);
            }
        }
        return count;
    }

    private static int stacks(MethodNode method) {
        int count = 0;
        for (AbstractInsnNode insn : method.instructions.toArray()) {
            if (insn.getOpcode() != Opcodes.INVOKESPECIAL || !((MethodInsnNode) insn).owner.equals(STACK)
                    || !((MethodInsnNode) insn).desc.equals("(III" + NBT + ")V")) {
                continue;
            }
            int tag = method.maxLocals++;
            InsnList game = new InsnList();
            game.add(new VarInsnNode(Opcodes.ASTORE, tag));
            game.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, STACK, "<init>", "(III)V", false));
            game.add(new InsnNode(Opcodes.DUP));
            game.add(new VarInsnNode(Opcodes.ALOAD, tag));
            game.add(new FieldInsnNode(Opcodes.PUTFIELD, STACK, "itemData", NBT));
            method.instructions.insert(insn, game);
            method.instructions.remove(insn);
            count++;
        }
        return count;
    }

    private static int blockItemTests(MethodNode method) {
        int count = 0;
        for (AbstractInsnNode insn : method.instructions.toArray()) {
            if (insn.getOpcode() != Opcodes.INSTANCEOF || !((TypeInsnNode) insn).desc.equals(ITEM_BLOCK)
                    || !(insn.getNext() instanceof JumpInsnNode)) {
                continue;
            }
            JumpInsnNode jump = (JumpInsnNode) insn.getNext();
            boolean whenBlock = jump.getOpcode() == Opcodes.IFNE;
            if (!whenBlock && jump.getOpcode() != Opcodes.IFEQ) {
                continue;
            }
            AbstractInsnNode load = insn.getPrevious();
            AbstractInsnNode index = load == null ? null : load.getPrevious();
            AbstractInsnNode table = index == null ? null : index.getPrevious();
            InsnList game = new InsnList();
            if (table != null && load.getOpcode() == Opcodes.AALOAD && index.getOpcode() == Opcodes.ILOAD
                    && table.getOpcode() == Opcodes.GETSTATIC && ((FieldInsnNode) table).owner.equals(ITEM)
                    && ((FieldInsnNode) table).name.equals("f_38445253")) {
                game.add(new VarInsnNode(Opcodes.ILOAD, ((VarInsnNode) index).var));
                game.add(new FieldInsnNode(Opcodes.GETSTATIC, BLOCK, "f_44428008", "[L" + BLOCK + ";"));
                game.add(new InsnNode(Opcodes.ARRAYLENGTH));
                method.instructions.remove(table);
                method.instructions.remove(index);
                method.instructions.remove(load);
            } else {
                game.add(new FieldInsnNode(Opcodes.GETFIELD, ITEM, "f_57562535", "I"));
                game.add(new IntInsnNode(Opcodes.SIPUSH, 256));
            }
            game.add(new JumpInsnNode(whenBlock ? Opcodes.IF_ICMPLT : Opcodes.IF_ICMPGE, jump.label));
            method.instructions.insert(jump, game);
            method.instructions.remove(jump);
            method.instructions.remove(insn);
            count++;
        }
        return count;
    }
}
