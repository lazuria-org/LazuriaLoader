package lazuria.mods.patches.ic2;

import lazuria.api.AdapterContext;
import lazuria.mods.patches.HostedMod;
import lazuria.mods.patches.PersonalFields;

/** A measurement spans two uses. A second guest's reading must not start it over. */
public final class ClassicToolsPatch extends HostedMod {
    private static final String SHA = "cb0676f7ab63c468ebf4c4ecd40fed7a155a4fc79c3477b60d90897fe19c04b5";
    private static final String METER = "ic2/ItemToolMeter";
    private static final String LASER = "ic2/ItemToolMiningLaser";

    @Override
    public String id() {
        return "mod-patch.classic-tools";
    }

    @Override
    public void configure(AdapterContext context) {
        patch(context, SHA, n -> PersonalFields.split(n, context.mappings(), ClassicToolsPatch::personal), METER, LASER);
    }

    static boolean personal(String owner, String name) {
        return owner.equals(LASER) && name.equals("setting")
                || owner.equals(METER) && name.matches("lastMeasureTime|lastMeasuredTileEntity|lastTotalEnergyConducted");
    }
}
