package lazuli.loader.adapter.wideids;

/**
 * What {@link WideTransforms} adds to the game's chunk class when the game keeps one byte per
 * block: the high byte of each block id, and the chunk's own block methods under new names. The
 * game's names now lead to {@link WideStorage}, which composes the full id.
 */
public interface WideChunk {
    /** The high bytes, indexed like the chunk's block array; {@code null} while every id is below 256. */
    byte[] lazuli$wide();

    void lazuli$wide(byte[] high);

    /** The chunk's own block getter: the low byte. */
    int lazuli$low(int x, int y, int z);

    /** The chunk's own setter with metadata. */
    boolean lazuli$set(int x, int y, int z, int id, int metadata);

    /** The chunk's own setter without metadata. */
    boolean lazuli$setPlain(int x, int y, int z, int id);

    /** The chunk's own load-time cleanup, which clears every low byte no block is registered for. */
    void lazuli$fill();
}
