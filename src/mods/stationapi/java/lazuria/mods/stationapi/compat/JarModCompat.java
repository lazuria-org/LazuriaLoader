package lazuria.mods.stationapi.compat;

import java.util.Set;
import java.util.TreeSet;
import lazuria.api.AdapterContext;
import lazuria.api.Archive;
import lazuria.api.ClassTransform;
import lazuria.api.Diagnostics;
import lazuria.api.Mappings;
import lazuria.api.Severity;
import lazuria.mods.stationapi.compat.blocks.ChunkReads;
import lazuria.mods.stationapi.compat.blocks.ChunkWrites;
import lazuria.mods.stationapi.compat.blocks.ClassicAir;
import lazuria.mods.stationapi.compat.blocks.ClassicDepth;
import lazuria.mods.stationapi.compat.blocks.ForgeMining;
import lazuria.mods.stationapi.compat.blocks.StationBlocks;
import lazuria.mods.stationapi.compat.blocks.WidthSites;
import lazuria.mods.stationapi.compat.guests.GuestWorlds;
import lazuria.mods.stationapi.compat.recipes.ClassicSmelting;
import lazuria.mods.stationapi.compat.recipes.FurnaceCounts;
import lazuria.mods.stationapi.compat.recipes.RecipeSites;
import lazuria.mods.stationapi.compat.recipes.SmeltingPlan;
import lazuria.mods.stationapi.compat.screens.AchievementPages;
import lazuria.mods.stationapi.compat.screens.CoveredButtons;
import lazuria.mods.stationapi.compat.screens.CreativeInventory;
import lazuria.mods.stationapi.compat.shape.ClassShape;
import lazuria.mods.stationapi.compat.shape.ForgeTessellator;
import lazuria.mods.stationapi.compat.shape.GameCalls;
import lazuria.mods.stationapi.compat.shape.Members;
import lazuria.mods.stationapi.compat.shape.StaticAccessors;
import lazuria.mods.stationapi.compat.start.MissingSounds;
import lazuria.mods.stationapi.compat.start.ModLoaderTiming;
import lazuria.mods.stationapi.compat.start.StartEnd;
import lazuria.mods.stationapi.compat.textures.AtlasRenderers;
import lazuria.mods.stationapi.compat.textures.ClassicCells;
import lazuria.mods.stationapi.compat.textures.ClassicTextures;
import lazuria.mods.stationapi.compat.textures.OwnImages;
import lazuria.mods.stationapi.compat.textures.ResourceNames;
import lazuria.mods.stationapi.compat.textures.SheetSites;
import lazuria.mods.stationapi.compat.worlds.ClassicAnimals;
import lazuria.mods.stationapi.compat.worlds.DimensionChoice;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.tree.ClassNode;

/**
 * The loader's compatibility patches between StationAPI and jar-mods: a {@code REPLACE} transform over
 * the game classes jar-mods replace, run after the jar-mod's copy is in place and before Mixin applies
 * StationAPI's mixins to it. Each copy takes the game class's shape ({@link ClassShape}); Forge's
 * tessellator ({@link ForgeTessellator}) and interaction managers ({@link ForgeMining}) get the members
 * and calls StationAPI's mixins look for, a Forge-form furnace its output count ({@link FurnaceCounts}); a World's dimension choice ({@link DimensionChoice}) and wide
 * block id reads ({@link ChunkReads}) take the game's shape back for the owners' rules. Nothing changes when no jar-mod replaces a game class.
 */
public final class JarModCompat {
    private JarModCompat() {
    }

