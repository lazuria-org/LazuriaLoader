package lazuria.mods.bridge125.api.era;

import java.util.HashMap;
import java.util.Map;
import lazuria.mods.bridge125.api.BaseMod;
import lazuria.mods.bridge125.api.GameShapes;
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
     * The next type: with the player's Beta ModLoader in the game (a classic pack's), from its counter too, since both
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
        return OWNERS.containsKey(type) ? renderWorld(renderer, world, x, y, z, block, type)
                : !drawn && GameShapes.drawn(type) ? GameShapes.world(renderer, world, block, x, y, z) : drawn;
    }

    /** End of Beta's {@code renderAsItem}. */
    public static void inventory(BlockRenderer renderer, Block block, int metadata) {
        int type = block.getRenderType();
        if (OWNERS.containsKey(type)) {
            renderInventory(renderer, block, metadata, type);
        } else if (GameShapes.item3d(type)) {
            GameShapes.item(renderer, block, metadata);
        } else if (type == CHEST && chests() != null) {
            try {
                Object helper = chests().getDeclaringClass().getField("f_06535474").get(null);
                chests().invoke(helper, block, metadata, 1.0F);
            } catch (ReflectiveOperationException error) {
                throw new IllegalStateException("1.2.5 bridge: a chest drawn as an item", error);
            }
            org.lwjgl.opengl.GL11.glEnable(org.lwjgl.opengl.GL12.GL_RESCALE_NORMAL);
        }
    }

    /** 1.2.5's render type of a chest, which Beta draws as a cube of its own type. */
    private static final int CHEST = 22;
    private static java.lang.reflect.Method chests;
    private static boolean asked;

    /**
     * 1.2.5's {@code ChestItemRenderHelper.renderChest(block, metadata, brightness)}, which draws a chest's item by its
     * block entity's model and which a mod replaces with its own (Iron Chests): there when a mod reaches the class.
     */
    private static java.lang.reflect.Method chests() {
        if (!asked) {
            asked = true;
            try {
                chests = Vanilla.type("C_76184537").getMethod("m_15650289", Block.class, int.class, float.class);
            } catch (IllegalStateException | NoSuchMethodException absent) {
                chests = null;
            }
        }
        return chests;
    }

    /** Whether a classic pack's InfSprites draws, which binds its own sheet before each face it draws in no world. */
    public static boolean rebound;

    /** The start of each face of a block: in a slot or a hand, the block's own file again. */
    public static void face(WorldView world, Block block) {
        if (rebound && world == null) {
            String file = Textures.block(block);
            if (!Textures.TERRAIN.equals(file)) {
                Textures.bind(file);
            }
        }
    }

    /** End of Beta's {@code isItem3d}. */
    public static boolean item3d(boolean item3d, int type) {
        return OWNERS.containsKey(type) ? full3d(type) : item3d || type == CHEST && chests() != null
                || GameShapes.item3d(type);
    }
}
