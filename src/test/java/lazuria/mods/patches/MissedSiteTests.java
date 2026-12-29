package lazuria.mods.patches;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import lazuria.api.Diagnostics;

public final class MissedSiteTests {
    private MissedSiteTests() {
    }

    public static void testAMissedSiteNamesThePatchAndClass() {
        List<String> lines = new ArrayList<>();
        Diagnostics log = (Diagnostics) Proxy.newProxyInstance(Diagnostics.class.getClassLoader(),
                new Class<?>[] {Diagnostics.class}, (self, method, args) -> lines.add(args[0] + " " + args[1]));
        if (HostedMod.missed(log, "death-inventory", "dc") != null || lines.size() != 1
                || !lines.get(0).contains("WARNING") || !lines.get(0).contains("death-inventory")
                || !lines.get(0).contains("dc")) {
            throw new AssertionError("a missing edit should leave the bytes alone and identify itself");
        }
    }
}
