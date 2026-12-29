package lazuria.mods.patches.hmi;

import java.util.Arrays;
import lazuria.api.Adapter;
import lazuria.api.AdapterContext;
import lazuria.api.Archive;
import lazuria.api.Claim;
import lazuria.api.ClassTransform;
import lazuria.api.Environment;
import lazuria.api.Severity;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * How Many Items' tabs for the crafting table and the furnace show what 1.2.5's mods make there ({@code ShownRecipes}). The
 * first copied the game's list as the tabs were made, which a Beta mod may have done before 1.2.5's mods loaded, and reads two
 * kinds of recipe; the second reads the game's table by item and asks Beta's mods for fuels. Matched by the code they change, as {@code HmiSubtypesPatch}.
 */
public final class HmiRecipesPatch implements Adapter {
    private static final String CRAFTING = "hmi/tabs/TabCrafting";
    private static final String SMELTING = "hmi/tabs/TabSmelting";
    private static final String SELF = "lazuria/mods/patches/hmi/ShownRecipes";

    @Override
    public String id() {
        return "mod-patch.hmi-recipes";
    }

    @Override
    public int priority() {
        return 900;
    }

    @Override
    public Claim classify(Archive archive, Environment environment) {
        return Claim.none();
    }

    @Override
    public void configure(AdapterContext context) {
        if (System.getProperty("lazuria.resolve.ids") == null) {
            return;
        }
        context.transforms().register("hmi-recipes", ClassTransform.Phase.PATCH, 0, ClassTransform.Scope.MOD,
                Arrays.asList(CRAFTING, SMELTING), (name, bytes) -> {
                    ClassNode node = new ClassNode();
                    new ClassReader(bytes).accept(node, 0);
                    boolean known = node.name.equals(CRAFTING) ? crafting(node) : smelting(node);
                    context.diagnostics().log(known ? Severity.INFO : Severity.WARNING, name + (known
                            ? " shows the recipes of 1.2.5's mods" : ": How Many Items' recipes not found; left as they are"));
                    if (!known) {
                        return null;
                    }
                    ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
                    node.accept(writer);
                    return writer.toByteArray();
                });
    }

    /** As the tab is asked for its recipes, before it looks. */
    static boolean crafting(ClassNode node) {
        for (MethodNode m : node.methods) {
            if (m.name.equals("updateRecipes")) {
                InsnList add = new InsnList();
                add.add(new VarInsnNode(Opcodes.ALOAD, 0));
                add.add(new MethodInsnNode(Opcodes.INVOKESTATIC, SELF, "table", "(Ljava/lang/Object;)V", false));
                m.instructions.insert(add);
                return true;
            }
        }
        return false;
    }

    /** Before the page's recipes are counted first. */
    static boolean smelting(ClassNode node) {
        int places = 0;
        for (MethodNode m : node.methods) {
            if (m.name.equals("updateRecipesWithoutClear")) {
                for (AbstractInsnNode i : m.instructions.toArray()) {
                    if (i.getOpcode() == Opcodes.PUTFIELD && ((FieldInsnNode) i).name.equals("size")) {
                        InsnList add = new InsnList();
                        for (int local = 0; local < 3; local++) {
                            add.add(new VarInsnNode(Opcodes.ALOAD, local));
                        }
                        add.add(new MethodInsnNode(Opcodes.INVOKESTATIC, SELF, "smelted",
                                "(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Boolean;)V", false));
                        AbstractInsnNode start = i;
                        while (start.getOpcode() != Opcodes.ALOAD || start.getPrevious() != null
                                && start.getPrevious().getOpcode() == Opcodes.ALOAD) {
                            start = start.getPrevious(); // this, this.recipes.size()
                        }
                        m.instructions.insertBefore(start, add);
                        places++;
                        break;
                    }
                }
            }
        }
        return places == 1;
    }
}
