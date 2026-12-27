package lazuli.loader.tool.worldkit;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/**
 * A museum plot fills storage only (host round 7: IC2 generators with coal in their charge slot, armor stands
 * holding cobblestone, machines working on items the kit gave them).
 */
public final class StorageTests {
    private StorageTests() {
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    private static Set<String> set(String... names) {
        return new HashSet<>(Arrays.asList(names));
    }

    public static void testAMuseumFillsChestsButNotMachines() {
        Set<String> base = set("tick", "markDirty", "markRemoved");
        Set<String> chest = set("markDirty");
        check(Storage.fills(27, chest, base, chest), "a chest");
        check(Storage.fills(108, Collections.<String>emptySet(), base, chest), "a large chest of a mod");
        check(!Storage.fills(2, set("tick"), base, chest), "a generator: two slots with roles, ticks");
        check(!Storage.fills(5, Collections.<String>emptySet(), base, chest), "an armor stand: armor slots");
        check(!Storage.fills(27, set("tick", "markDirty"), base, chest), "a cauldron: a chest's size that ticks");
        check(Storage.fills(27, set("ownHelper"), base, chest), "a method the block entity does not have");
    }
}
