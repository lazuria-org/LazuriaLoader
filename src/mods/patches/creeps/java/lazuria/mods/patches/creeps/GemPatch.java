package lazuria.mods.patches.creeps;

import lazuria.api.AdapterContext;
import lazuria.mods.patches.HostedMod;
import lazuria.mods.patches.PersonalFields;

/** More Creeps keeps the charge and motion of a sky gem and the radio's next order on the items. */
public final class GemPatch extends HostedMod {
    private static final String SHA = "7dbbd628da562f49bb7370c696978ef9db37e9338e3b9661264462d2742075b6";
    private static final String GEM = "CREEPSItemSkyGem";
    private static final String RADIO = "CREEPSItemGuineaPigRadio";

    @Override
    public String id() {
        return "mod-patch.personal-gem";
    }

    @Override
    public void configure(AdapterContext context) {
        patch(context, SHA, n -> PersonalFields.split(n, context.mappings(), GemPatch::personal), GEM, RADIO);
    }

    static boolean personal(String owner, String name) {
        return owner.equals(GEM) && name.matches("usage|jumpboost|floatcycle|floatdir")
                || owner.equals(RADIO) && name.equals("pickup");
    }
}
