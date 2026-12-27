package lazuli.loader.adapter.stationapi.bridge;

import static lazuli.loader.adapter.stationapi.bridge.Fixtures.check;
import static lazuli.loader.adapter.stationapi.bridge.Fixtures.equal;
import static lazuli.loader.adapter.stationapi.bridge.Fixtures.refused;
import static lazuli.loader.adapter.stationapi.bridge.Fixtures.utf8;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** A whole mod archive remapped: classes, Fabric metadata and nested archives, deterministic bytes. */
public final class ArchiveTests {
    static final String MOD_JSON = "{\"id\":\"m\",\"accessWidener\":\"m.accesswidener\",\"custom\":"
            + "{\"loom:injected_interfaces\":{\"net/minecraft/class_1\":[\"m/Api\"]}}}";
    static final String WIDENER = "accessWidener\tv2\tintermediary\n"
            + "accessible\tfield\tnet/minecraft/class_1\tfield_1\tI\n";

    private ArchiveTests() {
    }

    public static void testArchiveMetadataAndNestedArchives() throws Exception {
        byte[] plain = Files.readAllBytes(Fixtures.compile("package lib; public class L { }").resolve("lib/L.class"));
        Map<String, byte[]> library = new LinkedHashMap<>();
        library.put("lib/L.class", plain);
        byte[] libraryJar = Fixtures.zip(library);
        Map<String, byte[]> inner = new LinkedHashMap<>();
        inner.put("fabric.mod.json", utf8(MOD_JSON));
        inner.put("m.accesswidener", utf8(WIDENER));
        inner.put("assets/m/lang/en_US.json", utf8("{\"k\":\"net/minecraft/class_1\"}"));
        inner.put("mod/Mod.class", Files.readAllBytes(Fixtures.compile(Fixtures.BABRIC_STUB, RemapTests.MOD).resolve("mod/Mod.class")));
        Map<String, byte[]> outer = new LinkedHashMap<>();
        outer.put("fabric.mod.json", utf8("{\"id\":\"outer\"}"));
        outer.put("META-INF/jars/inner.jar", Fixtures.zip(inner));
        outer.put("META-INF/jars/library.jar", libraryJar);
        outer.put("META-INF/M.SF", utf8("signature"));
        byte[] input = Fixtures.zip(outer);
        ArchiveRemapper.Result result = new ArchiveRemapper(Fixtures.mappings()).remap(input, "outer.jar");
        check(result.changed && !result.calamus, "the archive is Babric");
        equal(result.bytes, new ArchiveRemapper(Fixtures.mappings()).remap(input, "outer.jar").bytes);
        Map<String, byte[]> out = unzip(result.bytes);
        Map<String, byte[]> nested = unzip(out.get("META-INF/jars/inner.jar"));
        equal(libraryJar, out.get("META-INF/jars/library.jar"));
        check(!out.containsKey("META-INF/M.SF"), "signature dropped");
        equal(MOD_JSON.replace("net/minecraft/class_1", "net/minecraft/unmapped/C_1"), text(nested, "fabric.mod.json"));
        equal(WIDENER.replace("net/minecraft/class_1\tfield_1", "net/minecraft/unmapped/C_1\tf_1"),
                text(nested, "m.accesswidener"));
        equal("{\"k\":\"net/minecraft/class_1\"}", text(nested, "assets/m/lang/en_US.json"));
        ArchiveRemapper.Result untouched = new ArchiveRemapper(Fixtures.mappings()).remap(libraryJar, "lib.jar");
        check(!untouched.changed && untouched.bytes == libraryJar, "an archive with no Babric name keeps its bytes");
    }

    public static void testWidenerNamesInAnyCase() throws Exception {
        String tweaker = WIDENER.replace("accessWidener\tv2", "classTweaker\tv1");
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put("fabric.mod.json", utf8("{\"id\":\"m\",\"accessWidener\":\"m.accessWidener\"}"));
        entries.put("m.accessWidener", utf8(WIDENER));
        entries.put("farn.util.classTweaker", utf8(tweaker));
        Map<String, byte[]> out = unzip(new ArchiveRemapper(Fixtures.mappings()).remap(Fixtures.zip(entries), "m.jar").bytes);
        String calamus = "net/minecraft/unmapped/C_1\tf_1";
        equal(WIDENER.replace("net/minecraft/class_1\tfield_1", calamus), text(out, "m.accessWidener"));
        equal(tweaker.replace("net/minecraft/class_1\tfield_1", calamus), text(out, "farn.util.classTweaker"));
    }

    public static void testMixedNamespacesAreRefused() throws Exception {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put("m.accesswidener", utf8(WIDENER));
        entries.put("n.json", utf8("{\"t\":\"net/minecraft/unmapped/C_1\"}"));
        byte[] archive = Fixtures.zip(entries);
        check(refused(() -> {
            try {
                new ArchiveRemapper(Fixtures.mappings()).remap(archive, "mixed.jar");
            } catch (IOException error) {
                throw new UncheckedIOException(error);
            }
        }).contains("both Babric and Calamus"), "mixed");
    }

    static Map<String, byte[]> unzip(byte[] archive) throws IOException {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(archive))) {
            for (ZipEntry entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                entries.put(entry.getName(), TinyFile.readAll(zip));
            }
        }
        return entries;
    }

    private static String text(Map<String, byte[]> entries, String name) {
        return new String(entries.get(name), StandardCharsets.UTF_8);
    }
}
