package lazuria.mods.bridge125.api;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lazuria.hooks.b173.Access;
import lazuria.mods.bridge125.api.fml.common.FMLCommonHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.TickTimer;
import net.minecraft.client.render.entity.EntityRenderDispatcher;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.item.ItemStack;

/**
 * The {@code BaseMod} callbacks the game's hook sites reach, called on the loaded mods in load order
 * as ModLoader 1.2.5 under Forge calls them. The adapter wires each to its site.
 */
public final class Callbacks {
    /**
     * Mods whose in-game hook is on, each with whether it ticks by the clock (once per game tick) or once per frame,
     * as ModLoader's {@code useClock} chooses.
     */
    static final Map<BaseMod, Boolean> IN_GAME = new LinkedHashMap<>();
    /** Mods whose screen hook is on, ticked while a screen is open, by the clock or per frame. */
    static final Map<BaseMod, Boolean> IN_GUI = new LinkedHashMap<>();

    private Callbacks() {
    }

    /** {@code ModLoader.setInGameHook}. */
    static synchronized void inGame(BaseMod mod, boolean enable, boolean useClock) {
        if (enable) {
            IN_GAME.put(mod, useClock);
        } else {
            IN_GAME.remove(mod);
        }
    }

    /** {@code ModLoader.setInGUIHook}. */
    static synchronized void inGui(BaseMod mod, boolean enable, boolean useClock) {
        if (enable) {
            IN_GUI.put(mod, useClock);
        } else {
            IN_GUI.remove(mod);
        }
    }

    /**
     * After the mods' {@code modsLoaded}: their blocks' and items' own texture files are loaded, and each mod's
     * {@code registerAnimation} adds its animated textures.
     */
    public static void textures() {
        SheetHook.add();
        Minecraft game = ModLoader.getMinecraftInstance();
        if (game != null) {
            lazuria.mods.bridge125.api.era.Textures.preload();
            for (BaseMod mod : Mods.LOADED) {
                mod.registerAnimation(game);
            }
        }
    }

    /**
     * {@code client.tick}: while a world is open, FML's tick handlers end, then the mods' bound keys
     * ({@link ModLoader#registerKey}). The hooks that tick by the clock ({@link #hooks}) follow at the end of the next
     * drawn frame, where FML runs them once a tick passed; those of a tick no frame followed run here (a host draws none).
     */
    public static void tick(Object client) {
        Minecraft game = (Minecraft) client;
        clock(game, ((TickTimer) Access.minecraft_timer(game)).partialTick);
        if (game.world != null) {
            lazuria.mods.bridge125.api.era.Players.finishUses();
            BetaContent.takeAway(game.world);
            FMLCommonHandler.instance().gameTick(false, game.screen, game.world, game.paused);
            Keys.tick(game);
        }
        ticked = true;
    }

    /** The head of the game's tick ({@code TickSite}): with a world open, FML's tick handlers start. */
    public static void tickStart(Object client) {
        Minecraft game = (Minecraft) client;
        if (game.world != null) {
            FMLCommonHandler.instance().gameTick(true, game.screen, game.world, game.paused);
        }
    }

    /** A host's world of another dimension starts or ends its tick, which FML tells the handlers of each world. */
    public static void worldTick(Object world, Object start) {
        FMLCommonHandler.instance().worldTick((Boolean) start, world);
    }

    /** The start of a drawn frame: FML's handlers of {@code RENDER} and {@code GUI} start. */
    public static void frameStart(float partialTick) {
        Minecraft game = ModLoader.getMinecraftInstance();
        if (game != null) {
            FMLCommonHandler.instance().frame(true, partialTick, game.screen);
        }
    }

    /** A game tick passed since the clock's hooks last ran. */
    private static boolean ticked;

    private static void clock(Minecraft game, float partialTick) {
        if (ticked) {
            ticked = false;
            hooks(game, partialTick, true);
        }
    }

    /**
     * The end of a drawn frame (the bridge's patch of {@code GameRenderer.render}): the clock's hooks when a tick
     * passed, then the per-frame hooks and FML's handlers of {@code RENDER} and {@code GUI}, which end.
     */
    public static void frame(float partialTick) {
        Minecraft game = ModLoader.getMinecraftInstance();
        if (game != null) {
            clock(game, partialTick);
            hooks(game, partialTick, false);
            FMLCommonHandler.instance().frame(false, partialTick, game.screen);
        }
    }

    /**
     * While a world is open each in-game hooked mod's {@code onTickInGame}, then while a screen is open, with a world
     * or not, each screen hooked mod's {@code onTickInGUI}, as ModLoader 1.2.5 orders them; a false answer ends the
     * hook.
     */
    private static void hooks(Minecraft game, float partialTick, boolean clock) {
        // Beta still ticks the screen during a pause, but no world time passed for a clock hook.
        if (game.world != null && (!clock || !game.paused)) {
            for (BaseMod mod : hooked(IN_GAME, clock)) {
                if (!mod.onTickInGame(partialTick, game)) {
                    inGame(mod, false, clock);
                }
            }
        }
        if (game.screen != null) {
            for (BaseMod mod : hooked(IN_GUI, clock)) {
                if (!mod.onTickInGUI(partialTick, game, game.screen)) {
                    inGui(mod, false, clock);
                }
            }
        }
    }

