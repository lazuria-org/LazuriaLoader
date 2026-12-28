package lazuria.mods.patches.ic2;

import lazuria.api.Adapter;
import lazuria.api.AdapterContext;
import lazuria.api.Archive;
import lazuria.api.Claim;
import lazuria.api.Environment;
import lazuria.mods.patches.GuestMessages;
import lazuria.mods.patches.KeyQuestions;
import lazuria.mods.patches.WornMotion;

/**
 * IndustrialCraft 2 1.97 for Minecraft 1.2.5 on a host: what a guest's client tells its server on channel {@code ic2},
 * by the first byte. 0 asks for a block entity's fields, which each guest gets behind its save data (the bridge's
 * {@code NetworkFields}); 1 is an item's event (item, damage, event); 2 the keys the guest holds (alt, boost, forward,
 * mode, jump), for the jetpacks, the quantum suit and the modes of the laser, the painter and the wrenches; 3 a block
 * entity's event (dimension, place, event), sent by the one button of its energy stores. The quantum boots take their
 * energy for a leap from how the guest rises ({@link WornMotion}).
 */
public final class Ic2GuestsPatch implements Adapter {
    private static final String SHA256 = "87dc6daa69b0594512db09bb736e8eaf7a6d9c0df1d264c97bca6ba01180a98a";
    private static final String CHANNEL = "ic2";

    @Override
    public String id() {
        return "mod-patch.ic2-guests";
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
        KeyQuestions.answer(context, "ic2-guest-keys", "ic2/platform/Keyboard", CHANNEL, "isAltKeyDown", "isBoostKeyDown",
                "isForwardKeyDown", "isModeSwitchKeyDown", "isJumpKeyDown");
        Ic2Events.tell(context);
        WornMotion.read(context, "ic2-guest-leap", "ic2/common/ItemArmorQuantumSuit");
        GuestMessages.on(context, CHANNEL, (player, in) -> {
            int kind = in.readByte();
            if (kind == 1) {
                GuestMessages.act("itemEvent", player, in.readInt(), in.readInt(), in.readInt());
            } else if (kind == 2) {
                GuestMessages.act("keys", player, CHANNEL, in.readInt());
            } else if (kind == 3) {
                GuestMessages.act("blockEntityEvent", player, in.readInt(), in.readInt(), in.readInt(), in.readInt(),
                        in.readInt());
            }
        });
    }
}
