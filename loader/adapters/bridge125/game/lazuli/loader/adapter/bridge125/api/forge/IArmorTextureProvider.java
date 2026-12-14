package lazuli.loader.adapter.bridge125.api.forge;

import net.minecraft.item.ItemStack;

/**
 * Forge 1.2.5's armor drawn from its own texture file: a player wearing such a piece is drawn with the file
 * it answers instead of {@code /armor/<name>_<layer>.png} ({@code api/era/Armors.texture}).
 */
public interface IArmorTextureProvider {
    String getArmorTextureFile(ItemStack stack);
}
