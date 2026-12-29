package lazuria.mods.patches.craftingtable;

import java.util.Arrays;
import java.util.List;
import lazuria.api.Adapter;
import lazuria.api.AdapterContext;
import lazuria.api.Archive;
import lazuria.api.Claim;
import lazuria.api.ClassTransform;
import lazuria.api.Environment;
import lazuria.api.Mappings;
import lazuria.api.Severity;
import lazuria.api.Side;
import lazuria.mods.patches.GuestMessages;

/**
 * Crafting Table II on a host. Its slots show what the player's things can make, from one store for every open table and
 * from the top of a list that each screen rolls. A host has a table open for each guest: they saw one another's offers,
 * and a click, which names a slot alone, made what the host's own list had there.
 *
 * <ul>
 *   <li>Each open table has a store of its own.
 *   <li>A guest's client says which recipe it clicks, right before the click, and the host makes that one
 *       ({@link CraftingTable}).
 *   <li>A guest's client lists its offers itself, as it always did, and no longer shows the host's list over them. The
 *       host's list changes when the guest's things do: then the client lists anew, where its screen is rolled to.
 * </ul>
 */
public final class CraftingTablePatch implements Adapter {
    private static final String U = "net/minecraft/unmapped/";
    private static final List<String> TYPES = Arrays.asList(CraftingTableCode.MENU, CraftingTableCode.SLOT,
            CraftingTableCode.SCREEN);

    @Override
    public String id() {
        return "mod-patch.crafting-table-guests";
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
        if (context.environment().side() != Side.CLIENT) {
            return; // a host is a client
        }
        Mappings names = context.mappings();
        String stack = "(L" + U + "C_88708284;)V";
        CraftingTable.names(names.mapField("intermediary", U + "C_88708284", "f_59294634", "I"),
                names.mapField("intermediary", U + "C_88708284", "f_60602012", "I"),
                names.mapMethod("intermediary", U + "C_88708284", "m_21098843", "()I"));
        CraftingTableCode code = new CraftingTableCode(names.mapMethod("intermediary", U + "C_12356698", "m_06487241", stack),
                names.mapDescriptor("intermediary", stack), names.mapField("intermediary", U + "C_64041439", "f_50876584", "Z"),
                names.mapMethod("official", "dw", "a", "()V"));
        context.transforms().register("crafting-table-guests", ClassTransform.Phase.PATCH, 0, ClassTransform.Scope.MOD, TYPES,
                (name, bytes) -> {
                    byte[] out = code.patch(name, bytes);
                    if (out == null) {
                        context.diagnostics().log(Severity.WARNING, name
                                + ": not the Crafting Table II known here; guests of a host may get another item than they click");
                    }
                    return out;
                });
        GuestMessages.on(context, CraftingTable.CHANNEL, CraftingTable::told);
    }
}
