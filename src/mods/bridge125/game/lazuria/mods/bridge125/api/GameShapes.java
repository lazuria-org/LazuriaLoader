package lazuria.mods.bridge125.api;

import lazuria.mods.bridge125.api.era.Tesselators;
import net.minecraft.block.Block;
import net.minecraft.client.render.block.BlockRenderer;
import net.minecraft.client.render.vertex.Tesselator;
import net.minecraft.world.WorldView;
import org.lwjgl.opengl.GL11;

/**
 * The shapes of 1.2.5's own blocks that Beta's block renderer does not know ({@code api/era/Models} asks here for a
 * render type Beta drew nothing for): iron bars and glass panes, vines, a fence gate, a lily pad, a stem, and any other
 * by its own bounds. Each is drawn as boxes of the block's own sprites, so that a block a player can make is seen.
 */
public final class GameShapes {
    private static final int PANE = 18;
    private static final int STEM = 19;
    private static final int VINE = 20;
    private static final int GATE = 21;
    private static final int LILY = 23;
    /** The last render type of 1.2.5's game. */
    private static final int LAST = 27;
    private static final int CHEST = 22;
    private static final int GLASS = 20;
    /** A closed gate across x, in sixteenths: two posts, two bars and what joins them. */
    private static final int[][] CLOSED = {{0, 5, 7, 2, 16, 9}, {14, 5, 7, 16, 16, 9}, {2, 6, 7, 14, 9, 9}, {2, 12, 7, 14, 15, 9},
        {6, 9, 7, 10, 12, 9}};
    /** The same gate open toward the end of z: each half turned on its post. */
    private static final int[][] OPEN = {{0, 5, 7, 2, 16, 9}, {14, 5, 7, 16, 16, 9}, {0, 6, 9, 2, 9, 15}, {0, 12, 9, 2, 15, 15},
        {0, 9, 13, 2, 12, 15}, {14, 6, 9, 16, 9, 15}, {14, 12, 9, 16, 15, 15}, {14, 9, 13, 16, 12, 15}};

    private GameShapes() {
    }

    /** Whether the type is one of 1.2.5's game that Beta lacks. */
    public static boolean drawn(int type) {
        return type >= PANE && type <= LAST && type != CHEST;
    }

    /** Whether 1.2.5 draws an item of the type as a block in a slot: the fence gate. */
    public static boolean item3d(int type) {
        return type == GATE;
    }

    /** The block at a place of the world. */
    public static boolean world(BlockRenderer renderer, WorldView world, Block block, int x, int y, int z) {
        int metadata = world.getBlockMetadata(x, y, z);
        switch (block.getRenderType()) {
            case PANE:
                pane(renderer, world, block, x, y, z);
                break;
            case VINE:
                vine(renderer, block, metadata, x, y, z);
                break;
            case GATE:
                for (int[] box : (metadata & 4) == 0 ? CLOSED : OPEN) {
                    box(renderer, block, turned(box, metadata & 3), x, y, z);
                }
                break;
            case LILY:
                box(renderer, block, new float[] {0, 0.0156F, 0, 1, 0.0157F, 1}, x, y, z);
                break;
            case STEM:
                stem(renderer, world, block, metadata, x, y, z);
                break;
            default:
                block.updateShape(world, x, y, z);
                renderer.tesselateBlock(block, x, y, z);
        }
        block.setShape(0, 0, 0, 1, 1, 1);
        return true;
    }

    private static void box(BlockRenderer renderer, Block block, float[] b, int x, int y, int z) {
        block.setShape(b[0], b[1], b[2], b[3], b[4], b[5]);
        renderer.tesselateBlock(block, x, y, z);
    }

    /** A box across x turned to the gate's facing: 0 toward the end of z, 1 the start of x, 2 the start of z, 3 the end of x. */
    static float[] turned(int[] box, int facing) {
        float[] b = new float[6];
        for (int i = 0; i < 6; i++) {
            b[i] = box[i] / 16.0F;
        }
        for (int turn = 0; turn < facing; turn++) { // a quarter turn: z becomes x from the other end
            b = new float[] {1 - b[5], b[1], b[0], 1 - b[2], b[4], b[3]};
        }
        return b;
    }

