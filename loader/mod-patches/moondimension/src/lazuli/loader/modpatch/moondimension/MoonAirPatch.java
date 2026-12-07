package lazuli.loader.modpatch.moondimension;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Map;
import java.util.TreeMap;
import lazuli.loader.hooks.b173.Access;
import lazuli.loader.modpatch.GuestTickPatch;

/**
 * Moon Mod SP (patched), with the Block ID Expansion MoonMod Support fix over its {@code mod_MoonDimension}:
 * air on the Moon for each guest.
 *
 * <p>The mod keeps the Moon's air, its gravity flag and the suffocation damage in its PlayerAPI player
 * base ({@code EntityPlayerMoon.onLivingUpdate}), and that base acts only while the mod's own field
 * {@code isMoonPlayer} is set, which the mod's tick hook sets from the local player's dimension. A
 * guest's player on the host never runs the player's living tick (its client owns its motion), and
 * the flag follows the host's own player, so a guest on the Moon kept its air and took no damage.
 * This patch runs that base's living update for each guest at its tick, with the flag set from the
 * guest's own dimension and put back afterwards; the base's air counter is the guest's own.
 *
 * <p>Evidence: the host round 3 survey of the pack's tick hooks (this mod's hook is one method that mixes
 * texture and HUD work with the flag above, so the generic call split cannot take the player part
 * out), and the host round 4 reading of the player base (the air, the gravity flag and the damage
 * live in it, behind that flag). No twin scene reaches the Moon yet: the loader tests prove the
 * per-guest tick this patch runs on, and a round 4 headless host bound it to the pack's classes and
 * ran it for a guest for 1,400 ticks without a failure ({@code phase1d-host4/logs/aether-fall}).
 */
public final class MoonAirPatch extends GuestTickPatch {
    private Class<?> base;
    private Method playerBase;
    private Method livingUpdate;
    private Field mod;
    private Field moonPlayer;
    private Field moonDimension;

    @Override
    public String id() {
        return "moondimension-air";
    }

    @Override
    protected String version() {
        return "Moon Mod SP (patched) with the Block ID Expansion MoonMod Support fix";
    }

    @Override
    protected Map<String, String> targets() {
        Map<String, String> t = new TreeMap<>();
        t.put("mod_MoonDimension.class", "27960a866af1da830439b62c5b384181980137146cae04418589f6e857056ce9");
        t.put("EntityPlayerMoon.class", "746847ffa142adf6911fb4b5a726ee8ba2081f19a0ae20a56577e99e1a2264a8");
        return t;
    }

    @Override
    protected void bind(ClassLoader game) throws ReflectiveOperationException {
        Class<?> modClass = Class.forName("mod_MoonDimension", false, game);
        base = Class.forName("EntityPlayerMoon", false, game);
        playerBase = method(Class.forName("PlayerAPI", false, game), "getPlayerBase", 2);
        livingUpdate = base.getMethod("onLivingUpdate");
        mod = field(base, "mod");
        moonPlayer = field(modClass, "isMoonPlayer");
        moonDimension = field(modClass, "dimNumber");
    }

    @Override
    protected void guestTick(Object player, Object minecraft) throws ReflectiveOperationException {
        Object moon = playerBase.invoke(null, player, base);
        if (moon == null) {
            return;
        }
        Object owner = mod.get(moon);
        boolean hostsFlag = moonPlayer.getBoolean(owner);
        moonPlayer.setBoolean(owner, (Integer) Access.player_dimension(player) == moonDimension.getInt(null));
        try {
            livingUpdate.invoke(moon);
        } finally {
            moonPlayer.setBoolean(owner, hostsFlag);
        }
    }
}