    private static synchronized List<BaseMod> hooked(Map<BaseMod, Boolean> hooks, boolean clock) {
        List<BaseMod> out = new ArrayList<>();
        for (Map.Entry<BaseMod, Boolean> hook : hooks.entrySet()) {
            if (hook.getValue() == clock) {
                out.add(hook.getKey());
            }
        }
        return out;
    }

    /**
     * {@code item.fuel}: for an item the furnace does not burn, the first Forge fuel handler's burn time
     * above 0, else the mods' largest {@code addFuel} ({@link Mods#fuel}), as Forge's furnace asks them.
     */
    public static Integer fuel(Object item, int burnTime) {
        ItemStack stack = (ItemStack) item;
        if (burnTime != 0 || stack == null) {
            return null;
        }
        int handled = lazuria.mods.bridge125.api.forge.ForgeHooks.fuelHandlersBurnTime(stack);
        if (handled > 0) {
            return handled;
        }
        int time = Mods.fuel(stack.id, stack.getDamage());
        return time != 0 ? (Integer) time : null;
    }

    /**
     * Each mod's {@code addRenderer} fills one map; its renderers join the game's entity renderers,
     * each told of the dispatcher, as ModLoader 1.2.5 does.
     */
    @SuppressWarnings("unchecked")
    static void renderers() {
        java.util.Map<Class<? extends net.minecraft.entity.Entity>, EntityRenderer> added = new java.util.HashMap<>();
        for (BaseMod mod : Mods.LOADED) {
            mod.addRenderer(added);
        }
        EntityRenderDispatcher dispatcher = EntityRenderDispatcher.INSTANCE;
        java.util.Map<Class<?>, EntityRenderer> table = (java.util.Map<Class<?>, EntityRenderer>) Access
                .entity_renderers(dispatcher);
        for (java.util.Map.Entry<Class<? extends net.minecraft.entity.Entity>, EntityRenderer> e : added.entrySet()) {
            table.put(e.getKey(), e.getValue());
            e.getValue().init(dispatcher);
        }
    }

    /**
     * {@code item.crafted}: each mod's {@code takenFromCrafting}, then Forge's crafting handlers, with
     * the grid of the open menu's crafting result slot, as Forge 1.2.5's crafting slot tells them its own
     * grid: a crafting table's, the player's inventory's, or a mod menu's (Railcraft's work cart).
     */
    public static void crafted(Object player, Object stack) {
        PlayerEntity crafter = (PlayerEntity) player;
        net.minecraft.inventory.Inventory grid = grid(crafter.menu);
        ModLoader.takenFromCrafting(crafter, (ItemStack) stack, grid);
        lazuria.mods.bridge125.api.forge.ForgeHooks.onTakenFromCrafting(crafter, (ItemStack) stack, grid);
    }

    /** The grid of the menu's crafting result slot (Beta keeps it private to the slot), or null when it has none. */
    static net.minecraft.inventory.Inventory grid(net.minecraft.inventory.menu.InventoryMenu menu) {
        for (Object slot : menu.slots) {
            if (slot instanceof net.minecraft.inventory.slot.CraftingResultSlot) {
                for (java.lang.reflect.Field field : net.minecraft.inventory.slot.CraftingResultSlot.class
                        .getDeclaredFields()) {
                    if (field.getType() == net.minecraft.inventory.Inventory.class) {
                        try {
                            field.setAccessible(true);
                            return (net.minecraft.inventory.Inventory) field.get(slot);
                        } catch (IllegalAccessException error) {
                            throw new IllegalStateException(error);
                        }
                    }
                }
            }
        }
        return null;
    }

    /**
     * {@code worldgen.local-populate}: once Beta populated chunk {@code chunkX chunkZ}, each mod's
     * {@code generateSurface} in the overworld or {@code generateNether} in the nether, at the chunk's
     * first block, with one random of the world seed and the chunk shared in load order.
     */
    public static void populate(Object world, Object generator, int chunkX, int chunkZ) {
        net.minecraft.world.World at = (net.minecraft.world.World) world;
        java.util.Random random = new java.util.Random(at.getSeed());
        long xSeed = random.nextLong() / 2L * 2L + 1L;
        long zSeed = random.nextLong() / 2L * 2L + 1L;
        random.setSeed((long) chunkX * xSeed + (long) chunkZ * zSeed ^ at.getSeed());
        for (BaseMod mod : Mods.LOADED) {
            if (at.dimension.id == -1) {
                mod.generateNether(at, random, chunkX << 4, chunkZ << 4);
            } else if (at.dimension.id == 0) {
                mod.generateSurface(at, random, chunkX << 4, chunkZ << 4);
            }
        }
        lazuria.mods.bridge125.api.fml.common.FMLCommonHandler.instance().generateWorld(at, at.getSeed(),
                chunkX, chunkZ, generator, at.chunkSource);
    }

    /** A player picked an item up ({@code ForgeEvents.pickedUp}): each mod's {@code onItemPickup}. */
    public static void pickedUp(PlayerEntity player, ItemStack stack) {
        for (BaseMod mod : Mods.LOADED) {
            mod.onItemPickup(player, stack);
        }
    }

    /** {@code item.smelted}: each mod's {@code takenFromFurnace}. */
    public static void smelted(Object player, Object stack) {
        for (BaseMod mod : Mods.LOADED) {
            mod.takenFromFurnace((PlayerEntity) player, (ItemStack) stack);
        }
    }
}
