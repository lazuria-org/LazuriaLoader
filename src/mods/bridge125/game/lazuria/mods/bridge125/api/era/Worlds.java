package lazuria.mods.bridge125.api.era;

import java.util.Map;
import java.util.WeakHashMap;
import lazuria.hooks.b173.Access;
import net.minecraft.client.world.color.FoliageColors;
import net.minecraft.item.BlockItem;
import net.minecraft.world.HitResult;
import net.minecraft.world.World;
import net.minecraft.world.WorldView;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.biome.source.BiomeSource;
import net.minecraft.world.storage.WorldStorage;

/**
 * 1.2.5 and Forge members of the world and its parts that Beta keeps under another shape: a
 * world's save storage, a block item's block, the biome at a place, and Forge's sub-hit of a hit
 * result (the part of a block a ray met, which a mod's {@code collisionRayTrace} sets and its own
 * code reads).
 */
public final class Worlds {
    /** Forge's {@code MovingObjectPosition.subHit}, -1 until a mod sets it, kept per hit result. */
    private static final Map<HitResult, Integer> SUB_HITS = new WeakHashMap<>();

    private Worlds() {
    }

    /**
     * 1.2.5's {@code world instanceof WorldClient}, a mod's test of a network client's world: Beta's
     * multiplayer world while it is one. A joined guest's replay of the action that opened a host's menu
     * turns that off, so the mod opens its screen as in single player (host-contract.md, "Menus").
     */
    public static boolean networkCopy(Object world) {
        return world instanceof net.minecraft.client.world.MultiplayerWorld && ((World) world).isMultiplayer;
    }

    /** 1.2.5's {@code World.getSaveHandler()}: Beta's world storage. */
    public static WorldStorage storage(World world) {
        return (WorldStorage) Access.world_storage(world);
    }

    /** 1.2.5's {@code ISaveHandler.getSaveDirectoryName()}: the world's folder name, else empty (a guest's world). */
    public static String storageName(WorldStorage storage) {
        return storage instanceof net.minecraft.world.storage.AlphaWorldStorage
                ? ((net.minecraft.world.storage.AlphaWorldStorage) storage).getDirectory().getName() : "";
    }

    /** 1.2.5's {@code ItemBlock.getBlockID()}: the block the item places. */
    public static int block(BlockItem item) {
        return (Integer) Access.block_item_block(item);
    }

    public static int blockSuper(BlockItem item) {
        return block(item);
    }

    public static synchronized int subHit(HitResult hit) {
        Integer value = SUB_HITS.get(hit);
        return value == null ? -1 : value;
    }

    public static synchronized void subHit(HitResult hit, int value) {
        SUB_HITS.put(hit, value);
    }

    /**
     * 1.2.5's {@code getBiomeGenForCoords(x, z)}: Beta's biome there. Beta colours foliage by the
     * temperature and rainfall of the place, not by the biome, so the place's are kept for
     * {@link #foliageColor(Biome)}, which 1.2.5's vines ask right after.
     */
    public static Biome biome(WorldView view, int x, int z) {
        java.lang.reflect.Method own = BIOME.of(view); // a mod's own view of the world (RedPower's moving frames)
        if (own != null) {
            return (Biome) Overrides.call(own, view, x, z);
        }
        BiomeSource source = view.getBiomeSource();
        Biome biome = source.getBiomes(x, z, 1, 1)[0];
        PLACE.set(new Object[] {biome, source.temperatures[0], source.downfalls[0]});
        return biome;
    }

    /**
     * 1.2.5's {@code BiomeGenBase.getBiomeFoliageColor()}: Beta's foliage colour at the place the
     * biome was last looked up at ({@link #biome}), as Beta's leaves take it; Beta's default
     * foliage colour for a biome not looked up by place.
     */
    public static int foliageColor(Biome biome) {
        Object[] place = PLACE.get();
        return place != null && place[0] == biome ? FoliageColors.get((Double) place[1], (Double) place[2])
                : FoliageColors.getDefaultColor();
    }

    private static final ThreadLocal<Object[]> PLACE = new ThreadLocal<>();

    /** The temperature and downfall of the place the biome was last looked up at ({@link #biome}), else null. */
    static double[] placeOf(Biome biome) {
        Object[] place = PLACE.get();
        return place != null && place[0] == biome ? new double[] {(Double) place[1], (Double) place[2]} : null;
    }

    /**
     * 1.2.5's {@code WorldGenerator.setBlockAndMetadata(world, x, y, z, id[, metadata])} of a feature built without
     * block updates, as a mod's feature is: Beta's quiet placement, as Beta's own features place their blocks.
     */
    public static void featureBlock(net.minecraft.world.gen.feature.Feature feature, World world, int x, int y, int z,
            int id) {
        world.setBlockQuietly(x, y, z, id);
    }