    /** Registers the transform for the game classes the jar-mods hold, and the classic mods' class names. */
    public static void register(AdapterContext context) {
        Mappings mappings = context.mappings();
        Set<String> replaced = new TreeSet<>();
        Set<String> classic = new TreeSet<>();
        for (Archive archive : context.archives()) {
            if (archive.origin() == Archive.Origin.HOST || archive.origin() == Archive.Origin.DERIVED) {
                continue;
            }
            for (String entry : archive.entries()) {
                if (entry.endsWith(".class") && !entry.startsWith("META-INF/")) {
                    String name = mappings.mapClass("official", entry.substring(0, entry.length() - 6));
                    boolean game = context.gameClassBytes(name) != null;
                    if (game && archive.origin() == Archive.Origin.JARMODS) {
                        replaced.add(name);
                    } else if (!game) {
                        classic.add(name.replace('/', '.'));
                    }
                }
            }
        }
        StationBlocks.classic(classic);
        guestWorlds(context);
        if (classic.contains("ModLoader") && classic.contains("BaseMod")) {
            context.transforms().register("modloader-timing", ClassTransform.Phase.PATCH, 100, ClassTransform.Scope.GAME,
                    java.util.Collections.singleton(ModLoaderTiming.MINECRAFT), (name, bytes) -> ModLoaderTiming.patch(bytes));
            context.transforms().register("station-start-end", ClassTransform.Phase.PATCH, 110,
                    ClassTransform.Scope.GAME, java.util.Collections.singleton(StartEnd.MINECRAFT),
                    (name, bytes) -> StartEnd.patch(bytes));
            context.transforms().register("classic-textures", ClassTransform.Phase.PATCH, 100, ClassTransform.Scope.MOD,
                    null, (name, bytes) -> ClassicTextures.applies(bytes) ? ClassicTextures.patch(bytes) : null);
            context.transforms().register("atlas-renderers", ClassTransform.Phase.PATCH, 100, ClassTransform.Scope.MOD,
                    null, (name, bytes) -> AtlasRenderers.applies(name) ? AtlasRenderers.patch(name, bytes) : null);
            context.transforms().register("classic-animals", ClassTransform.Phase.PATCH, 100, ClassTransform.Scope.GAME,
                    java.util.Collections.singleton(ClassicAnimals.PLAYER), (name, bytes) -> ClassicAnimals.click(bytes));
            context.transforms().register("covered-buttons", ClassTransform.Phase.PATCH, 110, ClassTransform.Scope.GAME,
                    CoveredButtons.SCREENS, (name, bytes) -> CoveredButtons.patch(bytes));
            context.transforms().register("creative-inventory", ClassTransform.Phase.PATCH, 100,
                    ClassTransform.Scope.MOD, null, (name, bytes) -> classic.contains(name.replace('/', '.'))
                            ? CreativeInventory.patch(bytes) : null);
            context.transforms().register("missing-sounds", ClassTransform.Phase.PATCH, 100, ClassTransform.Scope.GAME,
                    java.util.Collections.singleton(MissingSounds.MANAGER), (name, bytes) -> MissingSounds.patch(bytes));
            context.transforms().register("classic-air", ClassTransform.Phase.PATCH, 100, ClassTransform.Scope.MOD,
                    null, (name, bytes) -> ClassicAir.applies(bytes) ? ClassicAir.patch(bytes) : null);
            context.transforms().register("classic-depth", ClassTransform.Phase.PATCH, 100, ClassTransform.Scope.MOD,
                    null, (name, bytes) -> classic.contains(name.replace('/', '.')) ? ClassicDepth.patch(bytes) : null);
            context.transforms().register("classic-smelting", ClassTransform.Phase.PATCH, 100, ClassTransform.Scope.MOD,
                    null, (name, bytes) -> name.startsWith("era125/") || classic.contains(name.replace('/', '.'))
                            ? ClassicSmelting.patch(bytes) : null);
            context.transforms().register("classic-texture-binders", ClassTransform.Phase.PATCH, 100,
                    ClassTransform.Scope.GAME, java.util.Collections.singleton(ClassicTextures.MANAGER),
                    (name, bytes) -> ClassicTextures.patchManager(bytes));
            context.transforms().register("own-image-binders", ClassTransform.Phase.PATCH, 110, ClassTransform.Scope.GAME,
                    java.util.Collections.singleton(ClassicTextures.MANAGER), (name, bytes) -> OwnImages.patch(bytes));
            // a mod's own texture file under StationAPI's renderer (resolver/README.md, "Textures")
            context.transforms().register("sheet-binds", ClassTransform.Phase.PATCH, 120, ClassTransform.Scope.MOD, null,
                    (name, bytes) -> SheetSites.binds(bytes));
            context.transforms().register("sheet-game-binds", ClassTransform.Phase.PATCH, 120,
                    ClassTransform.Scope.GAME, SheetSites.binders(replaced), (name, bytes) -> SheetSites.binds(bytes));
            context.transforms().register("sheet-vertices", ClassTransform.Phase.PATCH, 120, ClassTransform.Scope.MOD,
                    null, (name, bytes) -> name.startsWith("era125/") || classic.contains(name.replace('/', '.'))
                            ? SheetSites.vertices(bytes) : null);
            context.transforms().register("sheet-blocks", ClassTransform.Phase.PATCH, 110, ClassTransform.Scope.GAME,
                    java.util.Collections.singleton(SheetSites.BLOCKS), (name, bytes) -> SheetSites.blocks(bytes));
            context.transforms().register("sheet-chunk", ClassTransform.Phase.PATCH, 110, ClassTransform.Scope.GAME,
                    java.util.Collections.singleton(SheetSites.CHUNK), (name, bytes) -> SheetSites.chunk(bytes));
            // StationAPI is a Fabric mod, which Knot defines: the REPLACE phase is the one that sees it
            context.transforms().register("sheet-station", ClassTransform.Phase.REPLACE, 0, ClassTransform.Scope.MOD,
                    SheetSites.STATION, (name, bytes) -> SheetSites.station(name, bytes));
            context.transforms().register("classic-cells", ClassTransform.Phase.REPLACE, 0, ClassTransform.Scope.MOD,
                    java.util.Collections.singleton(ClassicCells.LOADER), (name, bytes) -> ClassicCells.patch(bytes));
            context.transforms().register("classic-resource-names", ClassTransform.Phase.PATCH, 100,
                    ClassTransform.Scope.GAME, ResourceNames.PACKS, (name, bytes) -> ResourceNames.patch(bytes));
            // the recipe plan: who added each recipe, and the lookups that follow the plan (resolver/README.md, "Recipes")
            context.transforms().register("recipe-plan", ClassTransform.Phase.PATCH, 100, ClassTransform.Scope.GAME,
                    java.util.Collections.singleton(RecipeSites.CRAFTING), (name, bytes) -> RecipeSites.crafting(bytes));
            context.transforms().register("smelting-plan", ClassTransform.Phase.PATCH, 100, ClassTransform.Scope.GAME,
                    java.util.Collections.singleton(RecipeSites.SMELTING), (name, bytes) -> RecipeSites.smelting(bytes));
            context.transforms().register("smelting-plan-furnace", ClassTransform.Phase.PATCH, 100,
                    ClassTransform.Scope.GAME, java.util.Collections.singleton(RecipeSites.FURNACE),
                    (name, bytes) -> RecipeSites.furnace(bytes));
            // the 1.2.5 bridge's recipes by metadata, and Forge's getSmeltingResult, follow the plan too
            context.events().on("recipes.smelting-metadata", 0,
                    e -> SmeltingPlan.metadata((Integer) e.arg(0), (Integer) e.arg(1), e.arg(2)));
            context.events().on("recipes.smelting-result", 0,
                    e -> e.result(new Object[] {SmeltingPlan.result(e.arg(0))}));
        }
        if (replaced.isEmpty()) {
            return;
        }
        if (replaced.contains(AchievementPages.SCREEN) && classic.contains("ACPage")) {
            context.transforms().register("classic-achievement-pages", ClassTransform.Phase.PATCH, 100,
                    ClassTransform.Scope.GAME, java.util.Collections.singleton(AchievementPages.SCREEN),
                    (name, bytes) -> AchievementPages.patch(bytes));
        }
        WidthSites widths;
        try {
            String folder = System.getProperty("fabric.modsFolder");
            widths = WidthSites.scan(folder == null ? null : java.nio.file.Paths.get(folder));
        } catch (java.io.IOException error) {
            throw context.diagnostics().fatal("stationapi.compat", "width sites", error.toString());
        }
        context.transforms().register("jar-mod-compat", ClassTransform.Phase.REPLACE, 100, ClassTransform.Scope.GAME,
                replaced, (name, bytes) -> patch(context, widths, name, bytes));
        context.transforms().register("jar-mod-static-accessors", ClassTransform.Phase.PATCH, 100,
                ClassTransform.Scope.GAME, replaced, (name, bytes) -> StaticAccessors.patch(bytes));
    }

