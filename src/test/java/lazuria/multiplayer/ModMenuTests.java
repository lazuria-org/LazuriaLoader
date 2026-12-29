package lazuria.multiplayer;

import java.util.Arrays;
import java.util.TreeMap;
import lazuria.api.Archive;
import lazuria.core.discovery.ArchiveFile;
import lazuria.multiplayer.rules.ClickEffects;
import lazuria.multiplayer.rules.SlotsInFlight;

public final class ModMenuTests {
    private ModMenuTests() {
    }

    public static void testTakingACraftNeedsNoWorldInventoryWalk() throws Exception {
        try (java.net.URLClassLoader loader = HostLifetimeTests.game()) {
            Class<?> type = loader.loadClass("lazuria.multiplayer.game.server.Conservation");
            Object check = HostLifetimeTests.bare(type); // no world to count, even on the first half of a click
            Object before = type.getMethod("beforeClick", boolean.class).invoke(check, true);
            type.getMethod("moved", String.class, java.util.Map.class, boolean.class).invoke(check, "craft", before, true);
            if (HostLifetimeTests.field(type, "crafts").getInt(check) != 1
                    || HostLifetimeTests.field(type, "moves").getInt(check) != 0) {
                throw new AssertionError("count the craft separately");
            }
        }
    }

    public static void testMenuUpdatesWithAnyModFamily() {
        Archive loader = archive(Archive.Origin.HOST, "META-INF/services/lazuria.api.Adapter");
        Archive overlay = archive(Archive.Origin.DERIVED, "game.class");
        if (ClickEffects.withMods(Arrays.asList(loader, overlay))) {
            throw new AssertionError("the original game keeps its menu packets");
        }
        for (Archive.Origin family : Arrays.asList(Archive.Origin.JARMODS, Archive.Origin.MODS, Archive.Origin.HOST)) {
            boolean modded = ClickEffects.withMods(Arrays.asList(loader, overlay, archive(family, "Machine.class")));
            SlotsInFlight slots = new SlotsInFlight();
            if (modded) {
                slots.told(1, 3, 80);
            }
            slots.begin();
            slots.moved(3);
            ClickEffects click = new ClickEffects();
            click.begin(modded, 0, false, 0);
            click.changed(0, 0, 5);
            click.changed(3, 5, 6);
            if (!slots.crossed(1, 81) || !click.untold().equals(Arrays.asList(0, 3))) {
                throw new AssertionError("the machine's output went missing with " + family);
            }
        }
    }

    private static Archive archive(Archive.Origin origin, String entry) {
        TreeMap<String, byte[]> entries = new TreeMap<>();
        entries.put(entry, new byte[0]);
        return new ArchiveFile("sample.jar", null, "", origin, 0, entries);
    }
}
