package lazuria.multiplayer.modcode;

/**
 * Guest: a mod's menu whose window is gone (rule {@code guest.menu-left}). It is looked at each tick, and is left once it is
 * the same for the second time: within a tick a window may come behind its menu.
 */
public final class LeftMenu {
    private Object seen;

    /** The menu the client has open, null for its own, and whether a window shows; true when the menu is to be closed. */
    public boolean left(Object menu, boolean window) {
        Object before = seen;
        seen = window ? null : menu;
        return seen != null && seen == before;
    }
}
