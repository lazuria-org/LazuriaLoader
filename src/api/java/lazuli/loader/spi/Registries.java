package lazuli.loader.spi;

import java.util.List;

/** The registry facade: every block, item, entity, TileEntity and packet registration. */
public interface Registries {
    /** Registry kinds. */
    enum Kind {
        BLOCK,
        ITEM,
        ENTITY,
        TILE_ENTITY,
        PACKET
    }

    /** One recorded registration. */
    final class Entry {
        public final Kind kind;
        public final int id;
        public final String owner;
        public final String key;
        public final Object handle;

        public Entry(Kind kind, int id, String owner, String key, Object handle) {
            this.kind = kind;
            this.id = id;
            this.owner = owner;
            this.key = key;
            this.handle = handle;
        }

        @Override
        public String toString() {
            return kind + " " + id + " " + owner + " " + key;
        }
    }

    /**
     * Records a registration. {@code BLOCK} and {@code ITEM} are only recorded (the game registers
     * them in their constructors). {@code ENTITY}, {@code TILE_ENTITY} and {@code PACKET} are also
     * registered in the game; {@code handle} is then the {@code Class}. For {@code PACKET},
     * {@code key} is {@code both}, {@code clientbound} or {@code serverbound}. TileEntities have no
     * numeric id in the game: pass a negative id and the facade numbers them in registration order.
     *
     * @param owner {@code <adapter>:<mod>}
     * @throws LoaderException {@code registry.conflict} when the id is taken
     */
    void register(Kind kind, String owner, String key, int id, Object handle);

    /** The handle registered under the id, or {@code null}. */
    Object lookup(Kind kind, int id);

    /** The id registered under the key, or {@code -1}. */
    int idOf(Kind kind, String key);

    /** The lowest id in {@code [from, to]} with no registration, or {@code -1}. */
    int firstFree(Kind kind, int from, int to);

    /** Every registration, sorted by kind, then id. */
    List<Entry> snapshot();
}
