package lazuria.multiplayer.game.modcode;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import lazuria.multiplayer.game.joined.GuestSync;
import lazuria.multiplayer.game.server.Host;
import lazuria.multiplayer.modcode.TickFaults;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.Entity;

/**
 * The ticks of mods' block entities and entities on a host, and in the world a joined client shows ({@link TickFaults}).
 * One of the game's own runs as on the official server: what it throws stops the host. A guest's client runs the same
 * mods' code on what the host told it, which may lack what the code asks: the error ended the guest's game.
 */
public final class ModTicks {
    private static final Map<Class<?>, Boolean> MODS = new ConcurrentHashMap<>();
    private static final TickFaults CLIENT = new TickFaults(line -> System.out.println("[lazuria-loader] " + line), ModTicks::left);

    private ModTicks() {
    }

    /** A static log callback bound to a host would keep its worlds after a LAN game closed. */
    public static TickFaults forHost(Host host) {
        return new TickFaults(host::log, ModTicks::left);
    }

    private static TickFaults hosted(Object ticking) {
        Host host = Host.running;
        if (host == null && !GuestSync.joined() || !MODS.computeIfAbsent(ticking.getClass(), SideSplit::modClass)) {
            return null;
        }
        return host == null ? CLIENT : host.tickFaults;
    }

    private static long now() {
        Host host = Host.running;
        return host == null ? System.nanoTime() / 50_000_000L : host.ticks;
    }

    /** Runs a block entity's tick; false when the world shall run it itself. */
    public static boolean blockEntity(Object ticking) {
        TickFaults faults = hosted(ticking);
        if (faults == null) {
            return false;
        }
        BlockEntity entity = (BlockEntity) ticking;
        faults.run(entity, () -> "the block entity " + name(entity) + " at " + entity.x + " " + entity.y + " " + entity.z
                + where(entity.world), now(), entity::tick);
        return true;
    }

    /** Runs an entity's tick, or its tick on a mount; false when the world shall run it itself. */
    public static boolean entity(Object ticking, boolean rides) {
        TickFaults faults = hosted(ticking);
        if (faults == null) {
            return false;
        }
        Entity entity = (Entity) ticking;
        faults.run(entity, () -> "the entity " + name(entity) + " at " + Math.round(entity.x) + " " + Math.round(entity.y)
                + " " + Math.round(entity.z) + where(entity.world), now(), rides ? entity::rideTick : entity::tick);
        return true;
    }

    private static boolean left(Object failed) {
        return failed instanceof BlockEntity ? ((BlockEntity) failed).isRemoved() : ((Entity) failed).removed;
    }

    private static String where(net.minecraft.world.World world) {
        return world == null || world.dimension == null ? "" : " in dimension " + world.dimension.id;
    }

    /** The class and the archive it comes from: of a 1.2.5 mod the installed one, not its translated copy. */
    private static String name(Object ticking) {
        Class<?> type = ticking.getClass();
        java.security.ProtectionDomain home = type.getProtectionDomain();
        try {
            home = (java.security.ProtectionDomain) Class.forName("lazuria.mods.bridge125.api.era.CodeSources", false,
                    type.getClassLoader()).getMethod("getProtectionDomain", Class.class).invoke(null, type);
        } catch (ReflectiveOperationException | LinkageError none) {
            // no 1.2.5 mods here
        }
        java.security.CodeSource source = home == null ? null : home.getCodeSource();
        String path = source == null || source.getLocation() == null ? "" : source.getLocation().getPath();
        return type.getName() + " (" + path.substring(path.lastIndexOf('/') + 1) + ")";
    }
}
