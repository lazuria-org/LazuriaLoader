package lazuli.loader.adapter.host.game;

/** What a guest's action used: the kind, then its fields (a block's place, an item slot, an entity id). */
final class Use {
    static final int NONE_KIND = 0;
    static final int BLOCK = 1;
    static final int ITEM = 2;
    static final int ENTITY = 3;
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
