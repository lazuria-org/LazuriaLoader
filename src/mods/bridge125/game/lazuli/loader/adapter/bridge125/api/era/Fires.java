package lazuli.loader.adapter.bridge125.api.era;

import java.lang.reflect.Method;
import net.minecraft.block.Block;
import net.minecraft.world.World;
import net.minecraft.world.WorldView;

/**
 * Forge 1.2.5's fire hooks on Beta's fire ({@code forge-fire-sites}): a mod block's {@code getFlammability}
 * (the chance it catches and burns away), {@code isFlammable} and {@code getFireSpreadSpeed} (how much it
 * spreads fire), with its metadata at the place; any other block keeps Beta's number from Beta's table.
 * Beta's fire names no side, so the hooks hear the side below (0).
 */
public final class Fires {
    /** The Beta fire method that read the table: a neighbour burning, a flammable place, a place spreading fire. */
    private static final int BURN = 0;
    private static final int FLAMMABLE = 1;
    private static final Overrides CATCH = new Overrides("getFlammability", WorldView.class, int.class, int.class,
            int.class, int.class, int.class);
    private static final Overrides IS_FLAMMABLE = new Overrides("isFlammable", WorldView.class, int.class, int.class,
            int.class, int.class, int.class);
    private static final Overrides SPREAD = new Overrides("getFireSpreadSpeed", World.class, int.class, int.class,
            int.class, int.class, int.class);

    private Fires() {
    }

    /** The table's value at the place, or the mod block's hook's answer there. */
    public static int chance(int beta, WorldView view, int x, int y, int z, int kind) {
        Block block = Block.BY_ID[view.getBlock(x, y, z)];
        if (block == null) {
            return beta;
        }
        int metadata = view.getBlockMetadata(x, y, z);
        if (kind == BURN) {
            Method own = CATCH.of(block);
            return own == null ? beta : (Integer) Overrides.call(own, block, view, x, y, z, metadata, 0);
        } else if (kind == FLAMMABLE) {
            Method own = IS_FLAMMABLE.of(block);
            return own == null ? beta : (Boolean) Overrides.call(own, block, view, x, y, z, metadata, 0) ? 1 : 0;
        }
        Method own = SPREAD.of(block);
        return own == null || !(view instanceof World) ? beta
                : (Integer) Overrides.call(own, block, view, x, y, z, metadata, 0);
    }
}
