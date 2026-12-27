package lazuria.mods.stationapi.compat.shape;

import java.util.ArrayList;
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
 *       ({@code item.id < 256}, {@code stack.itemId < 256}, {@code i < Block.byId.length}).
 *       In the two methods where StationAPI redirects the game's test to its block item forms (the
 *       crafting statistics, the player's held block), the game's test comes back and StationAPI answers
 *       it: every ItemBlock is a block item form, and a StationAPI mod's block items are too.</li>
 * </ul>
 */
public final class GameCalls {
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
    public static int patch(ClassNode copy, ClassNode game) {
        int count = 0;
        for (MethodNode method : copy.methods) {
            count += stacks(method);
            MethodNode original = TESTS.contains(copy.name + "." + method.name) ? counterpart(game, method) : null;
            if (original != null) {
                count += blockItemTests(method, original);
            }
        }
        return count;
    }

    private static MethodNode counterpart(ClassNode game, MethodNode method) {
        for (MethodNode candidate : game.methods) {
            if (candidate.name.equals(method.name) && candidate.desc.equals(method.desc)) {
                return candidate;
            }
        }
        return null;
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

    /**
     * The copy's {@code instanceof ItemBlock} tests take the game's id tests of the same method, in order:
     * {@code item.id < 256}, {@code stack.itemId < 256} (the copy's {@code stack.getItem()} read goes) or
     * {@code i < Block.byId.length} (the copy's {@code Item.byId[i]} read goes). Nothing changes unless each
     * test has its counterpart.
     */
    private static int blockItemTests(MethodNode method, MethodNode game) {
        List<String> forms = new ArrayList<>();
        for (AbstractInsnNode insn : game.instructions) {
            AbstractInsnNode next = insn.getNext();
            if (insn.getOpcode() == Opcodes.SIPUSH && ((IntInsnNode) insn).operand == 256 && comparison(next)
                    && insn.getPrevious() instanceof FieldInsnNode) {
                forms.add(((FieldInsnNode) insn.getPrevious()).owner.equals(STACK) ? "stack" : "item");
            } else if (insn.getOpcode() == Opcodes.ARRAYLENGTH && comparison(next)
                    && insn.getPrevious() instanceof FieldInsnNode && ((FieldInsnNode) insn.getPrevious()).owner.equals(BLOCK)) {
                forms.add("index");
            }
        }
        List<TypeInsnNode> tests = new ArrayList<>();
        for (AbstractInsnNode insn : method.instructions) {
            if (insn.getOpcode() == Opcodes.INSTANCEOF && ((TypeInsnNode) insn).desc.equals(ITEM_BLOCK)
                    && (insn.getNext().getOpcode() == Opcodes.IFEQ || insn.getNext().getOpcode() == Opcodes.IFNE)) {
                tests.add((TypeInsnNode) insn);
            }
        }
        if (tests.size() != forms.size() || !fits(tests, forms)) {
            return 0;
        }
        for (int i = 0; i < tests.size(); i++) {
            rewrite(method, tests.get(i), forms.get(i));
        }
        return tests.size();
    }

    private static boolean comparison(AbstractInsnNode insn) {
        return insn != null && (insn.getOpcode() == Opcodes.IF_ICMPGE || insn.getOpcode() == Opcodes.IF_ICMPLT);
    }

    /** Whether the code before each test reads what its form needs. */
    private static boolean fits(List<TypeInsnNode> tests, List<String> forms) {
        for (int i = 0; i < tests.size(); i++) {
            AbstractInsnNode before = tests.get(i).getPrevious();
            boolean fits = forms.get(i).equals("item") || forms.get(i).equals("stack")
                    && before instanceof MethodInsnNode && ((MethodInsnNode) before).owner.equals(STACK)
                    && ((MethodInsnNode) before).name.equals("m_23235460") || forms.get(i).equals("index")
                    && before.getOpcode() == Opcodes.AALOAD && before.getPrevious().getOpcode() == Opcodes.ILOAD
                    && before.getPrevious().getPrevious() instanceof FieldInsnNode
                    && ((FieldInsnNode) before.getPrevious().getPrevious()).name.equals("f_38445253");
            if (!fits) {
                return false;
            }
        }
        return true;
    }

    private static void rewrite(MethodNode method, TypeInsnNode test, String form) {
        JumpInsnNode jump = (JumpInsnNode) test.getNext();
        AbstractInsnNode before = test.getPrevious();
        InsnList code = new InsnList();
        if (form.equals("index")) {
            AbstractInsnNode index = before.getPrevious();
            code.add(new VarInsnNode(Opcodes.ILOAD, ((VarInsnNode) index).var));
            code.add(new FieldInsnNode(Opcodes.GETSTATIC, BLOCK, "f_44428008", "[L" + BLOCK + ";"));
            code.add(new InsnNode(Opcodes.ARRAYLENGTH));
            method.instructions.remove(index.getPrevious());
            method.instructions.remove(index);
            method.instructions.remove(before);
        } else if (form.equals("stack")) {
            code.add(new FieldInsnNode(Opcodes.GETFIELD, STACK, "f_59294634", "I"));
            code.add(new IntInsnNode(Opcodes.SIPUSH, 256));
            method.instructions.remove(before);
        } else {
            code.add(new FieldInsnNode(Opcodes.GETFIELD, ITEM, "f_57562535", "I"));
            code.add(new IntInsnNode(Opcodes.SIPUSH, 256));
        }
        code.add(new JumpInsnNode(jump.getOpcode() == Opcodes.IFNE ? Opcodes.IF_ICMPLT : Opcodes.IF_ICMPGE, jump.label));
        method.instructions.insert(jump, code);
        method.instructions.remove(jump);
        method.instructions.remove(test);
    }
}
