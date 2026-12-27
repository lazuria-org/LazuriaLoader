package lazuria.mods.patches.ee2;

import lazuria.api.Adapter;
import lazuria.api.AdapterContext;
import lazuria.api.Archive;
import lazuria.api.Claim;
import lazuria.api.Environment;
import lazuria.mods.patches.GuestMessages;

/**
 * Equivalent Exchange 2 1.4.6.7 on a host: a guest's client tells its server on channel {@code EE2} of a key (message
 * 0, then the key's number), and the client build does nothing with it. The host does what the key does in single
 * player, as that guest: the extra key, charge, toggle, release, a left click, and a jump and a sneak each tick.
 */
public final class Ee2GuestKeysPatch implements Adapter {
    private static final String SHA256 = "29e39dac91c7753bfc67a49741a96b827f2e38edbcf84de49195c57630c70695";
    private static final String[] ACTS = {"doAlternate", "doCharge", "doToggle", "doRelease", "doLeftClick", "doJumpTick",
        "doSneakTick"};

    @Override
    public String id() {
        return "mod-patch.ee2-guest-keys";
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
        if (!GuestMessages.plays(context, SHA256)) {
            return;
        }
        GuestMessages.on(context, "EE2", (player, in) -> {
            int kind = in.readByte();
            int key = kind == 0 ? in.readInt() : -1;
            if (key >= 0 && key < ACTS.length) {
                GuestMessages.act("inWorld", player, GuestMessages.type("ee.EEBase"), ACTS[key]);
            }
        });
    }
}
