package lazuria.multiplayer.game.menus;

import lazuria.multiplayer.game.guest.GuestPlayer;
import lazuria.multiplayer.game.guest.Use;
import lazuria.multiplayer.game.modcode.SideSplit;
import lazuria.multiplayer.rules.UseRange;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.inventory.menu.InventoryMenu;
import net.minecraft.world.World;

/**
 * The machine a guest's open menu belongs to, looked at by the host itself (rule {@code menus.block-gone}). In single
 * player nobody digs a machine out under its own screen, so many 1.2.5 menus always answer that they may stay
 * (Railcraft's rolling machine, nine of ThaumCraft's machines): on a host another guest digs it out, its items drop,
 * and the menu went on giving what was in it. A mod's menu closes once its block's block entity is another or none, whether
 * the menu's class is the mod's own or the game's chest menu over a mod's machine (MineFactory's planter), and once
 * the guest is no longer near enough to use the block (rule {@code menus.used-near}): in single player nobody walks off
 * with a screen open, so those same menus never ask, and a guest's client may walk with one.
 */
public final class MenuBlock {
    private final World world;
    final int[] at;
    private final BlockEntity entity;

    private MenuBlock(World world, int[] at, BlockEntity entity) {
        this.world = world;
        this.at = at;
        this.entity = entity;
    }

    /** Buttons can lead to a second screen. An item or a vehicle has no fixed place. */
    static MenuBlock of(GuestPlayer p) {
        int[] use = p.guest.lastUse;
        if (use[0] == Use.NONE_KIND) {
            return p.guest.screenBlock;
        }
        return use[0] == Use.BLOCK ? new MenuBlock(p.world, use, p.world.getBlockEntity(use[1], use[2], use[3])) : null;
    }

    /** The machine of a menu of that class: a game's own menu over a game's block looks after itself. */
    static MenuBlock machine(InventoryMenu opened, MenuBlock origin) {
        boolean modded = !opened.getClass().getName().startsWith("net.minecraft.")
                || origin != null && origin.entity != null && SideSplit.modClass(origin.entity.getClass());
        return modded ? origin : null;
    }

    /** Whether the guest's open menu is a mod's whose machine is gone. */
    public static boolean machineGone(GuestPlayer p) {
        MenuBlock block = p.menu == p.playerMenu ? null : p.guest.menuMachine;
        return block != null && block.outOfReachOrReplaced(p);
    }

    static boolean screenGone(GuestPlayer p) {
        MenuBlock screen = p.guest.screenBlock;
        return machineGone(p) || screen != null && (screen != p.guest.menuMachine || p.menu == p.playerMenu)
                && screen.outOfReachOrReplaced(p);
    }

    /** Even a block with no machine of its own can open a menu. */
    private boolean outOfReachOrReplaced(GuestPlayer p) {
        return p.world != world || !UseRange.usable(p.x, p.y, p.z, at[1], at[2], at[3])
                || entity != null && world.getBlockEntity(at[1], at[2], at[3]) != entity;
    }
}
