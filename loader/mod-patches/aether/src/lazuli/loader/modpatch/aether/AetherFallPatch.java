package lazuli.loader.modpatch.aether;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Collections;
import java.util.Map;
import lazuli.loader.hooks.b173.Access;
import lazuli.loader.modpatch.GuestTickPatch;

/**
 * Aether 1.02 with the inAether patch over its {@code mod_Aether}: falling out of the Aether for each guest.
 *
 * <p>The mod's tick hook sends its local player home when it falls below the Aether's islands (y
 * below -2 in the Aether's dimension): the dimension travel through the portal block's dimension,
 * then the player at y 127 above the same place. The hook runs once (it also loads and saves the
 * mod's world data and draws its HUD), so a guest who fell off an island fell into the void and
 * died. This patch runs that travel for each guest at its tick: the travel goes through the mod's
 * own call ({@code DimensionBase.usePortal}), which the host turns into moving that guest; the
 * cloud parachute and the carried mount stay the single player's.
 *
 * <p>Evidence: the host round 3 survey of the pack's tick hooks ({@code mod_Aether.OnTickInGame}
 * mixes world data, HUD and this travel in one method) and the host round 4 headless run of a guest
 * stepping off an Aether island ({@code phase1d-host4/logs/aether-fall}): it fell to y -2.2 in the
 * Aether, the host moved it to the overworld at y 127 above the same place, and it fell from there.
 */
public final class AetherFallPatch extends GuestTickPatch {
    private int aether;
    private Method usePortal;
    private int portal;

    @Override
    public String id() {
        return "aether-fall";
    }

    @Override
    protected String version() {
        return "Aether 1.02 with the inAether patch";
    }

    @Override
    protected Map<String, String> targets() {
        return Collections.singletonMap("mod_Aether.class",
                "86c061011da0ccfc5643b8ebfe4a917787277e798c729ab868f461727da98dee");
    }

    @Override
    protected void bind(ClassLoader game) throws ReflectiveOperationException {
        Object dimension = field(Class.forName("mod_Aether", false, game), "dim").get(null);
        aether = field(dimension.getClass(), "number").getInt(dimension);
        usePortal = Class.forName("DimensionBase", false, game).getMethod("usePortal", int.class);
        Object block = field(Class.forName("AetherBlocks", false, game), "Portal").get(null);
        portal = (Integer) block.getClass().getMethod("getDimNumber").invoke(block);
    }

    @Override
    protected void guestTick(Object player, Object minecraft) throws ReflectiveOperationException {
        if ((Integer) Access.player_dimension(player) != aether || (Double) Access.entity_y(player) >= -2.0) {
            return;
        }
        usePortal.invoke(null, portal);
        Access.entity_place(player, (Double) Access.entity_x(player), 127.0, (Double) Access.entity_z(player),
                (Float) Access.entity_yaw(player), 0.0f);
    }
}
