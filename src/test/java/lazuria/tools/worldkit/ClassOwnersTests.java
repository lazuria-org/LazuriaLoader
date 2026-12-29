package lazuria.tools.worldkit;

import java.nio.charset.StandardCharsets;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.Map;
import java.util.TreeMap;
import lazuria.core.discovery.ArchiveFile;
import lazuria.api.Archive;

/**
 * Which mod a class counts for: the largest archive that ships it, even when a small patch's copy is
 * the one the game loads, or a small mod carries a copy of it.
 */
public final class ClassOwnersTests {
    private ClassOwnersTests() {
    }

    private static Archive archive(String name, Archive.Origin origin, int order, String... classes) {
        TreeMap<String, byte[]> entries = new TreeMap<>();
        for (String c : classes) {
            entries.put(c + ".class", c.getBytes(StandardCharsets.UTF_8));
        }
        return new ArchiveFile(name, origin == Archive.Origin.DERIVED ? null : Paths.get(name), name, origin, order, entries);
    }

    public static void testPatchedClassStaysWithTheModThatBroughtIt() {
        Archive mod = archive("mod.zip", Archive.Origin.JARMODS, 0, "Block", "Item", "base");
        Archive patch = archive("patch.zip", Archive.Origin.JARMODS, 1, "Block", "Fix");
        Archive late = archive("late.zip", Archive.Origin.MODS, 0, "Block", "base");
        Map<String, String> owners = ClassOwners.of(Arrays.asList(late, patch, mod), n -> n.equals("base"));
        check(owners.get("Block").equals("mod.zip<late.zip"), "Block " + owners.get("Block"));
        check(ClassOwners.mod(owners.get("Block")).equals("mod.zip"), "a patched class counts for its mod");
        check(ClassOwners.loaded(owners.get("Block")).equals("late.zip"), "the last copy is the loaded one");
        check(owners.get("Item").equals("mod.zip"), "Item " + owners.get("Item"));
        check(owners.get("Fix").equals("patch.zip"), "a patch's own class is its own");
        check(owners.get("base").equals("game<late.zip"), "base " + owners.get("base"));
        check(ClassOwners.mod(owners.get("base")).equals(ClassOwners.GAME), "a replaced game class counts for the game");
        check(ClassOwners.mod("gamemod.zip").equals("gamemod.zip"), "an archive named game... is not the game");
        Archive stub = archive("stub.zip", Archive.Origin.JARMODS, 0, "Api");
        Archive big = archive("big.zip", Archive.Origin.JARMODS, 1, "Api", "A", "B");
        Map<String, String> carried = ClassOwners.of(Arrays.asList(stub, big), n -> false);
        check(carried.get("Api").equals("big.zip"), "a small mod's copy of a class stays with its mod: " + carried.get("Api"));
    }

    public static void testFabricModClassesCountForTheirArchive() {
        Archive jarmod = archive("mod.zip", Archive.Origin.JARMODS, 0, "Block");
        Archive fabric = archive("fabric-mod.jar", Archive.Origin.HOST, 0, "net.x.Pipe", "net.x.Wrench");
        Archive derived = archive("mod.zip@official>intermediary", Archive.Origin.DERIVED, 0, "Block", "Copy");
        Map<String, String> owners = ClassOwners.of(Arrays.asList(derived, fabric, jarmod), n -> false);
        check("fabric-mod.jar".equals(owners.get("net.x.Pipe")), "a Fabric mod's class: " + owners.get("net.x.Pipe"));
        check("mod.zip".equals(owners.get("Block")), "a derived copy takes nothing: " + owners.get("Block"));
        check(!owners.containsKey("Copy"), "a derived archive's own class is not listed");
    }

    public static void testAMovedEra125ClassCountsForItsArchive() {
        Archive classic = archive("buildcraft.zip", Archive.Origin.JARMODS, 0, "buildcraft.api.APIProxy", "Core");
        Archive era = archive("forestry.jar", Archive.Origin.MODS, 0, "buildcraft.api.APIProxy", "forestry.Machine");
        Map<String, String> owners = ClassOwners.of(Arrays.asList(classic, era), n -> false);
        check("forestry.jar".equals(owners.get("era125.forestry.Machine")), "a moved class: "
                + owners.get("era125.forestry.Machine"));
        check("forestry.jar".equals(owners.get("era125.buildcraft.api.APIProxy")), "a moved copy of a classic class: "
                + owners.get("era125.buildcraft.api.APIProxy"));
        check(!owners.containsKey("era125.Core"), "a jar-mod's class is never moved");
    }

    public static void testNestedModuleClassesCountForTheOuterArchive() throws java.io.IOException {
        java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
        try (java.util.zip.ZipOutputStream zip = new java.util.zip.ZipOutputStream(bytes)) {
            zip.putNextEntry(new java.util.zip.ZipEntry("api/Template.class"));
            zip.write(1);
            zip.closeEntry();
        }
        TreeMap<String, byte[]> entries = new TreeMap<>();
        entries.put("api/Root.class", new byte[] {1});
        entries.put("META-INF/jars/module.jar", bytes.toByteArray());
        Archive outer = new ArchiveFile("api.jar", Paths.get("api.jar"), "api.jar", Archive.Origin.HOST, 0, entries);
        Map<String, String> owners = ClassOwners.of(Arrays.asList(outer), n -> false);
        check("api.jar".equals(owners.get("api.Template")), "a nested module's class: " + owners.get("api.Template"));
        check("api.jar".equals(owners.get("api.Root")), "the outer archive's class: " + owners.get("api.Root"));
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
