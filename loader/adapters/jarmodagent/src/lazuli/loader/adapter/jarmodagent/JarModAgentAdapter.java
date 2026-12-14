package lazuli.loader.adapter.jarmodagent;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.jar.Attributes;
import java.util.jar.Manifest;
import lazuli.loader.spi.Adapter;
import lazuli.loader.spi.AdapterContext;
import lazuli.loader.spi.Archive;
import lazuli.loader.spi.Claim;
import lazuli.loader.spi.ClassTransform;
import lazuli.loader.spi.Environment;
import lazuli.loader.spi.Severity;

/**
 * JarModAgent transform archives: {@code mods/} archives whose manifest names transformer lists
 * ({@code JarModAgent-Transforms}) and refmaps ({@code JarModAgent-Refmaps}). Their transformers
 * run through the player's own JarModAgent archive ({@link AgentLibrary}) over the classes they
 * target, game classes and jar-mod classes alike, after the jar-mod overlay; the archives join the
 * class path, and so does the library's run-time callback class. The transformers name game
 * members in official names; under other runtime names they see each class in official names
 * ({@link Translation}). Archives the agent starts itself, which the launcher withheld from Fabric, start as the agent starts them ({@link SpecialArchives}).
 */
public final class JarModAgentAdapter implements Adapter {
    static final String TRANSFORMS = "JarModAgent-Transforms";
    static final String REFMAPS = "JarModAgent-Refmaps";
    static final String INITIALIZERS = "JarModAgent-Initializers";

    @Override
    public String id() {
        return "jarmodagent";
    }

    @Override
    public int priority() {
        return 150;
    }

    @Override
    public Claim classify(Archive archive, Environment environment) {
        if (archive.origin() == Archive.Origin.MODS && SpecialArchives.withheld(archive)) {
            return Claim.own(SpecialArchives.OWNER);
        }
        return archive.origin() == Archive.Origin.MODS && attribute(archive, TRANSFORMS) != null
                ? Claim.own("jarmodagent-transforms") : Claim.none();
    }

    @Override
    public void configure(AdapterContext context) {
        List<Archive> claimed = new ArrayList<>(context.claimed());
        if (claimed.isEmpty()) {
            return;
        }
        Translation names = new Translation(context);
        List<Archive> special = new ArrayList<>();
        for (Archive archive : claimed) {
            if (SpecialArchives.withheld(archive)) {
                special.add(archive);
            }
        }
        claimed.removeAll(special);
        try {
            Path agentJar = agentJar(context);
            if (!special.isEmpty()) {
                SpecialArchives.start(context, special, agentJar, names);
            }
            if (!claimed.isEmpty()) {
                apply(context, claimed, agentJar, names);
            }
        } catch (IOException error) {
            throw context.diagnostics().fatal("jarmodagent.io", "transforms", error.toString());
        }
    }

    private void apply(AdapterContext context, List<Archive> claimed, Path agentJar, Translation names)
            throws IOException {
        Refmap refmap = new Refmap();
        Map<String, Archive> owners = new HashMap<>();
        List<String> transformers = new ArrayList<>();
        for (Archive archive : claimed) {
            for (String file : list(attribute(archive, REFMAPS))) {
                refmap.add(new String(archive.read(file), StandardCharsets.UTF_8));
            }
            for (String file : list(attribute(archive, TRANSFORMS))) {
                for (String line : new String(archive.read(file), StandardCharsets.UTF_8).split("\n")) {
                    String name = line.trim().replace('.', '/');
                    if (!name.isEmpty() && !name.startsWith("#")) {
                        transformers.add(name);
                        owners.put(name, archive);
                    }
                }
            }
            if (attribute(archive, INITIALIZERS) != null) {
                context.diagnostics().report(Severity.WARNING, "jarmodagent.initializers", archive.fileName(),
                        "the archive names agent initializers; the adapter does not run them");
            }
        }
        List<Archive> sources = sources(context, claimed);
        AgentLibrary library = new AgentLibrary(agentJar, name -> {
            byte[] bytes = find(sources, name + ".class");
            byte[] mapped = owners.containsKey(name) && bytes != null ? refmap.apply(bytes) : null;
            if (bytes == null) {
                bytes = names.gameClass(name);
            }
            return mapped != null ? mapped : bytes != null ? bytes : platformClass(name);
        });
        for (String transformer : transformers) {
            library.addTransformer(transformer);
            context.diagnostics().log(Severity.INFO, "transformer " + transformer + " from "
                    + owners.get(transformer).fileName());
        }
        Set<String> targets = new java.util.TreeSet<>();
        for (String target : library.targets()) {
            targets.add(names.runtimeName(target));
        }
        context.diagnostics().log(Severity.INFO, "targets " + targets);
        context.transforms().register("transforms", ClassTransform.Phase.PATCH, names.priority(0), ClassTransform.Scope.ANY,
                targets, names.runtime(library::transform));
        for (Archive archive : claimed) {
            context.classPath().add(names.classPath(archive));
        }
        officialReflection(context, claimed, names);
        TreeMap<String, byte[]> callback = new TreeMap<>();
        callback.put(AgentLibrary.CALLBACK, entry(agentJar, AgentLibrary.CALLBACK));
        context.classPath().add(context.derive("jarmodagent-callback.jar", callback));
    }

