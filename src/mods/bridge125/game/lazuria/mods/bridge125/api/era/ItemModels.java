package lazuria.mods.bridge125.api.era;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import lazuria.mods.bridge125.api.forge.IItemRenderer;
import lazuria.mods.bridge125.api.forge.IItemRenderer.ItemRenderType;
import lazuria.mods.bridge125.api.forge.IItemRenderer.ItemRendererHelper;
import net.minecraft.block.Block;
import net.minecraft.client.render.block.BlockRenderer;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.item.ItemStack;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

/**
 * Forge 1.2.5's item renderers ({@code IItemRenderer}) on Beta's item drawing. While 1.2.5 mods are
 * installed, Beta's dropped item, menu slot and held item drawing first ask here (the loader's
 * {@code ItemModelSites}); an item whose renderer takes that kind of drawing is drawn by it, with
 * the placement Forge gives each kind, under the item's own texture file, and Beta draws nothing
 * more of it.
 */
public final class ItemModels {
    private static final Map<Integer, IItemRenderer> RENDERERS = new HashMap<>();
    private static final BlockRenderer BLOCKS = new BlockRenderer();
    private static final Random SCATTER = new Random();

    private ItemModels() {
    }

    public static void register(int id, IItemRenderer renderer) {
        RENDERERS.put(id, renderer);
    }

    /** The renderer of the stack's item that takes this kind of drawing, else {@code null}. */
    public static IItemRenderer of(ItemStack stack, ItemRenderType type) {
        IItemRenderer renderer = stack == null ? null : RENDERERS.get(stack.id);
        return renderer != null && renderer.handleRenderType(stack, type) ? renderer : null;
    }

    /** A dropped item: turning and bobbing as Beta's, a block-like model at a block's scale with its copies. */
    public static boolean entity(ItemEntity entity, double x, double y, double z, float tickDelta) {
        ItemStack stack = entity.item;
        IItemRenderer renderer = of(stack, ItemRenderType.ENTITY);
        if (renderer == null) {
            return false;
        }
        Textures.bind(Textures.file(Textures.ITEMS, stack));
        float time = entity.age + tickDelta;
        float bob = (float) Math.sin(time / 10.0F + entity.bobOffset) * 0.1F + 0.1F;
        GL11.glPushMatrix();
        GL11.glTranslatef((float) x, (float) y + bob, (float) z);
        int rescale = GL12.GL_RESCALE_NORMAL;
        GL11.glEnable(rescale);
        if (renderer.shouldUseRenderHelper(ItemRenderType.ENTITY, stack, ItemRendererHelper.ENTITY_ROTATION)) {
            GL11.glRotatef((float) Math.toDegrees(time / 20.0F + entity.bobOffset), 0, 1, 0);
        }
        if (!renderer.shouldUseRenderHelper(ItemRenderType.ENTITY, stack, ItemRendererHelper.ENTITY_BOBBING)) {
            GL11.glTranslatef(0, -bob, 0);
        }
        boolean model = renderer.shouldUseRenderHelper(ItemRenderType.ENTITY, stack, ItemRendererHelper.BLOCK_3D);
        float scale = model && stack.id < Block.BY_ID.length && Block.BY_ID[stack.id] != null && Block.BY_ID[stack.id].isCube()
                ? 0.25F : 0.5F;
        GL11.glScalef(scale, scale, scale);
        int copies = !model ? 1 : stack.size > 20 ? 4 : stack.size > 5 ? 3 : stack.size > 1 ? 2 : 1;
        SCATTER.setSeed(187L);
        for (int copy = 0; copy < copies; copy++) {
            GL11.glPushMatrix();
            if (copy > 0) {
                GL11.glTranslatef(spread(scale), spread(scale), spread(scale));
            }
            renderer.renderItem(ItemRenderType.ENTITY, stack, BLOCKS, entity);
            GL11.glPopMatrix();
        }
        GL11.glDisable(rescale);
        GL11.glPopMatrix();
        return true;
    }

    private static float spread(float scale) {
        return (SCATTER.nextFloat() * 2 - 1) * 0.2F / scale;
    }

    /** A menu slot's item: as Beta turns a block in a slot, or flat at the slot without lighting. */
    public static boolean inventory(ItemStack stack, int x, int y) {
        IItemRenderer renderer = of(stack, ItemRenderType.INVENTORY);
        if (renderer == null) {
            return false;
        }
        Textures.bind(Textures.file(Textures.ITEMS, stack));
        GL11.glPushMatrix();
        if (renderer.shouldUseRenderHelper(ItemRenderType.INVENTORY, stack, ItemRendererHelper.INVENTORY_BLOCK)) {
            float left = x - 2;
            float top = y + 3;
            GL11.glTranslatef(left, top, -3);
            GL11.glScalef(10, 10, 10);
            GL11.glTranslatef(1, 0.5F, 1);
            GL11.glScalef(1, 1, -1);
            GL11.glRotatef(180 + 30, 1, 0, 0);
            GL11.glRotatef(45, 0, 1, 0);
            GL11.glColor4f(1, 1, 1, 1);
            GL11.glRotatef(-90, 0, 1, 0);
            renderer.renderItem(ItemRenderType.INVENTORY, stack, BLOCKS);
        } else {
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glTranslatef(x, y, 0); // on the slot, as Beta's own: 1.2.5 lifts its slots by 100 first, then takes 3
            renderer.renderItem(ItemRenderType.INVENTORY, stack, BLOCKS);
            GL11.glEnable(GL11.GL_LIGHTING);
        }
        GL11.glPopMatrix();
        return true;
    }

    /** The item in a mob's or the player's hand, placed by Beta's hand drawing; a block model centred. */
    public static boolean equipped(MobEntity holder, ItemStack stack) {
        IItemRenderer renderer = of(stack, ItemRenderType.EQUIPPED);
        if (renderer == null) {
            return false;
        }
        Textures.bind(Textures.file(Textures.ITEMS, stack));
        GL11.glPushMatrix();
        if (renderer.shouldUseRenderHelper(ItemRenderType.EQUIPPED, stack, ItemRendererHelper.EQUIPPED_BLOCK)) {
            float centre = -0.5F;
            GL11.glTranslatef(centre, centre, centre);
        }
        renderer.renderItem(ItemRenderType.EQUIPPED, stack, BLOCKS, holder);
        GL11.glPopMatrix();
        return true;
    }
}
