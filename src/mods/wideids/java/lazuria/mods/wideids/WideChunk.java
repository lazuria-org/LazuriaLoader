package lazuria.mods.wideids;

/**
 * What {@link WideTransforms} adds to the game's chunk class when the game keeps one byte per
 * block: the high byte of each block id, and the chunk's own block methods under new names. The
 * game's names now lead to {@link WideStorage}, which composes the full id.
 */
public interface WideChunk {
    /** The high bytes, indexed like the chunk's block array; {@code null} while every id is below 256. */
    byte[] lazuria$wide();

    void lazuria$wide(byte[] high);

    /** The chunk's own block getter: the low byte. */
    int lazuria$low(int x, int y, int z);

    /** The chunk's own setter with metadata. */
    boolean lazuria$set(int x, int y, int z, int id, int metadata);

    /** The chunk's own setter without metadata. */
    boolean lazuria$setPlain(int x, int y, int z, int id);

    /** The chunk's own load-time cleanup, which clears every low byte no block is registered for. */
    void lazuria$fill();
}
