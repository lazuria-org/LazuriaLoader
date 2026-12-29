package lazuria.mods.jarmod;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;
import lazuria.api.Adapter;
import lazuria.api.AdapterContext;
import lazuria.api.Archive;
import lazuria.api.Claim;
import lazuria.api.ClassTransform;
import lazuria.api.Environment;
import lazuria.api.Mappings;
import lazuria.api.Severity;

/**
 * Jar-mods: the archives {@code jarmods.list} names, in install order, the player's own ModLoader,
 * ModLoaderMP and Forge included. Their effective classes ({@link ClassPrecedence}) are remapped
 * together from official names; copies of game classes (the classes the host says are the game's
 * own, {@link AdapterContext#gameClassBytes}) replace those classes ({@code REPLACE}),
 * and so do copies of classes the loader itself ships (the server's ModLoader API), so the
 * player's own class runs; other classes join the class path ahead of mods, stored in the order
 * MultiMC's merged JAR has them ({@link #mergeOrder}), and report that archive, copied to the
 * game directory, as their code source ({@link JarModSource}), as in a merged-JAR launch. Their reflective
 * lookups of official names go through the mappings.
 */
public final class JarModAdapter implements Adapter {
    @Override
    public String id() {
        return "jarmod";
    }

    @Override
    public int priority() {
        return 100;
    }

    @Override
    public Claim classify(Archive archive, Environment environment) {
        return archive.origin() == Archive.Origin.JARMODS ? Claim.own("jar-mod") : Claim.none();
    }

    @Override
    public void configure(AdapterContext context) {
        List<Archive> jarMods = new ArrayList<>(context.claimed());
        if (jarMods.isEmpty()) {
            return;
        }
        try {
            apply(context, jarMods);
        } catch (IOException error) {
            throw context.diagnostics().fatal("jarmod.io", "jar-mods", error.toString());
        }
    }

