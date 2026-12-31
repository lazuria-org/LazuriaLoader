package lazuria.multiplayer.plugins.api;

import java.nio.file.Path;
import java.util.List;

/** Dedicated plugin contract v1. All callbacks and host access are synchronous on the game thread. */
public interface ServerPlugin {
    void enable(Context context) throws Exception;

    default void disable() throws Exception { }
    default void joined(String player) { }
    default void left(String player) { }
    /** Require operator approval before first registration for a player with existing plugin rights. */
    default boolean reservesName(String player) { return false; }
    /** Return false to veto a write. This callback may only read the world. */
    default boolean allow(Change change) { return true; }
    /** Opt in to coalesced end-of-tick notifications. */
    default boolean observeChanges() { return false; }
    /** Called after a successful block change. */
    default void changed(Change change) { }

    /** At most one plugin may supply permission decisions. A null decision defers to host defaults. */
    interface PermissionSource {
        Boolean permission(String player, String node);
    }

    interface Sender {
        String name();
        boolean console();
        boolean op();
        boolean has(String permission);
        void reply(String text);
    }

    /** Position at command dispatch, derived from the server's player rather than command arguments. */
    final class Position {
        public final int dimension, x, y, z;
        public Position(int dimension, int x, int y, int z) {
            this.dimension = dimension;
            this.x = x;
            this.y = y;
            this.z = z;
        }
    }

    /** A single new, untagged inventory stack. Each stack requires one empty main slot. */
    final class Grant {
        public final int id, count;
        public Grant(int id, int count) {
            if (id <= 0 || id > 32767 || count < 1 || count > 64) {
                throw new IllegalArgumentException("Invalid item or stack size");
            }
            this.id = id;
            this.count = count;
        }
    }

    interface PlayerActions {
        /** Spawn column for the player's current world. */
        default Position spawn(String player) { throw new UnsupportedOperationException("Spawn unavailable"); }
        /** Move only to a checked, unobstructed destination within this dimension. */
        default boolean travel(String player, Position at) { return false; }
        /** False guarantees no item was granted. Exceptions after a grant must never be retried blindly. */
        default boolean deliver(String player, List<Grant> items) { return false; }
    }

    interface Context extends PlayerActions {
        Position position(String player);
        Path data();
        void log(String message);
        void command(String name, String permission, Command command);
        void schedule(int ticks, Runnable task);
        List<String> online();
        boolean op(String player);
        boolean has(String player, String permission);
        void tell(String player, String text);
        int dimension(String player);
        int block(int dimension, int x, int y, int z);
        boolean setBlock(int dimension, int x, int y, int z, int id, int metadata);
        List<String> mods();
    }

    interface Command {
        void run(Sender sender, String[] arguments) throws Exception;
    }

    /** The host supplies implementations of this interface. Only the game half links Minecraft. */
    interface Access extends PlayerActions {
        Position position(String player);
        List<String> online();
        void tell(String player, String text);
        boolean op(String player);
        int dimension(String player);
        int block(int dimension, int x, int y, int z);
        boolean setBlock(String owner, int dimension, int x, int y, int z, int id, int metadata);
        List<String> mods();
        void log(String line);
    }

    enum Cause { PLAYER, INTERACTION, MACHINE, EXPLOSION, PISTON, PLUGIN, WORLD }

    final class Change {
        public final Cause cause;
        /** Player name, machine class and coordinates, plugin id, or an empty string for environmental edits. */
        public final String actor;
        /** Name stored by the host on a machine. Empty means no known owner. */
        public final String owner;
        public final int dimension, x, y, z, before, after, metadata;

        public Change(Cause cause, String actor, int dimension, int x, int y, int z, int before, int after, int metadata) {
            this(cause, actor, cause == Cause.PLAYER || cause == Cause.INTERACTION ? actor : "", dimension, x, y, z, before, after, metadata);
        }

        public Change(Cause cause, String actor, String owner, int dimension, int x, int y, int z,
                int before, int after, int metadata) {
            this.owner = owner;
            this.cause = cause;
            this.actor = actor;
            this.dimension = dimension;
            this.x = x;
            this.y = y;
            this.z = z;
            this.before = before;
            this.after = after;
            this.metadata = metadata;
        }
    }
}
