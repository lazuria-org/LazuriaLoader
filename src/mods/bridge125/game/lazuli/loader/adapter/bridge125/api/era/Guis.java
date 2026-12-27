package lazuli.loader.adapter.bridge125.api.era;

import lazuli.loader.adapter.bridge125.api.BaseMod;
import lazuli.loader.adapter.bridge125.api.ModLoader;
import lazuli.loader.adapter.bridge125.api.forge.IGuiHandler;
import lazuli.loader.adapter.bridge125.api.forge.MinecraftForge;
import net.minecraft.client.entity.mob.player.ClientPlayerEntity;
import net.minecraft.client.gui.GuiElement;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.inventory.menu.InventoryMenu;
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
        synchronized (OPENED) {
            OPENED.put(player, new Object[] {mod.getClass().getName(), id, x, y, z});
        }
        IGuiHandler handler = player instanceof ClientPlayerEntity ? MinecraftForge.getGuiHandler(mod) : null;
        Object screen = handler == null ? null : handler.getGuiElement(id, player, world, x, y, z);
        if (screen != null) {
            ModLoader.getMinecraftInstance().openScreen((Screen) screen);
        }
    }

    /**
     * The menu a 1.2.5 menu screen's {@code super(menu)} hands Beta's screen: its own, else an empty stand-in. A
     * 1.2.5 screen may build its menu after its super constructor and set it then (Logistics Pipes' supplier pipe
     * screen passes null), which neither game reads before; another ecosystem's code at the screen's constructor
     * (Tameranian's Backpacks reads the menu's slots there) finds a menu with no slots instead of null.
     * It stays open, as 1.2.5's player keeps a null menu: the host closed Extra Bees' databank on the tick after.
     */
    public static InventoryMenu standIn(InventoryMenu menu) {
        return menu != null ? menu : new InventoryMenu() {
            @Override
            public boolean isValid(PlayerEntity player) {
                return true;
            }
        };
    }

    /** The last Forge menu opened for each player: {mod class, id, x, y, z}. */
    private static final java.util.Map<Object, Object[]> OPENED = new java.util.WeakHashMap<>();

    /**
     * The Forge menu last opened for a player, taken once: a Lazuli host reads it for a guest's menu and names it to
     * the guest's client, as 1.2.5's server names the mod, menu id and place in its open message.
     */
    public static Object[] opened(Object player) {
        synchronized (OPENED) {
            return OPENED.remove(player);
        }
    }

    /**
     * 1.2.5's client on the server's open message: the named mod's handler builds the screen for this client's
     * player at that place, and the client shows it. The server checked the block (a multiblock's master, which only
     * the server knows); the client does not ask its block again. False when no such mod or screen.
     * So is a screen the mod fails to build: the host's open can come before the block's chunk, and Tube Stuff's buffer
     * with no block entity stopped the guest's game. The guest then answers as to any menu it does not have.
     */
    public static boolean openNamed(String modClass, int id, int x, int y, int z) {
        net.minecraft.client.Minecraft mc = ModLoader.getMinecraftInstance();
        for (BaseMod mod : lazuli.loader.adapter.bridge125.api.Mods.loadedMods()) {
            IGuiHandler handler = mod.getClass().getName().equals(modClass) ? MinecraftForge.getGuiHandler(mod) : null;
            Object screen = handler == null ? null : screen(handler, id, mc, x, y, z);
            if (screen != null) {
                mc.openScreen((Screen) screen);
                return true;
            }
        }
        return false;
    }

    private static Object screen(IGuiHandler handler, int id, net.minecraft.client.Minecraft mc, int x, int y, int z) {
        try {
            return handler.getGuiElement(id, mc.player, mc.world, x, y, z);
        } catch (RuntimeException error) {
            ModLoader.getLogger().warning("1.2.5 bridge: " + handler.getClass().getName() + " built no screen " + id
                    + " at " + x + " " + y + " " + z + " (block " + mc.world.getBlock(x, y, z) + "): " + error);
            return null;
        }
    }
}
