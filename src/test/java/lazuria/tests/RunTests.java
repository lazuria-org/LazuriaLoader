package lazuria.tests;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;

/**
 * Runs every public static no-argument {@code test*} method of the test classes:
 * {@code RunTests SERVER_INTERMEDIARY_JAR CLIENT_INTERMEDIARY_JAR LAZURIA_SITE_TABLE CLIENT_OFFICIAL_JAR
 * CALAMUS_JAR SERVER_OFFICIAL_JAR CALAMUS_125_JAR LOADER_BUILD_DIR}.
 */
public final class RunTests {
    public static String[] inputs;

    private RunTests() {
    }

    public static void main(String[] args) throws Exception {
        inputs = args;
        Class<?>[] suites = {lazuria.multiplayer.AcmeStatusTests.class, lazuria.multiplayer.CertificateTests.class, lazuria.launch.network.GameSocketTests.class,
            lazuria.multiplayer.auth.AccountTests.class, lazuria.multiplayer.plugins.PluginTests.class, CoreTests.class, HookTests.class, DiscoveryTests.class, PassThroughTests.class, BlockIdTests.class, OfficialNamesTests.class, ConfigTests.class, CommandTests.class, StandInTests.class, IdResolverTests.class, MillenaireTests.class, ZeppelinTests.class, lazuria.mods.patches.drawing.DrawFaultsTests.class, lazuria.mods.patches.drawing.ModelFaultsTests.class, lazuria.mods.patches.drawing.InputFaultsTests.class, lazuria.mods.patches.hmi.HiddenStacksTests.class, lazuria.mods.patches.hmi.HmiRecipesTests.class, lazuria.mods.patches.thaumcraft.ThaumcraftGuestsTests.class, lazuria.mods.patches.thaumcraft.ThaumcraftTaintTests.class, ResolveTests.class, lazuria.launch.ResolveOrderTests.class, JarModOrderTests.class, lazuria.launch.QuestionTests.class, SameModTests.class, SameModRefsTests.class, SameModWorldTests.class, WorldCopiesTests.class,
            Class.forName("lazuria.mods.jarmod.PrecedenceTests"),
            Class.forName("lazuria.mods.jarmodagent.RefmapTests"),
            Class.forName("lazuria.mods.wideids.WideIdsTests"),
            Class.forName("lazuria.mods.bridge125.Bridge125Tests"),
            Class.forName("lazuria.mods.bridge125.Era125ApiTests"),
            Class.forName("lazuria.mods.bridge125.Era125PauseTests"),
            Class.forName("lazuria.mods.bridge125.Era125HookTests"),
            Class.forName("lazuria.mods.bridge125.Era125PacketTests"),
            Class.forName("lazuria.mods.bridge125.Era125HarvestTests"),
            Class.forName("lazuria.mods.bridge125.Era125PackToolTests"),
            Class.forName("lazuria.mods.patches.aether.LoreKeyTests"),
            Class.forName("lazuria.mods.patches.aether.BunnyTests"),
            Class.forName("lazuria.mods.patches.betterthanwolves.DispenserTests"),
            Class.forName("lazuria.mods.bridge125.Era125TransferSaveTests"),
            Class.forName("lazuria.mods.patches.buildcraft.TankTests"),
            Class.forName("lazuria.mods.bridge125.Era125DropListTests"),
            Class.forName("lazuria.mods.bridge125.Era125TeleporterTests"),
            Class.forName("lazuria.mods.bridge125.Era125CompactorTests"),
            Class.forName("lazuria.mods.bridge125.Era125TravelTests"),
            Class.forName("lazuria.mods.bridge125.Era125FarmTests"),
            Class.forName("lazuria.mods.bridge125.Era125PowerPathTests"),
            Class.forName("lazuria.mods.bridge125.Era125HandCraftingTests"),
            Class.forName("lazuria.mods.bridge125.Era125CollectTests"),
            Class.forName("lazuria.mods.bridge125.Era125SupplyTests"),
            Class.forName("lazuria.mods.patches.portal.PortalInputTests"),
            Class.forName("lazuria.mods.patches.aether.LoreTests"),
            Class.forName("lazuria.mods.patches.commands.KeptItemsTests"),
            Class.forName("lazuria.mods.patches.commands.CommandFilesTests"),
            Class.forName("lazuria.mods.bridge125.Era125BatchTests"),
            Class.forName("lazuria.mods.bridge125.Era125TradeTests"),
            Class.forName("lazuria.mods.bridge125.Era125TransferTests"),
            Class.forName("lazuria.mods.bridge125.Era125EntityTests"),
            Class.forName("lazuria.mods.bridge125.Era125RedirectTests"),
            Class.forName("lazuria.mods.bridge125.Era125ItemTests"),
            Class.forName("lazuria.mods.bridge125.Era125BetaOnlyTests"),
            Class.forName("lazuria.mods.bridge125.Era125ShotTests"),
            Class.forName("lazuria.mods.bridge125.Era125CartTests"),
            Class.forName("lazuria.mods.bridge125.Era125EnchantTests"),
            Class.forName("lazuria.mods.bridge125.Era125MobAiTests"),
            Class.forName("lazuria.mods.bridge125.Era125MountTests"),
            Class.forName("lazuria.mods.bridge125.Era125ThaumcraftTests"),
            Class.forName("lazuria.mods.bridge125.Era125IdTests"),
            Class.forName("lazuria.mods.bridge125.Era125OrderTests"),
            Class.forName("lazuria.mods.bridge125.Era125FolderTests"),
            Class.forName("lazuria.mods.bridge125.Era125VanillaAiTests"),
            Class.forName("lazuria.mods.bridge125.Era125AbsentTests"),
            Class.forName("lazuria.mods.bridge125.Era125ReachTests"),
            Class.forName("lazuria.mods.stationapi.AdapterTests"),
            Class.forName("lazuria.mods.stationapi.compat.CompatTests"),
            Class.forName("lazuria.mods.stationapi.compat.ClassicDepthTests"),
            Class.forName("lazuria.mods.stationapi.compat.GuestWorldTests"),
            Class.forName("lazuria.mods.stationapi.compat.SheetTests"),
            Class.forName("lazuria.mods.stationapi.compat.GameShapeTests"),
            Class.forName("lazuria.mods.stationapi.compat.OwnerTests"),
            Class.forName("lazuria.mods.stationapi.compat.RecipePlanTests"),
            Class.forName("lazuria.mods.stationapi.bridge.RemapTests"),
            Class.forName("lazuria.mods.stationapi.bridge.ArchiveTests"),
            Class.forName("lazuria.mods.stationapi.bridge.StepTests"),
            Class.forName("lazuria.core.mapping.ArrayCastsTests"),
            Class.forName("lazuria.core.mapping.FinalFieldsTests"),
            Class.forName("lazuria.core.mapping.ThreadTargetsTests"),
            Class.forName("lazuria.multiplayer.ModMenuTests"),
            Class.forName("lazuria.launch.ArchiveCheckTests"),
            Class.forName("lazuria.tests.ClassicClaimsTests"),
            Class.forName("lazuria.launch.ModEntryTests"),
            Class.forName("lazuria.tools.installer.HostTlsTests"),
            Class.forName("lazuria.tools.installer.HostBackupsTests"),
            Class.forName("lazuria.tools.installer.PackTests"),
            Class.forName("lazuria.tools.installer.ServerInstallTests"),
            Class.forName("lazuria.tools.installer.HostJarTests"),
            Class.forName("lazuria.launch.screen.ScreenLinesTests"),
            Class.forName("lazuria.multiplayer.HostTests"),
            Class.forName("lazuria.mods.patches.drawing.RedrawMarksTests"),
            Class.forName("lazuria.multiplayer.HostLifetimeTests"),
            Class.forName("lazuria.multiplayer.modcode.HookSurveyTests"),
            Class.forName("lazuria.multiplayer.SoloTickTests"),
            Class.forName("lazuria.mods.patches.craftingtable.FavouritesTests"),
            Class.forName("lazuria.mods.patches.portal.PlateTests"),
            Class.forName("lazuria.mods.patches.netherstorage.StorageTests"),
            Class.forName("lazuria.multiplayer.modcode.RiderKeysTests"),
            Class.forName("lazuria.mods.patches.exchange.ProjectileTests"),
            Class.forName("lazuria.mods.patches.forestry.ResupplyTests"),
            Class.forName("lazuria.mods.patches.forestry.TreeHeightTests"),
            Class.forName("lazuria.mods.patches.ee2.ArrowTests"),
            Class.forName("lazuria.mods.patches.stalker.StalkerTests"),
            Class.forName("lazuria.mods.patches.clay.DisruptorTests"),
            Class.forName("lazuria.mods.patches.weapon.WeaponTests"),
            Class.forName("lazuria.multiplayer.modcode.GuestButtonTests"),
            Class.forName("lazuria.mods.patches.wireless.RemoteTests"),
            Class.forName("lazuria.mods.patches.ee2.PedestalTests"),
            Class.forName("lazuria.mods.patches.exchange.EquipmentTests"),
            Class.forName("lazuria.mods.patches.ic2.ClassicToolsTests"),
            Class.forName("lazuria.mods.patches.ic2.CannerTests"),
            Class.forName("lazuria.mods.patches.creeps.GemTests"),
            Class.forName("lazuria.mods.patches.creeps.ThiefTests"),
            Class.forName("lazuria.mods.patches.creeps.MountKeyTests"),
            Class.forName("lazuria.mods.patches.swarm.SwarmTests"),
            Class.forName("lazuria.mods.patches.aether.PoisonTests"),
            Class.forName("lazuria.multiplayer.HostTransitionTests"),
            Class.forName("lazuria.multiplayer.GuestReplayTests"),
            Class.forName("lazuria.mods.patches.aether.LoreTests"),
            Class.forName("lazuria.multiplayer.modcode.ItemClockTests"),
            Class.forName("lazuria.mods.patches.wireless.ClockerTickTests"),
            Class.forName("lazuria.mods.patches.buildcraft.BlueprintTests"),
            Class.forName("lazuria.mods.patches.buildcraft.PipeWorldsTests"),
            Class.forName("lazuria.mods.patches.buildcraft.PathMarkerTests"),
            Class.forName("lazuria.mods.patches.CopiedGridTests"),
            Class.forName("lazuria.mods.patches.minecolony.BankTests"),
            Class.forName("lazuria.mods.patches.redpower.CableTests"),
            Class.forName("lazuria.mods.patches.buildcraft.BuilderWorldTests"),
            Class.forName("lazuria.mods.patches.buildcraft.WorkbenchTests"),
            Class.forName("lazuria.mods.patches.teleporter.TravellerTests"),
            Class.forName("lazuria.multiplayer.modcode.BlockReadTests"),
            Class.forName("lazuria.multiplayer.modcode.PlayerCacheTests"),
            Class.forName("lazuria.multiplayer.modcode.PlayerClockTests"),
            Class.forName("lazuria.multiplayer.GuestLimitTests"),
            Class.forName("lazuria.multiplayer.HostWordTests"),
            Class.forName("lazuria.multiplayer.GameFailureTests"),
            Class.forName("lazuria.multiplayer.WireFormatTests"),
            Class.forName("lazuria.mods.patches.GridPatchTests"),
            Class.forName("lazuria.mods.patches.ModPatchTests"),
            Class.forName("lazuria.mods.patches.MissedSiteTests"),
            Class.forName("lazuria.tools.worldkit.ClassOwnersTests"),
            Class.forName("lazuria.tools.worldkit.StorageTests"),
            Class.forName("lazuria.tools.worldkit.FlattenedTests")};
        List<String> failures = new ArrayList<>();
        int passed = 0;
        for (Class<?> suite : suites) {
            for (Method method : suite.getDeclaredMethods()) {
                if (!method.getName().startsWith("test") || !Modifier.isStatic(method.getModifiers())) {
                    continue;
                }
                try {
                    method.invoke(null);
                    passed++;
                } catch (java.lang.reflect.InvocationTargetException error) {
                    failures.add(suite.getSimpleName() + "." + method.getName() + ": " + trace(error.getCause()));
                }
            }
        }
        System.out.println("loader tests: " + passed + " passed, " + failures.size() + " failed");
        if (!failures.isEmpty()) {
            throw new AssertionError(String.join("\n", failures));
        }
    }

    /** A failure with its stack trace, so the report names the line that failed. */
    private static String trace(Throwable failure) {
        if (failure == null) {
            return "no cause";
        }
        java.io.StringWriter text = new java.io.StringWriter();
        failure.printStackTrace(new java.io.PrintWriter(text, true));
        return text.toString().trim();
    }

    static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    static void fails(Runnable action, String code) {
        try {
            action.run();
        } catch (lazuria.api.LoaderException expected) {
            check(expected.code().equals(code), "expected " + code + ", got " + expected.code());
            return;
        }
        throw new AssertionError("expected LoaderException " + code);
    }
}
