package lazuli.loader.adapter.stationapi.compat;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FrameNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Where the recipe plan (loader/docs/RESOLVER.md, "Recipes") enters the game, after the mixins: the crafting
 * manager's recipe list becomes a {@link RecipeList} as soon as it is made, its lookup walks the list the plan
 * gives for the grid ({@link RecipePlan#prepare}, {@link RecipePlan#current}), and the smelting manager asks
 * {@link SmeltingPlan#keepSmelting} before it stores a recipe.
 */
final class RecipeSites {
    static final String CRAFTING = "net/minecraft/unmapped/C_70737137";
    static final String SMELTING = "net/minecraft/unmapped/C_13858042";
    private static final String RECIPES = "f_45072696";
    private static final String LOOKUP = "m_28042030";
    private static final String STORE = "m_21123808";
    private static final String PLAN = "lazuli/loader/adapter/stationapi/compat/RecipePlan";
    private static final String LIST = "Ljava/util/List;";

    private RecipeSites() {
    }

    /** The crafting manager with the plan's list and lookup; null when it has neither site. */
    static byte[] crafting(byte[] bytes) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        int sites = 0;
        for (MethodNode method : node.methods) {
            if (method.name.equals("<init>")) {
                sites += ownList(method);
            } else if (method.name.equals(LOOKUP)) {
                sites += lookup(method);
            }
        }
        return sites == 0 ? null : write(node);
    }

    /** The smelting manager asking the plan before it stores; null without the site. */
    static byte[] smelting(byte[] bytes) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        for (MethodNode method : node.methods) {
            if (method.name.equals(STORE) && method.desc.equals("(IL" + "net/minecraft/unmapped/C_88708284;)V")) {
                InsnList head = new InsnList();
                LabelNode store = new LabelNode();
                head.add(new VarInsnNode(Opcodes.ALOAD, 0));
                head.add(new VarInsnNode(Opcodes.ILOAD, 1));
                head.add(new VarInsnNode(Opcodes.ALOAD, 2));
                head.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "lazuli/loader/adapter/stationapi/compat/SmeltingPlan",
                        "keepSmelting", "(Ljava/lang/Object;ILjava/lang/Object;)Z", false));
                head.add(new JumpInsnNode(Opcodes.IFNE, store));
                head.add(new InsnNode(Opcodes.RETURN));
                head.add(store);
                // a jump target needs a frame in a class Mixin raised to a version with frames: the method's entry
                head.add(new FrameNode(Opcodes.F_SAME, 0, null, 0, null));
                method.instructions.insert(head);
                return write(node);
            }
        }
        return null;
    }

    /** After each store of the recipe list in the constructor: the list becomes the plan's. */
    private static int ownList(MethodNode method) {
        int sites = 0;
        for (AbstractInsnNode insn : method.instructions.toArray()) {
            if (isRecipes(insn, Opcodes.PUTFIELD)) {
                InsnList wrap = new InsnList();
                wrap.add(new VarInsnNode(Opcodes.ALOAD, 0));
                wrap.add(new VarInsnNode(Opcodes.ALOAD, 0));
                wrap.add(new FieldInsnNode(Opcodes.GETFIELD, CRAFTING, RECIPES, LIST));
                wrap.add(new MethodInsnNode(Opcodes.INVOKESTATIC, PLAN, "own", "(" + LIST + ")" + LIST, false));
                wrap.add(new FieldInsnNode(Opcodes.PUTFIELD, CRAFTING, RECIPES, LIST));
                method.instructions.insert(insn, wrap);
                sites++;
            }
        }
        return sites;
    }

    /** The lookup prepares the plan's list for its grid, and each read of the recipe list reads that list. */
    private static int lookup(MethodNode method) {
        int sites = 0;
        for (AbstractInsnNode insn : method.instructions.toArray()) {
            if (isRecipes(insn, Opcodes.GETFIELD)) {
                method.instructions.insert(insn, new MethodInsnNode(Opcodes.INVOKESTATIC, PLAN, "current",
                        "(" + LIST + ")" + LIST, false));
                sites++;
            }
        }
        if (sites > 0) {
            InsnList head = new InsnList();
            head.add(new VarInsnNode(Opcodes.ALOAD, 0));
            head.add(new FieldInsnNode(Opcodes.GETFIELD, CRAFTING, RECIPES, LIST));
            head.add(new VarInsnNode(Opcodes.ALOAD, 1));
            head.add(new MethodInsnNode(Opcodes.INVOKESTATIC, PLAN, "prepare", "(" + LIST + "Ljava/lang/Object;)V", false));
            method.instructions.insert(head);
        }
        return sites;
    }

    private static boolean isRecipes(AbstractInsnNode insn, int opcode) {
        return insn.getOpcode() == opcode && ((FieldInsnNode) insn).owner.equals(CRAFTING)
                && ((FieldInsnNode) insn).name.equals(RECIPES);
    }

    private static byte[] write(ClassNode node) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        node.accept(writer);
        return writer.toByteArray();
    }
}