    /** A post at the middle with an arm to each side it joins, or all four when it joins none. */
    private static void pane(BlockRenderer renderer, WorldView world, Block block, int x, int y, int z) {
        boolean west = joins(world, block, x - 1, y, z);
        boolean east = joins(world, block, x + 1, y, z);
        boolean north = joins(world, block, x, y, z - 1);
        boolean south = joins(world, block, x, y, z + 1);
        boolean alone = !west && !east && !north && !south;
        float from = 7 / 16.0F;
        float to = 9 / 16.0F;
        if (west || east || alone) {
            box(renderer, block, new float[] {west || alone ? 0 : 0.5F, 0, from, east || alone ? 1 : 0.5F, 1, to}, x, y, z);
        }
        if (north || south || alone) {
            box(renderer, block, new float[] {from, 0, north || alone ? 0 : 0.5F, to, 1, south || alone ? 1 : 0.5F}, x, y, z);
        }
    }

    private static boolean joins(WorldView world, Block block, int x, int y, int z) {
        int id = world.getBlock(x, y, z);
        return id == block.id || id == GLASS || id > 0 && Block.BY_ID[id] != null && Block.BY_ID[id].isSolidRender();
    }

    /** A sheet on each side the metadata names (1 the end of z, 2 the start of x, 4 the start of z, 8 the end of x), else above. */
    private static void vine(BlockRenderer renderer, Block block, int metadata, int x, int y, int z) {
        float off = 0.05F;
        if ((metadata & 1) != 0) {
            box(renderer, block, new float[] {0, 0, 1 - off, 1, 1, 1 - off}, x, y, z);
        }
        if ((metadata & 2) != 0) {
            box(renderer, block, new float[] {off, 0, 0, off, 1, 1}, x, y, z);
        }
        if ((metadata & 4) != 0) {
            box(renderer, block, new float[] {0, 0, off, 1, 1, off}, x, y, z);
        }
        if ((metadata & 8) != 0) {
            box(renderer, block, new float[] {1 - off, 0, 0, 1 - off, 1, 1}, x, y, z);
        }
        if ((metadata & 15) == 0) {
            box(renderer, block, new float[] {0, 1 - off, 0, 1, 1 - off, 1}, x, y, z);
        }
    }

    /** A young stem stands lower: the crossed sprites sink into the ground by what has not grown. */
    private static void stem(BlockRenderer renderer, WorldView world, Block block, int metadata, int x, int y, int z) {
        float light = block.getBrightness(world, x, y, z);
        int color = block.getColor(world, x, y, z);
        Tesselator.INSTANCE.color(light * (color >> 16 & 255) / 255, light * (color >> 8 & 255) / 255, light * (color & 255) / 255);
        renderer.tesselateCross(block, metadata, x, y - 1 + (metadata * 2 + 2) / 16.0, z);
    }

    /** A fence gate in a slot or a hand: closed, about the middle, as the game draws a fence. */
    public static void item(BlockRenderer renderer, Block block, int metadata) {
        Tesselator draw = Tesselator.INSTANCE;
        GL11.glTranslatef(-0.5F, -0.5F, -0.5F);
        for (int[] each : CLOSED) {
            float[] b = turned(each, 0);
            block.setShape(b[0], b[1], b[2], b[3], b[4], b[5]);
            for (int side = 0; side < 6; side++) {
                draw.begin();
                Tesselators.normal(draw, side == 4 ? -1 : side == 5 ? 1 : 0, side == 0 ? -1 : side == 1 ? 1 : 0,
                        side == 2 ? -1 : side == 3 ? 1 : 0);
                face(renderer, block, side, block.getSprite(side, metadata));
                draw.end();
            }
        }
        GL11.glTranslatef(0.5F, 0.5F, 0.5F);
        block.setShape(0, 0, 0, 1, 1, 1);
    }

    private static void face(BlockRenderer renderer, Block block, int side, int sprite) {
        switch (side) {
            case 0: renderer.tesselateBottomFace(block, 0, 0, 0, sprite); break;
            case 1: renderer.tesselateTopFace(block, 0, 0, 0, sprite); break;
            case 2: renderer.tesselateNorthFace(block, 0, 0, 0, sprite); break;
            case 3: renderer.tesselateSouthFace(block, 0, 0, 0, sprite); break;
            case 4: renderer.tesselateWestFace(block, 0, 0, 0, sprite); break;
            default: renderer.tesselateEastFace(block, 0, 0, 0, sprite);
        }
    }
}
