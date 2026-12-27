package lazuria.core;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeMap;
import lazuria.core.archive.Jars;
import lazuria.core.hooks.SiteInfo;
import lazuria.core.mapping.RuntimeMappings;
import lazuria.api.Archive;
import lazuria.api.ClassTransform;
import lazuria.api.Lifecycle;
import lazuria.api.Side;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.tree.ClassNode;

/** Step 4: injects the sites that have listeners and puts queued archives on the class path. */
final class SiteInjector {
    private static final String[] LIFECYCLE = {Lifecycle.PRE_INIT, Lifecycle.INIT, Lifecycle.POST_INIT,
        Lifecycle.FINISHED};

    private final LoaderCore core;
    private final Set<String> injected = new HashSet<>();
    private boolean sealed;

    SiteInjector(LoaderCore core) {
        this.core = core;
    }

    String initSite() {
        return core.environment().side() == Side.SERVER ? Lifecycle.SERVER_STARTED : Lifecycle.CLIENT_STARTED;
    }

    boolean injected(String id) {
        return injected.contains(id);
    }

    boolean sealed() {
        return sealed;
    }

    void seal() throws IOException {
        boolean lifecycle = claimedAny();
        for (String id : LIFECYCLE) {
            lifecycle |= core.bus().hasListeners(id);
        }
        TreeMap<String, List<String>> byOwner = new TreeMap<>();
        Side side = core.environment().side();
        for (SiteInfo site : core.sites().sites()) {
            boolean wanted = core.bus().hasListeners(site.id) || (lifecycle && site.id.equals(initSite()));
            if (site.on(side) && wanted) {
                String owner = core.mappings().mapClass("intermediary", site.owner);
                byOwner.computeIfAbsent(owner, k -> new ArrayList<>()).add(site.id);
                injected.add(site.id);
                core.report().line("inject " + site.id + " into " + owner);
            }
        }
        for (String owner : byOwner.navigableKeySet()) {
            List<String> ids = byOwner.get(owner);
            core.transformTable().view("core", Integer.MIN_VALUE).register("hooks", ClassTransform.Phase.HOOKS, 0,
                    ClassTransform.Scope.GAME, Collections.singleton(owner), (name, bytes) -> patch(bytes, ids));
        }
        if (lazuria.core.mapping.ArrayCasts.needed()) { // any mod's: RedPower's marble for 1.2.5 is written so too
            core.transformTable().view("core", Integer.MIN_VALUE).register("array-casts", ClassTransform.Phase.PATCH, 0,
                    ClassTransform.Scope.MOD, null, (name, bytes) -> lazuria.core.mapping.ArrayCasts.transform(bytes));
        }
        core.bus().onLate(id -> {
            if (!injected.contains(id) && isSite(id)) {
                core.severe("event.late", id, "a listener was added after the seal; the site is not injected");
            }
        });
        materialize();
        core.transformTable().seal();
        sealed = true;
        // the class path is written: the archives' bytes leave the heap, a later read takes the file
        for (lazuria.core.discovery.ArchiveFile archive : core.archives()) {
            archive.release();
        }
        for (Archive archive : core.pendingClassPath()) {
            if (archive instanceof lazuria.core.discovery.ArchiveFile) {
                ((lazuria.core.discovery.ArchiveFile) archive).release();
            }
        }
    }

    /**
     * Whether an adapter owns a discovered archive. A modded boot always injects the side's init
     * site, where the core writes the registry snapshot and the per-class changes to the report; a
     * loader-neutral boot changes no game class.
     */
    private boolean claimedAny() {
        for (Archive archive : core.archives()) {
            String owner = core.ownerOf(archive);
            if (owner != null && !owner.equals("host")) {
                return true;
            }
        }
        return false;
    }

    private boolean isSite(String id) {
        for (SiteInfo site : core.sites().sites()) {
            if (site.id.equals(id)) {
                return true;
            }
        }
        return false;
    }

    /**
     * The generated patches name members in intermediary; under another runtime namespace the
     * class is mapped to intermediary, patched, and mapped back.
     */
    private byte[] patch(byte[] bytes, List<String> ids) {
        RuntimeMappings mappings = core.runtimeMappings();
        ClassNode node = new ClassNode();
        new ClassReader(mappings.toNamespace("intermediary", bytes)).accept(node, 0);
        for (String id : ids) {
            core.sites().apply(id, node);
        }
        ClassWriter writer = new ClassWriter(0);
        node.accept(writer);
        byte[] patched = writer.toByteArray();
        return mappings.runtimeNamespace().equals("intermediary") ? patched
                : mappings.remapClass("intermediary", patched);
    }

    private void materialize() throws IOException {
        List<Archive> pending = core.pendingClassPath();
        for (int i = 0; i < pending.size(); i++) {
            Archive archive = pending.get(i);
            TreeMap<String, byte[]> entries = new TreeMap<>();
            for (String entry : archive.entries()) {
                byte[] bytes = archive.read(entry);
                if (entry.endsWith(".class") && !entry.startsWith("META-INF/")) {
                    String name = entry.substring(0, entry.length() - 6);
                    byte[] changed = core.host().replacesAtDefinition()
                            ? core.transformTable().afterReplace(name, bytes, false)
                            : core.transformTable().run(name, bytes, false);
                    bytes = changed == null ? bytes : changed;
                }
                entries.put(entry, bytes);
            }
            Path out = core.environment().cacheDir().resolve("classpath")
                    .resolve(String.format("%03d-%s.jar", i, archive.sha256()));
            Jars.write(out, entries, archive.entryOrder());
            core.host().addToClassPath(out);
            core.report().line("classpath " + archive.fileName() + " as " + out.getFileName());
        }
    }
}
