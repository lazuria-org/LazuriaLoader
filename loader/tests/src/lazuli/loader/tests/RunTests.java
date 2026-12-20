package lazuli.loader.tests;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;

/**
 * Runs every public static no-argument {@code test*} method of the test classes:
 * {@code RunTests SERVER_INTERMEDIARY_JAR CLIENT_INTERMEDIARY_JAR LAZULI_SITE_TABLE CLIENT_OFFICIAL_JAR
 * CALAMUS_JAR SERVER_OFFICIAL_JAR CALAMUS_125_JAR LOADER_BUILD_DIR}.
 */
public final class RunTests {
    public static String[] inputs;

    private RunTests() {
    }

    public static void main(String[] args) throws Exception {
        inputs = args;
        Class<?>[] suites = {CoreTests.class, HookTests.class, DiscoveryTests.class, PassThroughTests.class, BlockIdTests.class, OfficialNamesTests.class, ConfigTests.class, CommandTests.class, StandInTests.class, ResolveTests.class, lazuli.loader.launch.ResolveOrderTests.class, SameModTests.class, SameModRefsTests.class, SameModWorldTests.class,
            Class.forName("lazuli.loader.adapter.jarmod.PrecedenceTests"),
            Class.forName("lazuli.loader.adapter.jarmodagent.RefmapTests"),
            Class.forName("lazuli.loader.adapter.wideids.WideIdsTests"),
            Class.forName("lazuli.loader.adapter.bridge125.Bridge125Tests"),
            Class.forName("lazuli.loader.adapter.bridge125.Era125ApiTests"),
            Class.forName("lazuli.loader.adapter.bridge125.Era125HookTests"),
            Class.forName("lazuli.loader.adapter.bridge125.Era125HarvestTests"),
            Class.forName("lazuli.loader.adapter.bridge125.Era125EntityTests"),
            Class.forName("lazuli.loader.adapter.bridge125.Era125ItemTests"),
            Class.forName("lazuli.loader.adapter.bridge125.Era125ShotTests"),
            Class.forName("lazuli.loader.adapter.bridge125.Era125CartTests"),
            Class.forName("lazuli.loader.adapter.bridge125.Era125EnchantTests"),
            Class.forName("lazuli.loader.adapter.bridge125.Era125MobAiTests"),
            Class.forName("lazuli.loader.adapter.bridge125.Era125MountTests"),
            Class.forName("lazuli.loader.adapter.bridge125.Era125ThaumcraftTests"),
            Class.forName("lazuli.loader.adapter.bridge125.Era125IdTests"),
            Class.forName("lazuli.loader.adapter.bridge125.Era125OrderTests"),
            Class.forName("lazuli.loader.adapter.bridge125.Era125FolderTests"),
            Class.forName("lazuli.loader.adapter.bridge125.Era125VanillaAiTests"),
            Class.forName("lazuli.loader.adapter.bridge125.Era125ReachTests"),
            Class.forName("lazuli.loader.adapter.stationapi.AdapterTests"),
            Class.forName("lazuli.loader.adapter.stationapi.compat.CompatTests"),
            Class.forName("lazuli.loader.adapter.stationapi.compat.ClassicDepthTests"),
            Class.forName("lazuli.loader.adapter.stationapi.compat.GuestWorldTests"),
            Class.forName("lazuli.loader.adapter.stationapi.compat.SheetTests"),
            Class.forName("lazuli.loader.adapter.stationapi.compat.GameShapeTests"),
            Class.forName("lazuli.loader.adapter.stationapi.compat.OwnerTests"),
            Class.forName("lazuli.loader.adapter.stationapi.compat.RecipePlanTests"),
            Class.forName("lazuli.loader.adapter.stationapi.bridge.RemapTests"),
            Class.forName("lazuli.loader.adapter.stationapi.bridge.ArchiveTests"),
            Class.forName("lazuli.loader.adapter.stationapi.bridge.StepTests"),
            Class.forName("lazuli.loader.core.mapping.ArrayCastsTests"),
            Class.forName("lazuli.loader.core.mapping.FinalFieldsTests"),
            Class.forName("lazuli.loader.core.mapping.ThreadTargetsTests"),
            Class.forName("lazuli.loader.adapter.host.HostTests"),
            Class.forName("lazuli.loader.adapter.host.WireFormatTests"),
            Class.forName("lazuli.loader.modpatch.GridPatchTests"),
            Class.forName("lazuli.loader.modpatch.ModPatchTests"),
            Class.forName("lazuli.loader.tool.worldkit.ClassOwnersTests"),
            Class.forName("lazuli.loader.tool.worldkit.StorageTests"),
            Class.forName("lazuli.loader.tool.worldkit.FlattenedTests")};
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
        } catch (lazuli.loader.spi.LoaderException expected) {
            check(expected.code().equals(code), "expected " + code + ", got " + expected.code());
            return;
        }
        throw new AssertionError("expected LoaderException " + code);
    }
}
