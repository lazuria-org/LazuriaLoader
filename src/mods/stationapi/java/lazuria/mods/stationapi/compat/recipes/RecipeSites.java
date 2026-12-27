package lazuria.mods.stationapi.compat.recipes;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Where the recipe plan (docs/resolver/recipes.md, "Recipes") enters the game, after the mixins: the crafting
 * manager's recipe list becomes a {@link RecipeList} as soon as it is made, its lookup walks the list the plan
 * gives for the grid ({@link RecipePlan#prepare}, {@link RecipePlan#current}) and its getter gives mods the list
 * in the plan's order ({@link RecipePlan#readers}); the smelting manager's table becomes a {@link SmeltingTable},
 * and the furnace asks {@link SmeltingPlan} for the result of the stack it cooks.
 */
public final class RecipeSites {
    public static final String CRAFTING = "net/minecraft/unmapped/C_70737137";
    public static final String SMELTING = "net/minecraft/unmapped/C_13858042";
    public static final String FURNACE = "net/minecraft/unmapped/C_53504297";
    private static final String STACK = "net/minecraft/unmapped/C_88708284";
    private static final String RECIPES = "f_45072696";
    private static final String TABLE = "f_51001872";
    private static final String LOOKUP = "m_28042030";
    private static final String GETTER = "m_34508213";
    private static final String RESULT = "m_22042144";
    private static final String PLAN = "lazuria/mods/stationapi/compat/recipes/RecipePlan";
    private static final String SMELT = "lazuria/mods/stationapi/compat/recipes/SmeltingPlan";
    private static final String STATION_SMELTING = "net/modificationstation/stationapi/api/recipe/SmeltingRegistry";
    private static final String LIST = "Ljava/util/List;";
    private static final String MAP = "Ljava/util/Map;";
    private static final String COOKING = "(Ljava/lang/Object;ILjava/lang/Object;)Ljava/lang/Object;";

    private RecipeSites() {
    }

    /** The crafting manager with the plan's list, lookup and getter; null when it has none of those sites. */
    public static byte[] crafting(byte[] bytes) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        int sites = 0;
        for (MethodNode method : node.methods) {
            if (method.name.equals("<init>")) {
                sites += ownList(method, CRAFTING, RECIPES, LIST, PLAN);
            } else if (method.name.equals(LOOKUP)) {
                sites += lookup(method);
            } else if (method.name.equals(GETTER) && method.desc.equals("()" + LIST)) {
                sites += readers(method);
            }
        }
        return sites == 0 ? null : write(node);
    }

    /** The smelting manager whose table is the plan's; null without the site. */
    public static byte[] smelting(byte[] bytes) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        int sites = 0;
        for (MethodNode method : node.methods) {
            if (method.name.equals("<init>")) {
                sites += ownList(method, SMELTING, TABLE, MAP, SMELT);
            }
        }
        return sites == 0 ? null : write(node);
    }

    /**
     * The furnace asking the plan for the result of the stack it cooks: StationAPI's lookup by stack and tag, the
     * 1.2.5 bridge's by metadata and the game's by item id each become {@link SmeltingPlan#cooking} or
     * {@link SmeltingPlan#result}; null when the furnace has none of those calls.
     */
    public static byte[] furnace(byte[] bytes) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        int sites = 0;
        for (MethodNode method : node.methods) {
            for (AbstractInsnNode insn : method.instructions.toArray()) {
                if (!(insn instanceof MethodInsnNode)) {
                    continue;
                }
                MethodInsnNode call = (MethodInsnNode) insn;
                InsnList now = new InsnList();
                if (call.owner.equals(STATION_SMELTING) && call.name.equals("getResultFor")) {
                    now.add(new MethodInsnNode(Opcodes.INVOKESTATIC, SMELT, "result",
                            "(Ljava/lang/Object;)Ljava/lang/Object;", false));
                } else if (call.owner.endsWith("/api/era/Smelting") && call.name.equals("cooking")) {
                    now.add(new MethodInsnNode(Opcodes.INVOKESTATIC, SMELT, "cooking", COOKING, false));
                } else if (call.owner.equals(SMELTING) && call.name.equals(RESULT) && call.desc.equals("(I)L" + STACK + ";")
                        && (method.access & Opcodes.ACC_STATIC) == 0) {
                    now.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    now.add(new MethodInsnNode(Opcodes.INVOKESTATIC, SMELT, "cooking", COOKING, false));
                } else {
                    continue;
                }
                now.add(new TypeInsnNode(Opcodes.CHECKCAST, STACK));
                method.instructions.insert(insn, now);
                method.instructions.remove(insn);
                sites++;
            }
        }
        return sites == 0 ? null : write(node);
    }

    /** After each store of the table in the constructor: it becomes the plan's ({@code own}). */
    private static int ownList(MethodNode method, String owner, String field, String type, String plan) {
        int sites = 0;
        for (AbstractInsnNode insn : method.instructions.toArray()) {
            if (insn.getOpcode() == Opcodes.PUTFIELD && ((FieldInsnNode) insn).owner.equals(owner)
                    && ((FieldInsnNode) insn).name.equals(field)) {
                InsnList wrap = new InsnList();
                wrap.add(new VarInsnNode(Opcodes.ALOAD, 0));
                wrap.add(new VarInsnNode(Opcodes.ALOAD, 0));
                wrap.add(new FieldInsnNode(Opcodes.GETFIELD, owner, field, type));
                wrap.add(new MethodInsnNode(Opcodes.INVOKESTATIC, plan, "own", "(" + type + ")" + type, false));
                wrap.add(new FieldInsnNode(Opcodes.PUTFIELD, owner, field, type));
                method.instructions.insert(insn, wrap);
                sites++;
            }
        }
        return sites;
    }

    /** The getter's read of the recipe list gives the readers' list. */
    private static int readers(MethodNode method) {
        int sites = 0;
        for (AbstractInsnNode insn : method.instructions.toArray()) {
            if (isRecipes(insn, Opcodes.GETFIELD)) {
                method.instructions.insert(insn, new MethodInsnNode(Opcodes.INVOKESTATIC, PLAN, "readers",
                        "(" + LIST + ")" + LIST, false));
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
