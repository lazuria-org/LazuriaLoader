package lazuria.core.mapping;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Function;
import lazuria.core.archive.Jars;
import lazuria.core.discovery.ArchiveFile;
import lazuria.api.Archive;
import lazuria.api.ClassTransform;
import lazuria.api.Mappings;
import lazuria.api.RemapHook;

/**
 * The core's {@link Mappings}. {@code official} is an alias of the side's official namespace;
 * game class parents come from the runtime class files, renamed back to the source namespace.
 */
public final class RuntimeMappings implements Mappings {
    private final MappingModel model = new MappingModel("intermediary");
    private final String runtime;
    private final String official;
    private final Function<String, byte[]> gameBytes;
    private final Path cacheDir;
    private final Map<String, List<RemapHook>> hooks = new HashMap<>();
    private final Map<String, Names> names = new HashMap<>();

    public RuntimeMappings(String runtime, String official, Function<String, byte[]> gameBytes, Path cacheDir) {
        this.runtime = runtime;
        this.official = official;
        this.gameBytes = gameBytes;
        this.cacheDir = cacheDir;
    }

    private String ns(String namespace) {
        return "official".equals(namespace) ? official : namespace;
    }

    @Override
    public String runtimeNamespace() {
        return runtime;
    }

    @Override
    public List<String> namespaces() {
        List<String> out = new ArrayList<>(model.namespaces());
        out.add("official");
        java.util.Collections.sort(out);
        return out;
    }

    @Override
    public String mapClass(String from, String name) {
        return model.mapClassName(ns(from), runtime, name);
    }

    @Override
    public String mapField(String from, String owner, String name, String descriptor) {
        return names(from, null).mapField(owner, name, descriptor);
    }

    @Override
    public String mapMethod(String from, String owner, String name, String descriptor) {
        return names(from, null).mapMethod(owner, name, descriptor);
    }

    @Override
    public String mapDescriptor(String from, String descriptor) {
        return DescriptorMapper.map(descriptor, n -> mapClass(from, n));
    }

    @Override
    public String unmapClass(String to, String runtimeName) {
        return model.mapClassName(runtime, ns(to), runtimeName);
    }

    @Override
    public synchronized Archive remap(Archive archive, String from) throws IOException {
        String source = ns(from);
        Path cached = cacheDir.resolve("remap").resolve(archive.sha256() + "-" + source + "-" + runtime + ".jar");
        TreeMap<String, byte[]> entries = new TreeMap<>();
        for (String entry : archive.entries()) {
            entries.put(entry, archive.read(entry));
        }
        Names archiveNames = names(from, name -> entries.get(name + ".class"));
        List<RemapHook> list = hooks.getOrDefault(from, new ArrayList<>());
        TreeMap<String, byte[]> out = ArchiveRemap.remap(entries, archiveNames,
                (path, bytes) -> chain(list, path, bytes, true), (name, bytes) -> chain(list, name, bytes, false));
        List<String> order = new ArrayList<>();
        for (String entry : archive.entryOrder()) {
            boolean isClass = entry.endsWith(".class") && !entry.startsWith("META-INF/");
            order.add(isClass ? archiveNames.mapClass(entry.substring(0, entry.length() - 6)) + ".class" : entry);
        }
        Jars.write(cached, out, order);
        return new ArchiveFile(archive.fileName() + "@" + source + ">" + runtime, cached,
                Jars.sha256(Files.readAllBytes(cached)), Archive.Origin.DERIVED, archive.order(), out, archive, order);
    }

    private byte[] chain(List<RemapHook> list, String name, byte[] bytes, boolean resource) {
        byte[] current = bytes;
        for (RemapHook hook : list) {
            byte[] next = resource ? hook.resource(name, current, this) : hook.afterClass(name, current, this);
            current = next == null ? current : next;
        }
        return current == bytes ? null : current;
    }

    @Override
    public synchronized void addTiny(InputStream tinyV2, String from, String to) throws IOException {
        model.read(tinyV2);
        names.clear();
    }

    /**
     * The name a game member declared in {@code runtimeOwner} has in namespace {@code to}, or
     * {@code null} when the mappings do not list it. {@code runtimeDescriptor} is the member's
     * runtime descriptor; fields are found by name alone.
     */
    public String memberName(String to, String runtimeOwner, String name, String runtimeDescriptor, boolean method) {
        MappingModel.ClassEntry entry = model.classNamed(runtime, runtimeOwner);
        if (entry == null) {
            return null;
        }
        String pivot = model.pivot();
        MappingModel.MemberEntry member = method
                ? model.member(entry, runtime, name, DescriptorMapper.map(runtimeDescriptor,
                        n -> model.mapClassName(runtime, pivot, n)), true)
                : model.field(entry, runtime, name);
        return member == null ? null : member.name(ns(to));
    }

    /** One class file from a namespace to runtime names, its own members resolved through its supertypes. */
    public byte[] remapClass(String from, byte[] bytes) {
        String name = new org.objectweb.asm.ClassReader(bytes).getClassName();
        Names classNames = names(from, n -> n.equals(name) ? bytes : null);
        return ArchiveRemap.remapClass(bytes, new TreeRemapper(classNames));
    }

    /**
     * One runtime class file to namespace {@code to}, the counterpart of {@link #remapClass}: code
     * written against {@code to} names (the generated hook patches) edits it there, then maps it
     * back. Unchanged when {@code to} is the runtime namespace.
     */
    @Override
    public byte[] toNamespace(String to, byte[] runtimeBytes) {
        if (ns(to).equals(runtime)) {
            return runtimeBytes;
        }
        String name = new org.objectweb.asm.ClassReader(runtimeBytes).getClassName();
        List<Hierarchy.Source> sources = new ArrayList<>();
        sources.add(Hierarchy.bytes(n -> n.equals(name) ? runtimeBytes : null));
        sources.add(Hierarchy.bytes(gameBytes));
        Names back = new Names(model, runtime, ns(to), new Hierarchy(sources));
        return ArchiveRemap.remapClass(runtimeBytes, new TreeRemapper(back));
    }

    @Override
    public byte[] fromNamespace(String from, byte[] classFile) {
        return ns(from).equals(runtime) ? classFile : remapClass(from, classFile);
    }

    @Override
    public ClassTransform reflectionNames(String from) {
        boolean same = runtime.equals(official) || runtime.equals("official");
        // under the official names too, on a Java that hides what the mods look for (ModLoader's Field.modifiers)
        return "official".equals(from) && (!same || ReflectNames.STAND_INS) ? new ReflectRedirect() : null;
    }

    @Override
    public synchronized void addRemapHook(String from, RemapHook hook) {
        hooks.computeIfAbsent(from, k -> new ArrayList<>()).add(hook);
    }

    /** Names from a namespace to the runtime one; {@code extra} supplies classes outside the game. */
    private synchronized Names names(String from, Function<String, byte[]> extra) {
        String source = ns(from);
        if (extra == null && names.containsKey(source)) {
            return names.get(source);
        }
        List<Hierarchy.Source> sources = new ArrayList<>();
        if (extra != null) {
            sources.add(Hierarchy.bytes(extra));
        }
        sources.add(Hierarchy.translated(gameBytes, n -> model.mapClassName(source, runtime, n),
                n -> model.mapClassName(runtime, source, n)));
        Names built = new Names(model, source, runtime, new Hierarchy(sources));
        if (extra == null) {
            names.put(source, built);
        }
        return built;
    }
}