    /** A guest's world is StationAPI's, as on StationAPI's own server (resolver/README.md, "Guest worlds"). */
    private static void guestWorlds(AdapterContext context) {
        context.transforms().register("guest-world", ClassTransform.Phase.PATCH, 100, ClassTransform.Scope.GAME,
                java.util.Collections.singleton(GuestWorlds.WORLD), (name, bytes) -> GuestWorlds.world(bytes));
        context.transforms().register("guest-events", ClassTransform.Phase.PATCH, 100, ClassTransform.Scope.GAME,
                java.util.Collections.singleton(GuestWorlds.RENDERER), (name, bytes) -> GuestWorlds.renderer(bytes));
        context.transforms().register("guest-host-mods", ClassTransform.Phase.PATCH, 100, ClassTransform.Scope.GAME,
                java.util.Collections.singleton(GuestWorlds.PACKETS), (name, bytes) -> GuestWorlds.handler(bytes));
        context.transforms().register("guest-chunk", ClassTransform.Phase.PATCH, 100, ClassTransform.Scope.GAME,
                java.util.Collections.singleton(GuestWorlds.CHUNK), (name, bytes) -> GuestWorlds.chunk(bytes));
        context.transforms().register("guest-flattened", ClassTransform.Phase.REPLACE, 0, ClassTransform.Scope.MOD,
                java.util.Collections.singleton(GuestWorlds.FLATTENED), (name, bytes) -> GuestWorlds.flattened(bytes));
    }

