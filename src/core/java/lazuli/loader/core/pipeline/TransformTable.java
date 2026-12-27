package lazuli.loader.core.pipeline;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import lazuli.loader.core.archive.Jars;
import lazuli.loader.spi.ClassTransform;
import lazuli.loader.spi.LoaderException;
import lazuli.loader.spi.Transforms;

/** The transform pipeline: registration, the sealed game target set, and the run order. */
public final class TransformTable {
    private static final class Entry {
        final String adapter;
        final int adapterPriority;
        final String id;
        final ClassTransform.Phase phase;
        final int priority;
        final ClassTransform.Scope scope;
        final Set<String> targets;
        final ClassTransform transform;
        final long order;

        Entry(String adapter, int adapterPriority, String id, ClassTransform.Phase phase, int priority,
                ClassTransform.Scope scope, Set<String> targets, ClassTransform transform, long order) {
            this.adapter = adapter;
            this.adapterPriority = adapterPriority;
            this.id = id;
            this.phase = phase;
            this.priority = priority;
            this.scope = scope;
            this.targets = targets;
            this.transform = transform;
            this.order = order;
        }

        boolean sees(String name, boolean game) {
            boolean scoped = scope == ClassTransform.Scope.ANY
                    || (scope == ClassTransform.Scope.GAME) == game;
            return scoped && (targets == null || targets.contains(name));
        }
    }

    /** One change a transform made: {@code transform class sha256-in sha256-out}. */
    private final List<String> changes = new ArrayList<>();
    private final List<Entry> entries = new ArrayList<>();
    private boolean sealed;

    /**
     * The changes so far, copied under the table's lock: classes keep loading on other threads (a
     * mod's or the game's own) while the report reads them.
     */
    public synchronized List<String> changes() {
        return new ArrayList<>(changes);
    }

    /** The registration view one adapter gets. */
    public Transforms view(String adapter, int adapterPriority) {
        return (id, phase, priority, scope, targets, transform) -> add(new Entry(adapter, adapterPriority,
                id, phase, priority, scope, targets == null ? null : new HashSet<>(targets), transform,
                entries.size()));
    }

    private synchronized void add(Entry entry) {
        boolean game = entry.scope != ClassTransform.Scope.MOD;
        if (game && entry.targets == null && entry.phase != ClassTransform.Phase.OBSERVE) {
            throw new LoaderException("transform.untargeted", entry.adapter + "/" + entry.id
                    + " may change game classes and must list its targets");
        }
        if (sealed && game) {
            throw new LoaderException("transform.late", entry.adapter + "/" + entry.id + " after the seal");
        }
        entries.add(entry);
        Collections.sort(entries, (a, b) -> {
            int c = a.phase.compareTo(b.phase);
            c = c != 0 ? c : Integer.compare(a.priority, b.priority);
            c = c != 0 ? c : Integer.compare(a.adapterPriority, b.adapterPriority);
            return c != 0 ? c : Long.compare(a.order, b.order);
        });
    }

    /** Freezes the game targets; returns them sorted. */
    public synchronized Set<String> seal() {
        sealed = true;
        return gameTargets();
    }

    public synchronized Set<String> gameTargets() {
        TreeSet<String> out = new TreeSet<>();
        for (Entry entry : entries) {
            if (entry.scope != ClassTransform.Scope.MOD && entry.targets != null) {
                out.addAll(entry.targets);
            }
        }
        return out;
    }

    /** The run order, one line per transform. */
    public synchronized List<String> order() {
        List<String> out = new ArrayList<>();
        for (Entry entry : entries) {
            out.add(entry.phase + " " + entry.priority + " " + entry.adapter + "/" + entry.id + " " + entry.scope);
        }
        return out;
    }

    /** Runs every transform that sees the class; returns the result or {@code null} if unchanged. */
    public byte[] run(String name, byte[] bytes, boolean game) {
        return run(name, bytes, game, ClassTransform.Phase.REPLACE, ClassTransform.Phase.OBSERVE);
    }

    /**
     * Runs the {@link ClassTransform.Phase#REPLACE} transforms only: what a host applies when it
     * defines the class, before any other transformer sees it.
     */
    public byte[] replace(String name, byte[] bytes, boolean game) {
        return run(name, bytes, game, ClassTransform.Phase.REPLACE, ClassTransform.Phase.REPLACE);
    }

    /** Runs every phase after {@link ClassTransform.Phase#REPLACE}: the rest of the pipeline. */
    public byte[] afterReplace(String name, byte[] bytes, boolean game) {
        return run(name, bytes, game, ClassTransform.Phase.REMAP, ClassTransform.Phase.OBSERVE);
    }

    /** Whether a {@link ClassTransform.Phase#REPLACE} transform targets the class. */
    public synchronized boolean replaces(String name, boolean game) {
        for (Entry entry : entries) {
            if (entry.phase == ClassTransform.Phase.REPLACE && entry.sees(name, game)) {
                return true;
            }
        }
        return false;
    }

    private byte[] run(String name, byte[] bytes, boolean game, ClassTransform.Phase first, ClassTransform.Phase last) {
        List<Entry> snapshot;
        synchronized (this) {
            snapshot = new ArrayList<>(entries);
        }
        byte[] current = bytes;
        for (Entry entry : snapshot) {
            if (!entry.sees(name, game) || entry.phase.compareTo(first) < 0 || entry.phase.compareTo(last) > 0) {
                continue;
            }
            byte[] next = entry.transform.transform(name, current);
            if (next == null) {
                continue;
            }
            if (entry.phase == ClassTransform.Phase.OBSERVE || (entry.targets != null && !entry.targets.contains(name))) {
                throw new LoaderException("transform.undeclared", entry.adapter + "/" + entry.id + " changed " + name);
            }
            synchronized (this) {
                changes.add(entry.adapter + "/" + entry.id + " " + name + " " + Jars.sha256(current) + " "
                        + Jars.sha256(next));
            }
            current = next;
        }
        return current == bytes ? null : current;
    }
}
