package lazuria.multiplayer.rules;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import lazuria.api.Archive;

/**
 * What a click in a mod's menu changed that the guest's client did not show by itself (rule {@code menus.click-effect}).
 * A click's changes are not echoed, as the guest saw them already. A mod's code may do more on the host as the stack is
 * laid down: Forestry's infuser takes the mead and the pollen at once and lays the brew beside them, and the guest went
 * on seeing what it had laid in. A plain click changes the clicked slot, a move with shift only slots of that item.
 */
public final class ClickEffects {
    private final List<Integer> slots = new ArrayList<>();
    private boolean on;
    private int clicked;
    private boolean quick;
    private int item;
    private boolean more;

    /** Even a vanilla menu can change between clicks when a mod works on the player's inventory. */
    public static boolean withMods(Iterable<Archive> archives) {
        for (Archive archive : archives) {
            if (archive.origin() != Archive.Origin.DERIVED && !archive.has("META-INF/services/lazuria.api.Adapter")) {
                return true;
            }
        }
        return false;
    }

    /** A click begins, in a slot that holds the item (0 for none); in one of the game's own menus nothing is kept. */
    public void begin(boolean modMenu, int slot, boolean quickMove, int holds) {
        slots.clear();
        more = false;
        on = modMenu;
        clicked = slot;
        quick = quickMove;
        item = holds;
    }

    /** The click changed a slot, from one item to another (0 for none), and it is not sent. */
    public void changed(int slot, int before, int after) {
        if (on) {
            slots.add(slot);
            more |= quick ? before != 0 && before != item || after != 0 && after != item : slot != clicked;
        }
    }

    /** The slots to send after all: each the click changed, when it did more than the guest's client shows. */
    public List<Integer> untold() {
        return more ? new ArrayList<>(slots) : Collections.emptyList();
    }
}
