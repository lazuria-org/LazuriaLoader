package lazuria.multiplayer.game.menus;

import lazuria.multiplayer.game.guest.GuestPlayer;
import lazuria.multiplayer.rules.UseRange;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.world.World;

/**
 * The machine a guest's open menu belongs to, looked at by the host itself (rule {@code menus.block-gone}). In single
 * player nobody digs a machine out under its own screen, so many 1.2.5 menus always answer that they may stay
 * (Railcraft's rolling machine, nine of ThaumCraft's machines): on a host another guest digs it out, its items drop,
 * and the menu went on giving what was in it. A mod's menu closes once its block's block entity is another or none, and once
 * the guest is no longer near enough to use the block (rule {@code menus.used-near}): in single player nobody walks off
 * with a screen open, so those same menus never ask, and a guest's client may walk with one.
 */
public final class MenuBlock {
    private final World world;
    private final int[] at;
    private final BlockEntity entity;

    private MenuBlock(World world, int[] at, BlockEntity entity) {
        this.world = world;
        this.at = at;
        this.entity = entity;
    }

    /** The one the guest's action uses, or null when it used no block with a block entity. */
    static MenuBlock of(GuestPlayer p) {
        int[] at = p.guest.menuBlock;
        BlockEntity entity = at == null ? null : p.world.getBlockEntity(at[1], at[2], at[3]);
        return entity == null || p.menu.getClass().getName().startsWith("net.minecraft.") ? null
                : new MenuBlock(p.world, at, entity);
    }

    /** Whether the guest's open menu is a mod's whose machine is gone. */
    public static boolean machineGone(GuestPlayer p) {
        MenuBlock block = p.menu == p.playerMenu ? null : p.guest.menuMachine;
        return block != null && (left(p, block.world, block.at) || block.world.getBlockEntity(block.at[1], block.at[2], block.at[3]) != block.entity);
    }

    /** Whether the guest is in another world than the block its use named, or too far from it to use it. */
    static boolean left(GuestPlayer p, World world, int[] use) {
        return p.world != world || !UseRange.usable(p.x, p.y, p.z, use[1], use[2], use[3]);
    }
}
