package lazuli.loader.idl;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import lazuli.loader.core.archive.Jars;
import lazuli.loader.core.mapping.MappingModel;
import lazuli.loader.core.mapping.RemapTool;

/**
 * Generates both backends of a hook-site spec:
 * {@code HookGen SPEC CALAMUS FEATHER SERVER_JAR CLIENT_JAR JAVA_OUT LAZULI_OUT}. The Java sources
 * go to {@code JAVA_OUT/<package path>/}; the Lazuli site table to {@code LAZULI_OUT}.
 */
public final class HookGen {
    private HookGen() {
    }

    public static void main(String[] args) throws IOException {
        if (args.length != 7) {
            throw new IllegalArgumentException(
                    "usage: HookGen SPEC CALAMUS FEATHER SERVER_JAR CLIENT_JAR JAVA_OUT LAZULI_OUT");
        }
        Path specPath = Paths.get(args[0]);
        HookSpec spec = HookParser.parse(Files.readAllLines(specPath, StandardCharsets.UTF_8));
        List<Path> tiny = new ArrayList<>();
        tiny.add(Paths.get(args[1]));
        tiny.add(Paths.get(args[2]));
        MappingModel model = RemapTool.load("intermediary", tiny);
        Map<String, byte[]> serverJar = Jars.read(Paths.get(args[3]));
        Map<String, byte[]> clientJar = Jars.read(Paths.get(args[4]));
        Resolver server = new Resolver(model, spec.names, "intermediary", "serverOfficial", serverJar);
        Resolver client = new Resolver(model, spec.names, "intermediary", "clientOfficial", clientJar);
        String pkg = "lazuli.loader.hooks." + lazuli.loader.core.GamePackages.of(spec.game);
        Path javaDir = Paths.get(args[5]).resolve(pkg.replace('.', '/'));
        Files.createDirectories(javaDir);
        String label = specPath.getFileName().toString();
        for (Map.Entry<String, String> source : JavaBackend.sources(spec, both(spec, server, client), pkg, label)
                .entrySet()) {
            Files.write(javaDir.resolve(source.getKey()), source.getValue().getBytes(StandardCharsets.UTF_8));
        }
        Resolver serverTable = new Resolver(model, spec.names, "serverOfficial", "serverOfficial", serverJar);
        Resolver clientTable = new Resolver(model, spec.names, "clientOfficial", "clientOfficial", clientJar);
        List<String> table = LazuliBackend.table(spec, serverTable, clientTable, pkg.replace('.', '/') + "/Sites");
        Path lazuliOut = Paths.get(args[6]);
        Files.createDirectories(lazuliOut.toAbsolutePath().getParent());
        Files.write(lazuliOut, table, StandardCharsets.UTF_8);
    }

    /** Fails when a site on both sides maps to different intermediary members. */
    private static Sides both(HookSpec spec, Resolver server, Resolver client) {
        for (HookSpec.Site site : spec.sites) {
            if (site.side.equals("both")) {
                String s = server.method(site.in).toString();
                String c = client.method(site.in).toString();
                if (!s.equals(c)) {
                    throw new IllegalArgumentException("site " + site.id + " maps to " + s + " and " + c);
                }
            }
        }
        return new Sides(server, client);
    }
}
