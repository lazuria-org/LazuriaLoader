package lazuria.multiplayer.game.modcode;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import lazuria.multiplayer.game.server.Host;
import lazuria.multiplayer.modcode.TickFaults;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.Entity;

/**
 * The ticks of mods' block entities and entities on a host ({@link TickFaults}). One of the game's own runs as on the
 * official server: what it throws stops the host.
 */
public final class ModTicks {
    private static final Map<Class<?>, Boolean> MODS = new ConcurrentHashMap<>();
    private static Host of;
    private static TickFaults faults;

    private ModTicks() {
    }

    private static boolean hosted(Object ticking) {
        Host host = Host.running;
        if (host == null || !MODS.computeIfAbsent(ticking.getClass(), SideSplit::modClass)) {
            return false;
        }
        if (host != of) {
            of = host;
            faults = new TickFaults(host::log, ModTicks::left);
        }
        return true;
    }

    /** Runs a block entity's tick; false when the world shall run it itself. */
    public static boolean blockEntity(Object ticking) {
        if (!hosted(ticking)) {
            return false;
        }
        BlockEntity entity = (BlockEntity) ticking;
        faults.run(entity, () -> "the block entity " + name(entity) + " at " + entity.x + " " + entity.y + " " + entity.z
                + where(entity.world), of.ticks, entity::tick);
        return true;
    }

    /** Runs an entity's tick, or its tick on a mount; false when the world shall run it itself. */
    public static boolean entity(Object ticking, boolean rides) {
        if (!hosted(ticking)) {
            return false;
        }
        Entity entity = (Entity) ticking;
        faults.run(entity, () -> "the entity " + name(entity) + " at " + Math.round(entity.x) + " " + Math.round(entity.y)
                + " " + Math.round(entity.z) + where(entity.world), of.ticks, rides ? entity::rideTick : entity::tick);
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
