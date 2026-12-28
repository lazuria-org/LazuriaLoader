package lazuria.multiplayer.rules;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;

/**
 * What falls out of a menu as it closes falls once (rule {@code menus.dropped-once}). A crafting menu drops what lies in
 * its grid and leaves it in the grid, for it is thrown away. The screens of some classic benches close their menu
 * themselves and the game closes it again: in single player the two things on the ground are one stack, which the first
 * hand empties. A host saves the world and sends each to its guests, so they were two. One player's.
 */
public final class DroppedOnce {
    private final Set<Object> dropped = Collections.newSetFromMap(new IdentityHashMap<>());
    private long tick = -1;

    /** A screen or a menu closes in that tick; the closings of one tick are one. */
    public void closing(long now) {
        if (tick != now) {
            tick = now;
            dropped.clear();
        }
    }

    /** That stack is about to fall: whether it did already, as the same menu closed. */
    public boolean fell(Object stack, long now) {
        return tick == now && !dropped.add(stack);
    }
}
