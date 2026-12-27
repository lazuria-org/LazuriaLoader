package lazuli.loader.adapter.bridge125.api.era;

import java.util.HashMap;
import java.util.Map;
import lazuli.loader.adapter.bridge125.api.BaseMod;
import net.minecraft.block.Block;
import net.minecraft.client.render.block.BlockRenderer;
import net.minecraft.world.WorldView;

/**
 * ModLoader 1.2.5's block models: a render type a mod takes with {@code getUniqueBlockModelID}, and
 * the mod draws blocks of that type in the world ({@code renderWorldBlock}) and as items
 * ({@code renderInvBlock}). The loader's patch of Beta's block renderer ({@code BlockModels})
 * reaches {@link #world}, {@link #inventory} and {@link #item3d} once Beta is done with a type.
 */
public final class Models {
    /** ModLoader's first model id, above every render type of the game. */
    static final int FIRST = 1000;
    private static final Map<Integer, BaseMod> OWNERS = new HashMap<>();
    private static final Map<Integer, Boolean> ITEM_3D = new HashMap<>();
    private static int next = FIRST;

    private Models() {
    }

    /** A new render type, drawn by {@code mod}; {@code item3d} draws its item as a block. */
    public static int take(BaseMod mod, boolean item3d) {
        int id = sharedType();
        OWNERS.put(id, mod);
        ITEM_3D.put(id, item3d);
        return id;
    }

    /**
     * The next type: with the player's Beta ModLoader in the game (MangoPack's), from its counter too, since both
     * count from 1000 and Beta's draws its own mods' types first; else from the bridge's own.
     */
    private static int sharedType() {
        try {
            java.lang.reflect.Field beta = Class.forName("ModLoader", false, Models.class.getClassLoader())
                    .getDeclaredField("nextBlockModelID");
            beta.setAccessible(true);
            int id = Math.max(beta.getInt(null), next);
            beta.setInt(null, id + 1);
            next = id + 1;
            return id;
        } catch (ReflectiveOperationException | LinkageError absent) {
            return next++;
        }
    }

    /** {@code ModLoader.renderWorldBlock}: whether the type's mod drew anything. */
    public static boolean renderWorld(BlockRenderer renderer, WorldView world, int x, int y, int z, Block block,
            int type) {
        BaseMod mod = OWNERS.get(type);
        return mod != null && mod.renderWorldBlock(renderer, world, x, y, z, block, type);
    }

    /** {@code ModLoader.renderInvBlock}. */
    public static void renderInventory(BlockRenderer renderer, Block block, int metadata, int type) {
        BaseMod mod = OWNERS.get(type);
        if (mod != null) {
            mod.renderInvBlock(renderer, block, metadata, type);
        }
    }

    /** {@code ModLoader.renderBlockIsItemFull3D}. */
    public static boolean full3d(int type) {
        return Boolean.TRUE.equals(ITEM_3D.get(type));
    }

    /** End of Beta's {@code tesselateInWorld}: a mod's type is drawn by its mod. */
    public static boolean world(boolean drawn, BlockRenderer renderer, WorldView world, Block block, int x, int y,
            int z) {
        int type = block.getRenderType();
        return OWNERS.containsKey(type) ? renderWorld(renderer, world, x, y, z, block, type) : drawn;
    }

    /** End of Beta's {@code renderAsItem}. */
    public static void inventory(BlockRenderer renderer, Block block, int metadata) {
        int type = block.getRenderType();
        if (OWNERS.containsKey(type)) {
            renderInventory(renderer, block, metadata, type);
        }
    }

    /** End of Beta's {@code isItem3d}. */
    public static boolean item3d(boolean item3d, int type) {
        return OWNERS.containsKey(type) ? full3d(type) : item3d;
    }
}
