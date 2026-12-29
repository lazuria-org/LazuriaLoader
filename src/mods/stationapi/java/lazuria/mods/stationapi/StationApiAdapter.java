package lazuria.mods.stationapi;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import lazuria.mods.stationapi.compat.guests.GuestStates;
import lazuria.mods.stationapi.compat.JarModCompat;
import lazuria.mods.stationapi.compat.blocks.StationReserved;
import lazuria.mods.stationapi.compat.guests.StationSync;
import lazuria.api.Adapter;
import lazuria.api.AdapterContext;
import lazuria.api.Archive;
import lazuria.api.Claim;
import lazuria.api.Diagnostics;
import lazuria.api.Environment;
import lazuria.api.Severity;

/**
 * The StationAPI bridge ({@code stationapi-bridge}, priority 300). StationAPI and its mods are Fabric
 * mods built against the Babric intermediary, so the host owns them and this adapter claims nothing.
 * The launcher's StationAPI step remaps them to Calamus gen2 before Fabric discovers them and writes
 * {@code bridge.report}; this adapter copies that report into the core's report, and fails closed on a
 * host archive that names Babric classes the step did not remap, and on a runtime namespace other
 * than intermediary, the namespace the remapped archives name. With no Babric archive it reports nothing.
 */
public final class StationApiAdapter implements Adapter {
    static final String REPORT = "lazuria.stationapi.report";
    private static final String HEADER = "lazuria-bridge 1 ";
    /**
     * A Babric class name's prefix, built at run time: as a literal it would sit in this archive's
     * constant pool, and the launcher's step would take the loader's own archive for a Babric mod.
     */
    private static final String BABRIC = String.join("/", "net", "minecraft", "class_");
    private static final String BABRIC_BINARY = BABRIC.replace('/', '.');

    @Override
    public String id() {
        return "stationapi-bridge";
    }

    @Override
    public int priority() {
        return 300;
    }

    @Override
    public Claim classify(Archive archive, Environment environment) {
        return Claim.none();
    }

    @Override
    public void configure(AdapterContext context) {
        Diagnostics diagnostics = context.diagnostics();
        Map<String, String> bridged = readReport(diagnostics);
        Contents contents = new Contents();
        for (Archive archive : context.archives()) {
            if (archive.origin() != Archive.Origin.HOST || bridged.containsKey(archive.sha256())) {
                continue;
            }
            if (contents.namesBabric(archive, diagnostics)) {
                throw diagnostics.fatal("stationapi.unbridged", archive.fileName(), "names Babric intermediary classes;"
                        + " start the game through lazuria.launch.Launch, whose StationAPI step remaps it");
            }
        }
        if (bridged.isEmpty() && !contents.station) {
            return;
        }
        String runtime = context.mappings().runtimeNamespace();
        if (!runtime.equals("intermediary")) {
            throw diagnostics.fatal("stationapi.names", runtime, "StationAPI needs intermediary"
                    + " classes; set runtime-names to auto or intermediary");
        }
        for (Map.Entry<String, String> entry : bridged.entrySet()) {
            String[] part = archiveLine(entry.getValue());
            diagnostics.report(Severity.INFO, "stationapi." + part[1], part[0], "in=" + part[2] + " out=" + part[3]
                    + " rewritten=" + part[4]);
        }
        JarModCompat.register(context);
        StationSync.listen(context);
        GuestStates.listen(context);
        StationReserved.listen(context);
    }

    /** The bridge report's archive lines by input SHA-256; empty when the step bridged nothing. */
    static Map<String, String> readReport(Diagnostics diagnostics) {
        Map<String, String> lines = new LinkedHashMap<>();
        String file = System.getProperty(REPORT);
        if (file == null) {
            return lines;
        }
        Path report = Paths.get(file);
        try {
            List<String> all = Files.readAllLines(report, StandardCharsets.UTF_8);
            if (all.isEmpty() || !all.get(0).startsWith(HEADER)) {
                throw diagnostics.fatal("stationapi.report", report.toString(), "is not a StationAPI bridge report");
            }
            List<String> unknown = new java.util.ArrayList<>();
            for (String line : all.subList(1, all.size())) {
                String[] part = line.split(" ");
                String[] archive = archiveLine(line);
                if (archive != null && !archive[1].equals("as-is")) {
                    lines.put(archive[2], line);
                } else if (part.length == 2 && part[0].equals("unknown-member")) {
                    unknown.add(part[1]);
                }
            }
            if (!unknown.isEmpty()) {
                diagnostics.report(Severity.INFO, "stationapi.unknown-members", unknown.size() + " names",
                        "member-shaped names no Babric member has, left as they are: "
                        + String.join(" ", unknown.subList(0, Math.min(8, unknown.size()))));
            }
        } catch (IOException error) {
            throw diagnostics.fatal("stationapi.report", report.toString(), error.toString());
        }
        return lines;
    }

    /**
     * An archive line of the report, {@code file action input output rewritten}, as those five fields,
     * or {@code null} for another line. The file name may hold spaces ({@code Arda's Uncrafting Table
     * 1.3 [BABRIC] [B1.7.3].jar}): it is everything before the last four fields.
     */
    static String[] archiveLine(String line) {
        String[] part = line.split(" ");
        if (part.length < 5 || part[0].startsWith("unknown-") || !part[part.length - 1].matches("[0-9]+")) {
            return null;
        }
        int n = part.length;
        String file = String.join(" ", java.util.Arrays.copyOfRange(part, 0, n - 4));
        return new String[] {file, part[n - 4], part[n - 3], part[n - 2], part[n - 1]};
    }

    /** A native build still supplies the registry a guest renumbers. A mod merely referring to it does not. */
    private static final class Contents {
        boolean station;

        boolean namesBabric(Archive archive, Diagnostics diagnostics) {
            try {
                for (String entry : archive.entries()) {
                    if (scanned(entry) && babric(entry, archive.read(entry))) {
                        return true;
                    }
                }
                return false;
            } catch (IOException error) {
                throw diagnostics.fatal("stationapi.unreadable", archive.fileName(), error.toString());
            }
        }

        private static boolean scanned(String entry) {
            return entry.endsWith(".class") || entry.endsWith(".json")
                    || entry.startsWith("META-INF/jars/") && entry.endsWith(".jar");
        }

        /** Whether the bytes, or a class or JSON entry of a nested archive, name a Babric class. */
        private boolean babric(String name, byte[] bytes) throws IOException {
            station |= name.equals("net/modificationstation/stationapi/api/registry/RemappableRegistry.class");
            String text = new String(bytes, StandardCharsets.ISO_8859_1);
            if (text.contains(BABRIC) || text.contains(BABRIC_BINARY)) {
                return true;
            }
            if (bytes.length < 4 || bytes[0] != 'P' || bytes[1] != 'K') {
                return false;
            }
            try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(bytes))) {
                byte[] buffer = new byte[1 << 16];
                for (ZipEntry entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                    if (!scanned(entry.getName())) {
                        continue;
                    }
                    ByteArrayOutputStream out = new ByteArrayOutputStream();
                    for (int n = zip.read(buffer); n > 0; n = zip.read(buffer)) {
                        out.write(buffer, 0, n);
                    }
                    if (babric(entry.getName(), out.toByteArray())) {
                        return true;
                    }
                }
            }
            return false;
        }
    }
}
