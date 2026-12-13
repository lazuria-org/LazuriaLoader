package lazuli.loader.adapter.bridge125.api.forge;

import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.world.World;

/** Builds a mod's screen (client) or menu (server) for {@code openGui}. */
public interface IGuiHandler {
    Object getGuiElement(int id, PlayerEntity player, World world, int x, int y, int z);
}
