package lazuli.loader.adapter.bridge125.api;

import net.minecraft.block.Block;

/**
 * Where the 1.2.5 bridge picks numeric block ids: Forge 1.2.5's {@code Configuration} rule, kept
 * inside Beta 1.7.3's range of {@code Block.BY_ID}. This is the one place the bridge chooses an id;
 * the loader's id plan takes it over from here.
 */
public final class Ids {
    private Ids() {
    }

    /**
     * Forge's choice for a block id property the configuration does not have yet: the default when
     * no block and no other property of the same configuration holds it, else the highest such id.
     *
     * @param claimed the ids the configuration's block properties hold
     * @throws RuntimeException when Beta has no free id, with Forge's message
     */
    public static int newBlock(String key, int wanted, boolean[] claimed) {
        if (wanted >= 0 && wanted < Block.BY_ID.length && Block.BY_ID[wanted] == null && !claimed[wanted]) {
            return wanted;
        }
        for (int id = Block.BY_ID.length - 1; id >= 0; id--) {
            if (Block.BY_ID[id] == null && !claimed[id]) {
                if (wanted >= Block.BY_ID.length) {
                    ModLoader.getLogger().warning("1.2.5 bridge: block id " + wanted + " of " + key
                            + " is above Beta's " + (Block.BY_ID.length - 1) + "; it takes " + id);
                }
                return id;
            }
        }
        throw new RuntimeException("No more block ids available for " + key);
    }

    /**
     * A block id a configuration already holds. Beta stores one byte per block, so an id above its
     * range stops the game instead of being cut short in the world.
     */
    public static int configuredBlock(String key, int id) {
        if (id < 0 || id >= Block.BY_ID.length) {
            throw new IllegalStateException("bridge125.block-id: the configured block id " + id + " of " + key
                    + " is outside Beta 1.7.3's 0 to " + (Block.BY_ID.length - 1) + "; change it in the mod's"
                    + " configuration file");
        }
        return id;
    }
}
