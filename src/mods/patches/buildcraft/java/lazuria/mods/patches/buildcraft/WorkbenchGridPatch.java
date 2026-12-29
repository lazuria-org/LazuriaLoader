package lazuria.mods.patches.buildcraft;

import lazuria.api.AdapterContext;
import lazuria.api.Mappings;
import lazuria.mods.patches.CopiedGrid;
import lazuria.mods.patches.HostedMod;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;

/** Beta BuildCraft's auto workbench has one grid for all who have it open ({@link CopiedGrid}). */
public final class WorkbenchGridPatch extends HostedMod {
    private static final String SHA = "ddb17cb9280111dc9858912283006ca1a1bc6ebff35e75e9bf87f9695cf32947";
    private static final String MENU = "buildcraft/factory/ContainerAutoWorkbench";

    @Override
    public String id() {
        return "mod-patch.auto-workbench-grid";
    }

    @Override
    public void configure(AdapterContext context) {
        inWorld(context, SHA, 1, node -> oneGrid(node, context.mappings()), MENU, "era125/" + MENU);
    }

    /** Its grid is the game's workbench menu's. */
    static boolean oneGrid(ClassNode node, Mappings names) {
        FieldInsnNode grid = new FieldInsnNode(Opcodes.GETFIELD, node.name, names.mapField("official", "it", "a", "Lmq;"),
                "L" + names.mapClass("official", "mq") + ";");
        return CopiedGrid.weave(node, names, grid, "tile", 0);
    }
}
