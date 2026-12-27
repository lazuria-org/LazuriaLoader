package lazuria.multiplayer.game.guest;

/** What a guest's action used: the kind, then its fields (a block's place, an item slot, an entity id). */
public final class Use {
    public static final int NONE_KIND = 0;
    public static final int BLOCK = 1;
    public static final int ITEM = 2;
    public static final int ENTITY = 3;
    static final int[] NONE = {NONE_KIND, 0, 0, 0};

    private Use() {
    }

    static int[] block(int x, int y, int z) {
        return new int[] {BLOCK, x, y, z};
    }

    static int[] item(int slot) {
        return new int[] {ITEM, slot, 0, 0};
    }

    static int[] entity(int id) {
        return new int[] {ENTITY, id, 0, 0};
    }
}
