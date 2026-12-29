package lazuria.mods.patches.redpower;

import lazuria.api.Adapter;
import lazuria.api.AdapterContext;
import lazuria.api.Archive;
import lazuria.api.Claim;
import lazuria.api.Environment;
import lazuria.mods.patches.GuestMessages;

/**
 * RedPower Core 2.0pr5b2 for Minecraft 1.2.5 on a host. It has two packets, which the bridge carries on a channel: one says
 * what a block entity is (its covers, its wires, what its tubes hold) and is its server's; the other is a click or a key in
 * the menu a player has open, and is a guest's. A guest may send the second alone.
 */
public final class RedPowerGuestsPatch implements Adapter {
    private static final String CORE_SHA256 = "e9873e96bd970ebe7e3e430a1d0bcc21d06fd7d4e1c8906b41d83c7d367bb07d";

    @Override
    public String id() {
        return "mod-patch.redpower-guests";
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
        if (GuestMessages.plays(context, CORE_SHA256)) {
            context.events().on("hosting.payload", -10, e -> {
                if (e.arg(1) != null && "Lazuria125Packet".equals(e.arg(2))) {
                    e.result(GuestMessages.act("packet", e.arg(3), "eloraam.core.Packet212GuiEvent"));
                }
            });
        }
    }
}