    /** Their own code names the game in official names, as a jar-mod's does (FrontViewMod's {@code Thread.target}). */
    private static void officialReflection(AdapterContext context, List<Archive> claimed, Translation names) {
        ClassTransform reflection = context.mappings().reflectionNames("official");
        if (reflection == null) {
            return;
        }
        Set<String> own = new java.util.TreeSet<>();
        for (Archive archive : claimed) {
            for (String entry : archive.entries()) {
                if (entry.endsWith(".class")) {
                    own.add(names.runtimeName(entry.substring(0, entry.length() - 6)));
                }
            }
        }
        context.transforms().register("reflection-names", ClassTransform.Phase.PATCH, 0, ClassTransform.Scope.MOD,
                own, reflection);
    }

    /** The archives a transformer or a target class is read from: the transform archives, then the jar-mods, last first. */
    private static List<Archive> sources(AdapterContext context, List<Archive> claimed) {
        List<Archive> out = new ArrayList<>(claimed);
        List<Archive> jarMods = new ArrayList<>();
        for (Archive archive : context.archives()) {
            if (archive.origin() == Archive.Origin.JARMODS) {
                jarMods.add(0, archive);
            }
        }
        out.addAll(jarMods);
        return out;
    }

    private static byte[] find(List<Archive> archives, String entry) {
        for (Archive archive : archives) {
            if (archive.has(entry)) {
                try {
                    return archive.read(entry);
                } catch (IOException error) {
                    throw new IllegalStateException(archive.fileName() + "!" + entry, error);
                }
            }
        }
        return null;
    }

    /** A JDK or library class file, for the transform library's class hierarchy. */
    private static byte[] platformClass(String name) {
        ClassLoader own = JarModAgentAdapter.class.getClassLoader();
        try (InputStream in = own == null ? null : own.getResourceAsStream(name + ".class")) {
            return in == null ? null : drain(in);
        } catch (IOException error) {
            return null;
        }
    }

    /**
     * The player's JarModAgent archive: the {@code jarmodagent.jar} setting (relative to the game
     * directory), else the one {@code JarModAgent*.jar} in the game directory, as the original launch
     * names it in its {@code -javaagent} argument.
     */
    private static Path agentJar(AdapterContext context) throws IOException {
        Path gameDir = context.environment().gameDir();
        String setting = context.environment().property("jarmodagent.jar", null);
        if (setting != null) {
            Path explicit = gameDir.resolve(setting).normalize();
            if (!Files.isRegularFile(explicit)) {
                throw context.diagnostics().fatal("jarmodagent.no-agent", setting, "jarmodagent.jar names no file");
            }
            return explicit;
        }
        List<Path> found = new ArrayList<>();
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(gameDir, "JarModAgent*.jar")) {
            for (Path path : stream) {
                found.add(path);
            }
        }
        if (found.size() != 1) {
            throw context.diagnostics().fatal("jarmodagent.no-agent", gameDir.toString(), found.isEmpty()
                    ? "transform archives need the player's JarModAgent archive in the game directory"
                    : "several JarModAgent archives " + found + "; set jarmodagent.jar");
        }
        return found.get(0);
    }

    static String attribute(Archive archive, String name) {
        if (!archive.has("META-INF/MANIFEST.MF")) {
            return null;
        }
        try {
            Attributes main = new Manifest(new ByteArrayInputStream(archive.read("META-INF/MANIFEST.MF")))
                    .getMainAttributes();
            return main.getValue(name);
        } catch (IOException error) {
            return null;
        }
    }

    private static List<String> list(String value) {
        List<String> out = new ArrayList<>();
        if (value != null) {
            for (String part : value.split("[,\\s]+")) {
                if (!part.isEmpty()) {
                    out.add(part);
                }
            }
        }
        return out;
    }

    private static byte[] entry(Path jar, String name) throws IOException {
        try (java.util.zip.ZipFile zip = new java.util.zip.ZipFile(jar.toFile())) {
            java.util.zip.ZipEntry entry = zip.getEntry(name);
            if (entry == null) {
                throw new IOException(jar + " has no " + name);
            }
            try (InputStream in = zip.getInputStream(entry)) {
                return drain(in);
            }
        }
    }

    private static byte[] drain(InputStream in) throws IOException {
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        for (int n = in.read(buffer); n >= 0; n = in.read(buffer)) {
            out.write(buffer, 0, n);
        }
        return out.toByteArray();
    }
}
