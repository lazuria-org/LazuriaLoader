package lazuli.loader.adapter.bridge125.api.era;

import lazuli.loader.adapter.bridge125.api.BaseMod;
import lazuli.loader.adapter.bridge125.api.ModLoader;
import lazuli.loader.adapter.bridge125.api.forge.IGuiHandler;
import lazuli.loader.adapter.bridge125.api.forge.MinecraftForge;
import net.minecraft.client.entity.mob.player.ClientPlayerEntity;
import net.minecraft.client.gui.GuiElement;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.world.World;

/** Forge 1.2.5's GUI members of game classes. */
public final class Guis {
    /** Beta's GUI drawing, whose {@code fill} is an instance method where 1.2.5's is static. */
    private static final Painter PAINTER = new Painter();

    private Guis() {
    }

    /** 1.2.5's static {@code Gui.drawRect}: Beta's {@code fill}, which draws the same rectangle. */
    public static void fill(int x1, int y1, int x2, int y2, int color) {
        PAINTER.paint(x1, y1, x2, y2, color);
    }

    private static final class Painter extends GuiElement {
        void paint(int x1, int y1, int x2, int y2, int color) {
            fill(x1, y1, x2, y2, color);
        }
    }

    /**
     * Forge's {@code EntityPlayer.openGui} on the client: the mod's {@link IGuiHandler} builds the
     * screen for the client's own player, and the client shows it.
     */
    public static void openGui(PlayerEntity player, BaseMod mod, int id, World world, int x, int y, int z) {
        IGuiHandler handler = player instanceof ClientPlayerEntity ? MinecraftForge.getGuiHandler(mod) : null;
        Object screen = handler == null ? null : handler.getGuiElement(id, player, world, x, y, z);
        if (screen != null) {
            ModLoader.getMinecraftInstance().openScreen((Screen) screen);
        }
    }
}
