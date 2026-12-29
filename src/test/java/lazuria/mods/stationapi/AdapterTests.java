package lazuria.mods.stationapi;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import lazuria.api.AdapterContext;
import lazuria.api.Archive;
import lazuria.api.Diagnostics;
import lazuria.api.EventBus;
import lazuria.api.LoaderException;
import lazuria.api.Mappings;
import lazuria.api.Severity;

/**
 * The {@code stationapi-bridge} adapter: silent without Babric archives, fails closed on a Babric
 * archive the launcher's step did not bridge and on a runtime namespace the bridged archives do not
 * name, and copies the bridge report into the core's report.
 */
public final class AdapterTests {
    private static final String BABRIC_CLASS = String.join("/", "net", "minecraft", "class_17");

    private AdapterTests() {
    }

    public static void testNoBabricArchiveReportsNothing() throws Exception {
        System.clearProperty(StationApiAdapter.REPORT);
        List<String> findings = new ArrayList<>();
        new StationApiAdapter().configure(context(Arrays.asList(host("native.jar", "x", "net/minecraft/unmapped/C_1")),
                "intermediary", findings));
        check(findings.isEmpty(), "findings: " + findings);
    }

    public static void testStationRegistriesNeedNoBabricRewrite() throws Exception {
        System.clearProperty(StationApiAdapter.REPORT);
        List<String> findings = new ArrayList<>();
        String registry = "net/modificationstation/stationapi/api/registry/RemappableRegistry";
        Archive user = host("pump.jar", "p", registry);
        new StationApiAdapter().configure(context(Collections.singletonList(user), "intermediary", findings));
        check(findings.isEmpty(), "a reference enabled StationAPI");
        Archive api = host("api.jar", "s", registry + ".class", "net/minecraft/unmapped/C_1");
        new StationApiAdapter().configure(context(Arrays.asList(api, user), "intermediary", findings));
        for (String event : Arrays.asList("id-lines", "host-ids", "states", "states-received")) {
            check(findings.contains("listen hosting." + event), findings.toString());
        }
        nested(api, "stationapi.names", "clientOfficial");
    }

    public static void testUnbridgedBabricArchiveFailsClosed() throws Exception {
        System.clearProperty(StationApiAdapter.REPORT);
        nested(host("StationAPI.jar", "abc", BABRIC_CLASS), "stationapi.unbridged", "intermediary");
    }

    public static void testBridgedArchivesAreReportedUnderIntermediaryNames() throws Exception {
        Path report = Files.createTempFile("bridge", ".report");
        Files.write(report, ("lazuria-bridge 1 babric-intermediary calamus-gen2 m\n"
                + "StationAPI.jar bridged abc def 935\nlazuria-loader.jar as-is fff fff 0\n"
                + "Arda's Table [BABRIC].jar bridged a1 b1 3\n"
                + "unknown-member field_30953\n").getBytes(StandardCharsets.UTF_8));
        System.setProperty(StationApiAdapter.REPORT, report.toString());
        try {
            List<String> findings = new ArrayList<>();
            new StationApiAdapter().configure(context(Arrays.asList(host("StationAPI.jar", "abc", BABRIC_CLASS),
                    host("Arda's Table [BABRIC].jar", "a1", BABRIC_CLASS)),
                    "intermediary", findings));
            check(findings.contains("INFO stationapi.bridged StationAPI.jar"), "findings: " + findings);
            check(findings.contains("INFO stationapi.bridged Arda's Table [BABRIC].jar"), "findings: " + findings);
            check(findings.contains("INFO stationapi.unknown-members 1 names"), "findings: " + findings);
            check(findings.contains("listen hosting.id-lines") && findings.contains("listen hosting.host-ids"),
                    "the adapter keeps the host's StationAPI numbering for guests: " + findings);
            nested(host("StationAPI.jar", "abc", BABRIC_CLASS), "stationapi.names", "clientOfficial");
        } finally {
            System.clearProperty(StationApiAdapter.REPORT);
        }
    }

    private static void nested(Archive archive, String code, String runtime) throws Exception {
        try {
            new StationApiAdapter().configure(context(Collections.singletonList(archive), runtime, new ArrayList<>()));
        } catch (LoaderException expected) {
            check(expected.code().equals(code), "expected " + code + ", got " + expected.code());
            return;
        }
        throw new AssertionError("expected " + code);
    }

    /** A host archive whose one class names {@code text}, nested under META-INF/jars as StationAPI's are. */
    private static Archive host(String file, String sha, String text) throws IOException {
        return host(file, sha, "a/A.class", text);
    }

    private static Archive host(String file, String sha, String entry, String text) throws IOException {
        byte[] inner = zip(entry, text.getBytes(StandardCharsets.ISO_8859_1));
        Map<String, byte[]> entries = new TreeMap<>();
        entries.put("META-INF/jars/inner.jar", inner);
        entries.put("fabric.mod.json", "{}".getBytes(StandardCharsets.UTF_8));
        return (Archive) Proxy.newProxyInstance(Archive.class.getClassLoader(), new Class<?>[] {Archive.class},
                (proxy, method, args) -> {
                    switch (method.getName()) {
                        case "fileName": return file;
                        case "sha256": return sha;
                        case "origin": return Archive.Origin.HOST;
                        case "entries": return new ArrayList<>(entries.keySet());
                        case "read": return entries.get((String) args[0]);
                        default: throw new UnsupportedOperationException(method.getName());
                    }
                });
    }

    private static AdapterContext context(List<Archive> archives, String runtime, List<String> findings) {
        Diagnostics diagnostics = (Diagnostics) Proxy.newProxyInstance(Diagnostics.class.getClassLoader(),
                new Class<?>[] {Diagnostics.class}, (proxy, method, args) -> {
                    if (method.getName().equals("report")) {
                        findings.add(((Severity) args[0]).name() + " " + args[1] + " " + args[2]);
                    } else if (method.getName().equals("fatal")) {
                        return new LoaderException((String) args[0], args[1] + ": " + args[2]);
                    }
                    return null;
                });
        Mappings mappings = (Mappings) Proxy.newProxyInstance(Mappings.class.getClassLoader(),
                new Class<?>[] {Mappings.class}, (proxy, method, args) -> runtime);
        EventBus events = (EventBus) Proxy.newProxyInstance(EventBus.class.getClassLoader(),
                new Class<?>[] {EventBus.class}, (proxy, method, args) -> {
                    if (method.getName().equals("on")) {
                        findings.add("listen " + args[0]);
                    }
                    return null;
                });
        lazuria.api.Transforms transforms = (lazuria.api.Transforms) Proxy.newProxyInstance(
                EventBus.class.getClassLoader(), new Class<?>[] {lazuria.api.Transforms.class},
                (proxy, method, args) -> null);
        return (AdapterContext) Proxy.newProxyInstance(AdapterContext.class.getClassLoader(),
                new Class<?>[] {AdapterContext.class}, (proxy, method, args) -> {
                    switch (method.getName()) {
                        case "archives": return archives;
                        case "events": return events;
                        case "transforms": return transforms;
                        case "diagnostics": return diagnostics;
                        case "mappings": return mappings;
                        default: throw new UnsupportedOperationException(method.getName());
                    }
                });
    }

    private static byte[] zip(String name, byte[] bytes) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(buffer)) {
            zip.putNextEntry(new ZipEntry(name));
            zip.write(bytes);
            zip.closeEntry();
        }
        return buffer.toByteArray();
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