    public static void featureBlock(net.minecraft.world.gen.feature.Feature feature, World world, int x, int y, int z,
            int id, int metadata) {
        world.setBlockWithMetadataQuietly(x, y, z, id, metadata);
    }

    /**
     * 1.2.5's {@code World.playAuxSFX(event, x, y, z, number)}: a broken block's number (2001) holds the id in 12
     * bits, then the metadata; Beta's holds the id in 8.
     */
    public static void shownEvent(World world, int event, int x, int y, int z, int number) {
        world.doEvent(event, x, y, z, event == 2001 ? lazuria.mods.wideids.WideNumbers.broken(number & 4095, number >> 12 & 15)
                : number);
    }

    /** 1.2.5's {@code Minecraft.getVersion()}: the version the bridge stands in for. */
    public static String version() {
        return "1.2.5";
    }

    /**
     * A 1.2.5 tree feature's {@code (updates)}: whether its blocks tell their neighbours. Beta's tree features
     * have one way, that of world generation and of Beta's own saplings: the tree grows with no block update.
     */
    public static void treeUpdates(boolean updates) {
    }

    /** 1.2.5's {@code IBlockAccess.getBiomeGenForCoords(x, z)} as a mod's own block access answers it. */
    private static final Overrides BIOME = new Overrides("m_25174963", int.class, int.class);

    /** A vector's coordinates rounded down, for 1.2.5's {@code ChunkPosition(vec)} (the loader's {@code Ctors}). */
    public static int floorX(net.minecraft.util.math.Vec3d vector) {
        return net.minecraft.util.math.MathHelper.floor(vector.x);
    }

    public static int floorY(net.minecraft.util.math.Vec3d vector) {
        return net.minecraft.util.math.MathHelper.floor(vector.y);
    }

    public static int floorZ(net.minecraft.util.math.Vec3d vector) {
        return net.minecraft.util.math.MathHelper.floor(vector.z);
    }

    /** 1.2.5's {@code ChunkCoordIntPair.getCenterXPos()}: the block x at the chunk's middle. */
    /** 1.2.5's {@code Minecraft.mcDataDir}: the game's folder, private on Beta. */
    public static java.io.File gameDir(net.minecraft.client.Minecraft game) {
        return (java.io.File) lazuria.hooks.b173.Access.game_dir(game);
    }

    /**
     * 1.2.5's static {@code Minecraft.getMinecraftDir()}: the game's folder, for a class the bridge moved under
     * {@code era125/} too. A 1.2.5 build of a classic mod, whose files would be its namesake's, never runs beside
     * it (rule {@code mods.same-mod}); a moved mod reads the game's {@code mods/} and keeps its files beside the
     * other mods' (Forestry finds Extra Bees by scanning {@code mods/}).
     */
    public static java.io.File runDirectory() {
        return gameDir(lazuria.mods.bridge125.api.ModLoader.getMinecraftInstance());
    }

    /**
     * The game's folder for a 1.2.5 copy of a mod another ecosystem has too: {@code era125/} in it, where the copy
     * keeps its files as if it were alone (rule {@code mods.copy-files}; the adapter's {@code OwnFolders} sends the
     * copy's {@link #runDirectory} and {@link #gameDir} here). Both BuildCraft builds keep
     * {@code buildcraft/config/buildcraft.cfg}; read by the 1.2.5 build, the classic one's oil stopped its start.
     */
    public static java.io.File ownDirectory() {
        return own(runDirectory());
    }

    /** {@link #ownDirectory}, for a copy's read of {@code Minecraft.mcDataDir}. */
    public static java.io.File ownGameDir(net.minecraft.client.Minecraft game) {
        return own(gameDir(game));
    }

    private static java.io.File own(java.io.File game) {
        java.io.File own = new java.io.File(game, "era125");
        own.mkdirs();
        return own;
    }

    public static int centerX(net.minecraft.util.math.ChunkPos chunk) {
        return (chunk.x << 4) + 8;
    }

    public static int centerZ(net.minecraft.util.math.ChunkPos chunk) {
        return (chunk.z << 4) + 8;
    }

    /** 1.2.5's {@code WorldProvider.getAverageGroundLevel()}: 64, as 1.2.5 answers for a world that is not flat. */
    public static int groundLevel(net.minecraft.world.dimension.Dimension dimension) {
        return 64;
    }

    public static int groundLevelSuper(net.minecraft.world.dimension.Dimension dimension) {
        return 64;
    }

    /**
     * Forge's {@code WorldProvider.getSaveFolder()}: none for the overworld, else {@code DIM<id>},
     * the folder Beta keeps the nether in ({@code DIM-1}).
     */
    public static String saveFolder(net.minecraft.world.dimension.Dimension dimension) {
        return dimension.id == 0 ? null : "DIM" + dimension.id;
    }

    public static String saveFolderSuper(net.minecraft.world.dimension.Dimension dimension) {
        return saveFolder(dimension);
    }
}
