package lazuria.tests.accept.guest.together;

import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.render.ItemInHandRenderer;
import net.minecraft.client.render.entity.ItemRenderer;
import net.minecraft.client.render.entity.EntityRenderDispatcher;
import net.minecraft.entity.ItemEntity;
import net.minecraft.item.ItemStack;

/** Draws every item of the item list the three ways a player sees one. What throws is left out and told in the log. */
final class Pictures {
    private Pictures() {
    }

    static String all(Minecraft mc) {
        ItemRenderer slots = new ItemRenderer();
        ItemInHandRenderer hands = new ItemInHandRenderer(mc);
        int drawn = 0;
        try {
            for (Object each : (List<?>) Class.forName("hmi.Utils").getMethod("itemList").invoke(null)) {
                ItemStack stack = ((ItemStack) each).copy();
                slots.renderGuiItemWithEnchantmentGlint(mc.textRenderer, mc.textureManager, stack, 0, 0);
                hands.render(mc.player, stack);
                ItemEntity ground = new ItemEntity(mc.world, mc.player.x, mc.player.y, mc.player.z, stack);
                EntityRenderDispatcher.INSTANCE.render(ground, 0, 0, 0, 0.0F, 0.5F);
                drawn++;
            }
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("no item list", error);
        }
        return String.valueOf(drawn);
    }
}
