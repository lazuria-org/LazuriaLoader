package lazuria.mods.patches.hmi;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;
import org.objectweb.asm.tree.analysis.Analyzer;
import org.objectweb.asm.tree.analysis.BasicVerifier;

/** How Many Items' tabs ask for the recipes of now as they are opened: a copy made as they were built had none of 1.2.5's. */
public final class HmiRecipesTests implements Opcodes {
    private HmiRecipesTests() {
    }

    public static void testTheTableTabReadsTheRecipesAsItIsAsked() throws Exception {
        ClassNode tab = new ClassNode();
        tab.name = "hmi/tabs/TabCrafting";
        MethodNode asked = new MethodNode(ACC_PUBLIC, "updateRecipes", "(Liz;Ljava/lang/Boolean;)V", null, null);
        asked.instructions.add(new VarInsnNode(ALOAD, 0));
        asked.instructions.add(new FieldInsnNode(GETFIELD, tab.name, "recipesComplete", "Ljava/util/List;"));
        asked.instructions.add(new InsnNode(POP));
        asked.instructions.add(new InsnNode(RETURN));
        tab.methods.add(asked);
        check(HmiRecipesPatch.crafting(tab), "the tab is known");
        check(calls(asked).equals("table recipesComplete "), "filled before it is read: " + calls(asked));
        verified(tab, asked);
    }

    public static void testTheFurnaceTabCountsWhatMetadataSmeltsToo() throws Exception {
        ClassNode tab = new ClassNode();
        tab.name = "hmi/tabs/TabSmelting";
        MethodNode asked = new MethodNode(ACC_PUBLIC, "updateRecipesWithoutClear", "(Liz;Ljava/lang/Boolean;)V", null, null);
        for (int time = 0; time < 2; time++) { // the mod counts them, asks its parent, and counts them again
            asked.instructions.add(new VarInsnNode(ALOAD, 0));
            asked.instructions.add(new VarInsnNode(ALOAD, 0));
            asked.instructions.add(new FieldInsnNode(GETFIELD, tab.name, "recipes", "Ljava/util/ArrayList;"));
            asked.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, "java/util/ArrayList", "size", "()I", false));
            asked.instructions.add(new FieldInsnNode(PUTFIELD, tab.name, "size", "I"));
        }
        asked.instructions.add(new InsnNode(RETURN));
        tab.methods.add(asked);
        check(HmiRecipesPatch.smelting(tab), "the tab is known");
        check(calls(asked).equals("smelted recipes size size recipes size size "), "added before the first count: " + calls(asked));
        verified(tab, asked);
    }

    private static String calls(MethodNode method) {
        StringBuilder out = new StringBuilder();
        for (AbstractInsnNode i : method.instructions.toArray()) {
            out.append(i instanceof MethodInsnNode ? ((MethodInsnNode) i).name + " " : i instanceof FieldInsnNode
                    ? ((FieldInsnNode) i).name + " " : "");
        }
        return out.toString();
    }

    private static void verified(ClassNode tab, MethodNode method) throws Exception {
        method.maxStack = 4;
        method.maxLocals = 3;
        new Analyzer<>(new BasicVerifier()).analyze(tab.name, method);
    }

    private static void check(boolean holds, String what) {
        if (!holds) {
            throw new AssertionError(what);
        }
    }
}
