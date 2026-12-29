package lazuria.mods.patches.minefactory;

import lazuria.api.AdapterContext;
import lazuria.mods.patches.CopiedGrid;
import lazuria.mods.patches.HostedMod;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.FieldInsnNode;

/** MineFactory's crafter has one pattern for all who have it open ({@link CopiedGrid}): the nine places behind its store. */
public final class CrafterGridPatch extends HostedMod {
    private static final String SHA = "94b9307df00a1e1fd2cae8813d8febf7691bc1d995b4a0d5ebfcdd4484cbf773";
    private static final String MENU = "fizz/minefactoryreloaded/core/ContainerFactoryCrafter";
    private static final int STORE = 9;

    @Override
    public String id() {
        return "mod-patch.factory-crafter-grid";
    }

    @Override
    public void configure(AdapterContext context) {
        String grid = "L" + context.mappings().mapClass("official", "mq") + ";";
        inWorld(context, SHA, 1, node -> CopiedGrid.weave(node, context.mappings(), new FieldInsnNode(Opcodes.GETFIELD,
                node.name, "craftingMatrix", grid), "factorycrafter", STORE), MENU);
    }
}
