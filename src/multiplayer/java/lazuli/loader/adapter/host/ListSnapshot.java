package lazuli.loader.adapter.host;

import java.util.Collection;

/**
 * A copy of one of the world's lists for the host's own item count (its conservation check around a guest's
 * click), which the official server does not make. The count reads each inventory it walks; a mod's inventory read
 * may add to the list being walked (a block entity made for a neighbour it looks at), and a walk over the list
 * itself would fail with a concurrent modification, which the guest's packet handling turns into a kick.
 */
public final class ListSnapshot {
    private ListSnapshot() {
    }

    /** The list's elements as they are now; adding to the list later leaves this copy as it was. */
    public static Object[] taken(Collection<?> list) {
        return list.toArray();
    }
}