    private void apply(AdapterContext context, List<Archive> jarMods) throws IOException {
        boolean modsPriority = !"off".equals(context.environment().property("jarmod.mods-priority", "on"));
        List<Archive> mods = new ArrayList<>();
        for (Archive archive : context.archives()) {
            // a 1.2.5 archive's classes run translated under the bridge's names, never as a classic mods/ copy
            if (modsPriority && archive.origin() == Archive.Origin.MODS
                    && !"bridge-1.2.5".equals(context.ownerOf(archive))) {
                mods.add(archive);
            }
        }
        Mappings mappings = context.mappings();
        ClassPrecedence precedence = new ClassPrecedence(jarMods, mods,
                n -> context.gameClassBytes(mappings.mapClass("official", n)) != null);
        for (String line : precedence.ambiguous) {
            context.diagnostics().report(Severity.WARNING, "jarmod.ambiguous", line,
                    "several mods/ archives hold this class and no jar-mod does; the first in name order loads");
        }
        TreeMap<String, byte[]> merged = new TreeMap<>();
        for (String entry : precedence.winners.navigableKeySet()) {
            merged.put(entry, precedence.winners.get(entry).bytes);
        }
        Archive remapped = mappings.remap(context.derive("jarmods-official.jar", merged), "official");
        TreeMap<String, byte[]> replacements = new TreeMap<>();
        TreeMap<String, byte[]> added = new TreeMap<>();
        for (String entry : remapped.entries()) {
            byte[] bytes = remapped.read(entry);
            String name = entry.endsWith(".class") ? entry.substring(0, entry.length() - 6) : null;
            if (name != null && context.gameClassBytes(name) != null) {
                replacements.put(name, bytes);
                context.diagnostics().log(Severity.INFO, "replace " + name);
            } else if (name != null && shipped(entry)) {
                replacements.put(name, bytes);
                context.diagnostics().report(Severity.INFO, "jarmod.shadows-loader", name,
                        "the jar-mod's copy replaces the class the loader ships");
            } else {
                added.put(entry, bytes);
            }
        }
        context.transforms().register("overlay", ClassTransform.Phase.REPLACE, 0, ClassTransform.Scope.GAME,
                replacements.navigableKeySet(), (name, bytes) -> replacements.get(name));
        TreeMap<String, byte[]> definitions = definitions(precedence, mappings, context);
        if (!definitions.isEmpty()) {
            context.transforms().register("priority-definitions", ClassTransform.Phase.REPLACE, 0,
                    ClassTransform.Scope.MOD, definitions.navigableKeySet(), (name, bytes) -> definitions.get(name));
        }
        java.nio.file.Path source = context.environment().gameDir().resolve("lazuria-jarmods.jar");
        java.util.Map<String, java.net.URL> files = JarModResources.differing(added, JarModAdapter.class.getClassLoader(),
                source.toUri().toURL()); // before the jar-mods' own archive joins the class path
        JarModResources.register(context, files, replacements.navigableKeySet());
        Archive addedArchive = context.derive("jarmods-added.jar", added, remapped, mergeOrder(jarMods, mappings));
        context.classPath().add(addedArchive);
        java.nio.file.Files.copy(addedArchive.path(), source, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        java.util.Set<String> jarModClasses = new java.util.TreeSet<>(replacements.navigableKeySet());
        jarModClasses.addAll(classNames(added));
        context.transforms().register("code-source", ClassTransform.Phase.PATCH, 0, ClassTransform.Scope.ANY,
                jarModClasses, JarModSource::transform);
        JarModSource.locate(source.toUri().toURL(), jarModClasses);
        java.util.Set<String> own = new java.util.HashSet<>(classNames(added));
        java.util.Set<String> modClasses = new java.util.TreeSet<>();
        for (Archive archive : context.archives()) {
            if (archive.origin() == Archive.Origin.MODS) {
                indexMod(archive, context.ownerOf(archive), mappings, name -> context.gameClassBytes(name) != null,
                        modClasses, own);
            }
        }
        // A screen in a plain ModLoader archive needs the same guest input as one in the merged JAR.
        context.events().on("hosting.classic-class", 0, e -> e.result(own.contains(((String) e.arg(0)).replace('.', '/'))));
        modClasses.removeAll(jarModClasses);
        context.transforms().register("code-source-mods", ClassTransform.Phase.PATCH, 0, ClassTransform.Scope.ANY,
                modClasses, JarModSource::transformMod);
        java.util.List<java.nio.file.Path> elsewhere = new java.util.ArrayList<>();
        for (Archive archive : context.archives()) {
            boolean bridge125 = archive.origin() == Archive.Origin.MODS && "bridge-1.2.5".equals(context.ownerOf(archive));
            if (bridge125 || archive.origin() == Archive.Origin.JARMODS && archive.path().toAbsolutePath().normalize()
                    .startsWith(context.environment().modsDir().toAbsolutePath().normalize())) {
                elsewhere.add(archive.path());
            }
        }
        if (BlockedMods.carry(elsewhere)) {
            context.transforms().register("blocked-mods", ClassTransform.Phase.PATCH, 0, ClassTransform.Scope.ANY,
                    java.util.Collections.singleton("ModLoader"), BlockedMods::transform);
        }
        ClassTransform reflection = mappings.reflectionNames("official");
        if (reflection != null) {
            context.transforms().register("reflection-names", ClassTransform.Phase.PATCH, 0,
                    ClassTransform.Scope.GAME, replacements.navigableKeySet(), reflection);
            context.transforms().register("reflection-names-added", ClassTransform.Phase.PATCH, 0,
                    ClassTransform.Scope.MOD, classNames(added), reflection);
        }
    }

    /**
     * The classes outside the game that a jar-mod and one {@code mods/} archive both hold: the
     * class path serves the jar-mod's copy as the resource (the merged JAR's), and the
     * {@code mods/} copy is what gets defined, as the jar-mod agent's priority class path does.
     * Keyed by runtime name.
     */
    private static TreeMap<String, byte[]> definitions(ClassPrecedence precedence, Mappings mappings,
            AdapterContext context) throws IOException {
        TreeMap<String, byte[]> official = new TreeMap<>();
        for (String entry : precedence.definitions.navigableKeySet()) {
            official.put(entry, precedence.definitions.get(entry).bytes);
        }
        TreeMap<String, byte[]> out = new TreeMap<>();
        if (official.isEmpty()) {
            return out;
        }
        Archive remapped = mappings.remap(context.derive("jarmods-definitions-official.jar", official), "official");
        for (String entry : remapped.entries()) {
            if (entry.endsWith(".class")) {
                out.put(entry.substring(0, entry.length() - 6), remapped.read(entry));
                context.diagnostics().log(Severity.INFO, "define from mods/ " + entry);
            }
        }
        return out;
    }

    /**
     * The order MultiMC's merged JAR stores entries in: the last jar-mod's entries first, each
     * archive in its own stored order, an entry already taken skipped; in runtime names. A
     * ModLoader that walks its own archive finds its mods in this order.
     */
    static List<String> mergeOrder(List<Archive> jarMods, Mappings mappings) {
        java.util.LinkedHashSet<String> order = new java.util.LinkedHashSet<>();
        for (int i = jarMods.size() - 1; i >= 0; i--) {
            for (String entry : jarMods.get(i).entryOrder()) {
                boolean isClass = entry.endsWith(".class") && !entry.startsWith("META-INF/");
                order.add(isClass ? mappings.mapClass("official", entry.substring(0, entry.length() - 6)) + ".class"
                        : entry);
            }
        }
        return new ArrayList<>(order);
    }

    static void indexMod(Archive archive, String owner, Mappings mappings, java.util.function.Predicate<String> game,
            java.util.Set<String> modClasses, java.util.Set<String> classic) {
        for (String entry : archive.entries()) {
            if (entry.endsWith(".class") && !entry.startsWith("META-INF/")) {
                String name = mappings.mapClass("official", entry.substring(0, entry.length() - 6));
                modClasses.add(name);
                if ("modloader".equals(owner) && !game.test(name)) {
                    classic.add(name);
                }
            }
        }
    }

    private static List<String> classNames(TreeMap<String, byte[]> entries) {
        List<String> out = new ArrayList<>();
        for (String entry : entries.navigableKeySet()) {
            if (entry.endsWith(".class") && !entry.startsWith("META-INF/")) {
                out.add(entry.substring(0, entry.length() - 6));
            }
        }
        return out;
    }

    /** Whether the loader's own archive holds this entry: a class the host loads before any jar-mod. */
    private static boolean shipped(String entry) {
        ClassLoader own = JarModAdapter.class.getClassLoader();
        java.net.URL resource = own == null ? null : own.getResource(entry);
        java.net.URL self = JarModAdapter.class.getProtectionDomain().getCodeSource() == null ? null
                : JarModAdapter.class.getProtectionDomain().getCodeSource().getLocation();
        return resource != null && self != null && resource.toString().contains(self.getPath());
    }
}