    /** The jar-mod's copy, reshaped and patched; null when it is the game's own class or kept as it is. */
    private static byte[] patch(AdapterContext context, WidthSites widths, String name, byte[] bytes) {
        byte[] game = context.gameClassBytes(name);
        if (game == null || java.util.Arrays.equals(game, bytes)) {
            return null;
        }
        ClassNode copy = new ClassNode();
        new ClassReader(bytes).accept(copy, ClassReader.SKIP_FRAMES);
        if (!ClassShape.reshapes(copy)) {
            return null;
        }
        Diagnostics diagnostics = context.diagnostics();
        owners(diagnostics, name, copy);
        ClassNode original = new ClassNode();
        new ClassReader(game).accept(original, ClassReader.SKIP_FRAMES);
        String aligned = ClassShape.reshape(copy, original);
        diagnostics.log(Severity.INFO, "compat " + name + " shape" + (aligned.isEmpty() ? "" : ", locals of " + aligned));
        int restored = widths.restore(copy, original);
        if (restored > 0) {
            diagnostics.report(Severity.INFO, "stationapi.compat", name, restored + " block or item table widths: "
                    + "the game's constants, which StationAPI sets to its tables' size");
        }
        int members = Members.patch(copy, original);
        int calls = GameCalls.patch(copy, original);
        if (members + calls > 0) {
            diagnostics.report(Severity.INFO, "stationapi.compat", name, members + " members and " + calls
                    + " calls or tests in the game's shape, where StationAPI's mixins look for them");
        }
        if (FurnaceCounts.patch(copy, original) > 0) {
            diagnostics.report(Severity.INFO, "stationapi.compat", name, "the output count adds one in the game's form,"
                    + " which StationAPI's furnace makes the result's count");
        }
        if (ForgeTessellator.applies(copy)) {
            ForgeTessellator.patch(copy);
            diagnostics.report(Severity.INFO, "stationapi.compat", name, "Forge's tessellator: the game's buffer size"
                    + " field and sized constructor");
        }
        if (ForgeMining.CLASSES.contains(name)) {
            diagnostics.report(Severity.INFO, "stationapi.compat", name, ForgeMining.patch(copy)
                    + " Forge mining calls: StationAPI answers for its mods' blocks, Forge for the others");
        }
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        copy.accept(writer);
        return writer.toByteArray();
    }

    /** The patches that give a contested choice back to the game's code, for the owners' rule to decide. */
    private static void owners(Diagnostics diagnostics, String name, ClassNode copy) {
        try {
            if (DimensionChoice.patch(copy)) {
                diagnostics.report(Severity.INFO, "stationapi.compat", name, "the saved dimension's provider: "
                        + "StationAPI's for its mods' dimensions, the copy's own for the others");
            }
            int reads = ChunkReads.patch(copy);
            if (reads > 0) {
                diagnostics.report(Severity.INFO, "stationapi.compat", name, reads + " wide block id reads: "
                        + "StationAPI's block store answers them");
            }
            int writes = ChunkWrites.patch(copy);
            if (writes > 0) {
                diagnostics.report(Severity.INFO, "stationapi.compat", name, writes + " chunk block array reads of "
                        + "a generator: StationAPI's block store takes the blocks it writes");
            }
        } catch (org.objectweb.asm.tree.analysis.AnalyzerException error) {
            diagnostics.report(Severity.WARNING, "stationapi.compat", name, "kept as it is: " + error.getMessage());
        }
    }
}
