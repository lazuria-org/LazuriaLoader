package lazuli.loader.adapter.bridge125.api;

/**
 * The 1.2.5 ModLoader {@code BaseMod}, relocated: a 1.2.5 mod's main class extends it once the
 * bridge has translated the archive. It carries the part of the 1.2.5 API the bridge runs: the mod
 * is constructed, then {@link #load()}, then {@link #modsLoaded()} after every mod has loaded, as
 * ModLoader 1.2.5 does. A mod that overrides a callback the bridge does not call yet is refused
 * before it loads. Like Forge 1.2.5's, it is Forge ModLoader's {@code BaseMod} too.
 */
public abstract class BaseMod implements lazuli.loader.adapter.bridge125.api.fml.common.modloader.BaseMod {
    @Override
    public abstract String getVersion();

    public abstract void load();

    public void modsLoaded() {
    }

    public String getName() {
        return getClass().getName();
    }

    public String getPriorities() {
        return "";
    }

    /** Called each game tick with a world while {@code setInGameHook} holds; {@code false} ends the hook. */
    public boolean onTickInGame(float partialTick, net.minecraft.client.Minecraft game) {
        return false;
    }

    /** Called each game tick while a screen is open and {@code setInGUIHook} holds; {@code false} ends the hook. */
    public boolean onTickInGUI(float partialTick, net.minecraft.client.Minecraft game,
            net.minecraft.client.gui.screen.Screen screen) {
        return false;
    }

    /** Told when this client joined a Lazuli host's world ({@link Channels}); single player connects nowhere. */
    public void serverConnect(net.minecraft.client.network.handler.ClientNetworkHandler handler) {
    }

    /** Told when this client left its Lazuli host's world. */
    public void serverDisconnect() {
    }

    /**
     * Asked once after the mods' {@code modsLoaded}, as the game's textures load, to add its animated textures
     * ({@code ModLoader.addAnimation}). ModLoader asks again when the texture pack changes; Beta's texture pack
     * screen does not ask the mods.
     */
    public void registerAnimation(net.minecraft.client.Minecraft game) {
    }

    /** Told of a key the mod bound with {@code ModLoader.registerKey} going down, or held when it repeats. */
    public void keyboardEvent(net.minecraft.client.options.KeyBinding binding) {
    }

    /**
     * Asked by a dispenser about to throw the stack from {@code x, y, z} toward {@code xVel, zVel}: true
     * when the mod threw it itself, so the dispenser throws nothing ({@code api/era/ForgeEvents.dispense}).
     */
    public boolean dispenseEntity(net.minecraft.world.World world, double x, double y, double z, int xVel, int zVel,
            net.minecraft.item.ItemStack stack) {
        return false;
    }

    /** The burn time of an item the furnace does not burn itself, or 0. */
    public int addFuel(int id, int damage) {
        return 0;
    }

    public void takenFromFurnace(net.minecraft.entity.mob.player.PlayerEntity player,
            net.minecraft.item.ItemStack stack) {
    }

    /** Adds the mod's features to a chunk of the overworld, at block {@code x z}, once its terrain is populated. */
    public void generateSurface(net.minecraft.world.World world, java.util.Random random, int x, int z) {
    }

    /** Adds the mod's features to a chunk of the nether, at block {@code x z}. */
    public void generateNether(net.minecraft.world.World world, java.util.Random random, int x, int z) {
    }

    /** Told of each item a player picked up off the ground, with its stack, as ModLoader 1.2.5 tells it. */
    public void onItemPickup(net.minecraft.entity.mob.player.PlayerEntity player, net.minecraft.item.ItemStack stack) {
    }

    /** Told of each stack taken from a crafting grid: Beta's crafting slot and {@code ModLoader.takenFromCrafting}. */
    public void takenFromCrafting(net.minecraft.entity.mob.player.PlayerEntity player,
            net.minecraft.item.ItemStack stack, net.minecraft.inventory.Inventory grid) {
    }

    /** Puts the mod's entity renderers into the map, by entity class, once before {@link #modsLoaded()}. */
    public void addRenderer(java.util.Map<Class<? extends net.minecraft.entity.Entity>,
            net.minecraft.client.render.entity.EntityRenderer> renderers) {
    }

    /** Draws a block of a render type this mod took; whether anything was drawn. */
    public boolean renderWorldBlock(net.minecraft.client.render.block.BlockRenderer renderer,
            net.minecraft.world.WorldView world, int x, int y, int z, net.minecraft.block.Block block, int type) {
        return false;
    }

    /** Draws an item of a block whose render type this mod took. */
    public void renderInvBlock(net.minecraft.client.render.block.BlockRenderer renderer,
            net.minecraft.block.Block block, int metadata, int type) {
    }

    @Override
    public String toString() {
        return getName() + " " + getVersion();
    }
}
