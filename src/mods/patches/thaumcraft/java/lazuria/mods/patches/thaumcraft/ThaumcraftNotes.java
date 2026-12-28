package lazuria.mods.patches.thaumcraft;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * What the mod notes about its one player, kept apart for each guest of a host: where its boots are in a leap, when its
 * worn things mend next, and what the player carries ({@code checkInventory}).
 */
final class ThaumcraftNotes {
    private static final String EVENTS = "thaumcraft.ThaumCraftEvents";
    private static final String[] NAMES = {"prevOnGround", "stompCooldown", "playedFire", "startedJump", "fallCount"};
    private static final Object[] FIRST = {true, 0, false, false, 0.0f, 0L, new short[] {-1, -1, -1, -1, -1}, null, false};
    private final Map<Object, Object[]> kept = Collections.synchronizedMap(new WeakHashMap<>());

    /** Runs the mod's code with its notes about that player, and keeps them for the player's next turn. */
    void turn(Object player, Runnable action) {
        Object[] own = swap(kept.getOrDefault(player, FIRST));
        try {
            action.run();
        } finally {
            kept.put(player, swap(own));
        }
    }

    private static Object[] swap(Object[] to) {
        Object events = Thaumcraft.get(Thaumcraft.MOD, "events", Thaumcraft.mod());
        Object[] before = new Object[FIRST.length];
        for (int i = 0; i < NAMES.length; i++) {
            before[i] = Thaumcraft.get(EVENTS, NAMES[i], events);
            Thaumcraft.set(EVENTS, NAMES[i], events, to[i]);
        }
        before[5] = Thaumcraft.get(EVENTS, "repairTimer", null);
        Thaumcraft.set(EVENTS, "repairTimer", null, to[5]);
        String[] ofMod = {"inventory", "currentAura", "carpetMounted"};
        for (int i = 0; i < ofMod.length; i++) {
            before[6 + i] = Thaumcraft.get(Thaumcraft.MOD, ofMod[i], null);
            Thaumcraft.set(Thaumcraft.MOD, ofMod[i], null, to[6 + i]);
        }
        return before;
    }
}
