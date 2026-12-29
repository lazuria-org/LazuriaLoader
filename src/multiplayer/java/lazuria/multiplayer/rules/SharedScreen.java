package lazuria.multiplayer.rules;

import java.lang.ref.WeakReference;
import java.util.Set;

/**
 * Which of a mod's screens on a joined client the host has a copy of, and is told of what is done in (rule
 * {@code guest.own-screens}). The host builds a screen when the guest uses a block, an item or an entity, or when its own code
 * opens one; such a screen comes up here in that use, in a packet of the host's, or by a button of one that did. Any other is
 * the player's own (a map's way points, a mod's settings, a search), and what is typed there is nobody else's.
 */
public final class SharedScreen {
    private WeakReference<Object> shared = new WeakReference<>(null);

    /**
     * A screen opens. {@code taking}: the open one takes an input the host is told of. {@code causes}: the classes in whose
     * code the host has a part, looked for among what runs now.
     */
    public void opens(Object screen, boolean taking, StackTraceElement[] running, Set<String> causes) {
        boolean both = taking;
        for (int i = 0; i < running.length && !both; i++) {
            both = causes.contains(running[i].getClassName());
        }
        if (screen != null) {
            shared = new WeakReference<>(both ? screen : null);
        }
    }

    public boolean has(Object screen) {
        return screen != null && shared.get() == screen;
    }
}
