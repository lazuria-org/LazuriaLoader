package lazuli.loader.adapter.bridge125.api.era;

import lazuli.loader.adapter.bridge125.api.BaseMod;
import lazuli.loader.adapter.bridge125.api.ModLoader;
import lazuli.loader.adapter.bridge125.api.forge.IGuiHandler;
import lazuli.loader.adapter.bridge125.api.forge.MinecraftForge;
import net.minecraft.client.entity.mob.player.ClientPlayerEntity;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.world.World;

/** Forge 1.2.5's GUI members of game classes. */
public final class Guis {
    private Guis() {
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
