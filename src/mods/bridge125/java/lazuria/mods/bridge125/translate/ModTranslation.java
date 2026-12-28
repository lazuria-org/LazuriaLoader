package lazuria.mods.bridge125.translate;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SortedMap;
import java.util.SortedSet;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Function;
import lazuria.api.Mappings;
import lazuria.mods.bridge125.jar125.Game125;
import lazuria.mods.bridge125.sites.TextureUnits;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.commons.Remapper;

/**
 * One 1.2.5 mod archive translated for Beta 1.7.3: every class is first checked
 * ({@link ReferenceCheck}), then, when nothing is refused, rewritten into runtime names. An optional
 * integration with a mod that is not installed is left out ({@link Optional125}). Resources
 * are kept as they are. The result is a pure function of the archive, the mappings and the game.
 */
public final class ModTranslation {
    /**
     * The 1.2.5 {@code BaseMod} callbacks the bridge does not call yet. A mod class that overrides
     * one is refused: its behaviour would silently be missing. ({@code receiveCustomPacket},
     * {@code serverConnect} and {@code serverDisconnect} are called on a guest of a Lazuria host; Lazuria's chat is
     * Beta's, so a mod's chat packet is never received.)
     */
    static final Set<String> UNBRIDGED_CALLBACKS = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
            "receiveChatPacket")));

    /** The translated entries, the archive's 1.2.5 mod classes, and the problems that refuse it. */
    public static final class Result {
        public final SortedMap<String, byte[]> entries;
        public final List<String> modClasses;
        public final SortedSet<String> problems;
        /** The 1.2.5-only game classes and constant holders the archive reaches, translated, by entry. */
        public final SortedMap<String, byte[]> game125 = new TreeMap<>();
        /** The constant holders among them (runtime names): the adapter builds each before the mods load. */
        public final SortedSet<String> content = new TreeSet<>();
        /** The 1.2.5 fields of the game classes FML's reflection helper is handed ({@link Fml#fields}). */
        public final List<String> fields = new ArrayList<>();
        /** Forge's added game methods the bridge carries out, for {@code api/era/ForgeMethods} ({@link Fml#methods}). */
        public final List<String> methods = new ArrayList<>();
        /** What the translated 1.2.5 classes lack, which stops the game where it runs ({@link Stops125}). */
        public final SortedSet<String> stops = new TreeSet<>();
        /** The archive's optional integration classes left out, as Forge 1.2.5 never loads them ({@link Optional125}). */
        public final SortedSet<String> unloaded = new TreeSet<>();

        Result(SortedMap<String, byte[]> entries, List<String> modClasses, SortedSet<String> problems) {
            this.entries = entries;
            this.modClasses = modClasses;
            this.problems = problems;
        }
    }

    private ModTranslation() {
    }

    /**
     * @param entries the archive's entries (class files in 1.2.5 names)
     * @param modClasses the root {@code mod_*} classes with the 1.2.5 {@code BaseMod} shape
     * @param tiny the 1.2.5 Calamus gen2 file
     * @param side {@code clientOfficial} or {@code serverOfficial}
     * @param game a runtime game class's bytes, or {@code null}
     * @param api a class of the bridge's ModLoader API by its runtime name, or {@code null}
     */
    public static Result translate(SortedMap<String, byte[]> entries, List<String> modClasses, InputStream tiny,
            String side, Mappings mappings, Function<String, byte[]> game, Function<String, byte[]> api)
            throws IOException {
        return translate(entries, java.util.Collections.<String, byte[]>emptyMap(), modClasses, tiny, side, mappings,
                game, api);
    }

    /**
     * {@link #translate(SortedMap, List, InputStream, String, Mappings, Function, Function)} with the
     * classes of the other 1.2.5 archives beside it ({@code others}, by 1.2.5 name), which its classes
     * may name: they are checked and translated with their own archive. A class of this archive hides
     * another archive's class of the same name.
     */
    public static Result translate(SortedMap<String, byte[]> entries, Map<String, byte[]> others,
            List<String> modClasses, InputStream tiny, String side, Mappings mappings, Function<String, byte[]> game,
            Function<String, byte[]> api) throws IOException {
        return translate(entries, others, modClasses, tiny, side, mappings, game, api, Game125.absent("<none>"));
    }

    /**
     * {@link #translate(SortedMap, Map, List, InputStream, String, Mappings, Function, Function)} with the
     * player's 1.2.5 JAR, out of which the 1.2.5-only game classes and constants the archive reaches are
     * checked and translated with it ({@link Result#game125}).
     */
    public static Result translate(SortedMap<String, byte[]> entries, Map<String, byte[]> others,
            List<String> modClasses, InputStream tiny, String side, Mappings mappings, Function<String, byte[]> game,
            Function<String, byte[]> api, Game125 game125) throws IOException {
        Map<String, byte[]> classes = new TreeMap<>();
        for (Map.Entry<String, byte[]> e : entries.entrySet()) {
            if (e.getKey().endsWith(".class") && !e.getKey().startsWith("META-INF/")) {
                classes.put(e.getKey().substring(0, e.getKey().length() - 6), e.getValue());
            }
        }
        Era125Names names = new Era125Names(tiny, side, mappings, game,
                n -> classes.containsKey(n) ? classes.get(n) : others.get(n), game125);
        names.api(api);
        Map<String, SortedSet<String>> found = new TreeMap<>();
        for (Map.Entry<String, byte[]> e : classes.entrySet()) {
            found.put(e.getKey(), new TreeSet<>());
            new ClassReader(e.getValue()).accept(new ReferenceCheck(names, game, api, found.get(e.getKey())), 0);
        }
        SortedSet<String> unloaded = Optional125.unloaded(classes, others, modClasses, found);
        SortedSet<String> problems = new TreeSet<>();
        for (Map.Entry<String, SortedSet<String>> e : found.entrySet()) {
            if (!unloaded.contains(e.getKey())) {
                problems.addAll(e.getValue());
            }
        }
        classes.keySet().removeAll(unloaded);
        SortedSet<String> reached = Reach125.closure(names, classes.values());
        Map<String, SortedSet<String>> lacks = new TreeMap<>();
        for (String name : reached) {
            lacks.put(name, new TreeSet<>());
            new ClassReader(names.archiveBytes(name)).accept(new ReferenceCheck(names, game, api, lacks.get(name)), 0);
        }
        if (!game125.present() && !modClasses.isEmpty() && problems.toString().contains("bridge125.missing-")) {
            problems.add("bridge125.client-jar\t" + modClasses.get(0) + "\t" + game125.missing());
        }
        for (String mod : modClasses) {
            for (String callback : overridden(classes, mod)) {
                problems.add("bridge125.unbridged\t" + mod + "\toverrides the BaseMod callback " + callback
                        + ", which the 1.2.5 bridge does not call yet");
            }
        }
        List<String> fields = Fml.fields(names, game, classes.values(), game125, problems);
        SortedMap<String, byte[]> out = new TreeMap<>();
        if (!problems.isEmpty()) {
            return new Result(out, modClasses, problems);
        }
        Remapper remapper = remapper(names);
        for (Map.Entry<String, byte[]> e : entries.entrySet()) {
            String name = e.getKey().substring(0, Math.max(0, e.getKey().length() - 6));
            if (unloaded.contains(name)) {
                continue;
            }
            if (!classes.containsKey(name)) {
                out.put(e.getKey(), e.getValue());
                continue;
            }
            out.put(names.runtimeClass(name) + ".class", rewrite(names, remapper, e.getValue(), null));
        }
        Result result = new Result(out, modClasses, problems);
        result.fields.addAll(fields);
        result.methods.addAll(Fml.methods(names));
        result.unloaded.addAll(unloaded);
        for (String name : reached) {
            String runtime = names.runtimeClass(name);
            result.stops.addAll(lacks.get(name));
            Set<String> never = new TreeSet<>();
            for (String lack : lacks.get(name)) {
                if (lack.startsWith("bridge125.unhooked\t")) {
                    never.add(lack.split("\t", 3)[2]);
                }
            }
            if (Era125Members.lifted(names, org.objectweb.asm.Type.getObjectType(name)).getInternalName().equals("abn")) {
                never.clear(); // a 1.2.5-only biome: Beta's worlds never hold one, so Beta never asks what it overrides
            }
            byte[] bytes = TextureUnits.begun(name, names.archiveBytes(name));
            result.game125.put(runtime + ".class", rewrite(names, remapper, bytes, new Stops125(null, names, game, api,
                    never)));
            if (name.startsWith(Content125.PREFIX)) {
                result.content.add(runtime);
            }
        }
        return result;
    }

    /** The class in runtime names; a translated 1.2.5 class first through its {@link Stops125}. */
    private static byte[] rewrite(Era125Names names, Remapper remapper, byte[] bytes, Stops125 stops) {
        ClassWriter writer = new ClassWriter(0);
        ClassVisitor chain = new Redirects(names, new ClassRemapper(OverrideAdapters.wrap(names, bytes, writer),
                remapper));
        if (stops == null && BlockSearches.shared()) {
            chain = new BlockSearches(new FixedItemAsks(names, new OwnFileAsks(new MovedNameAsks(chain))));
        }
        new ClassReader(bytes).accept(stops == null ? new BetaStandIns(new OwnEnchantments(new StaticMaps(chain))) : stops.into(chain), 0);
        return writer.toByteArray();
    }

    /** Game members a mod class names or overrides take their Beta names; the rest keep theirs. */
    private static Remapper remapper(Era125Names names) {
        return new Remapper(Opcodes.ASM9) {
            @Override
            public String map(String internalName) {
                return names.runtimeClass(internalName);
            }

            @Override
            public String mapMethodName(String owner, String name, String descriptor) {
                if (name.startsWith("<")) {
                    return name;
                }
                Era125Names.Member member = names.resolve(owner, name, descriptor, true);
                return member == null ? name : names.runtime(member, true)[1];
            }

            @Override
            public String mapFieldName(String owner, String name, String descriptor) {
                Era125Names.Member member = names.resolve(owner, name, descriptor, false);
                return member == null ? name : names.runtime(member, false)[1];
            }
        };
    }

    /** The callbacks a mod class or one of its parents in the archive overrides. */
    private static List<String> overridden(Map<String, byte[]> classes, String mod) {
        List<String> out = new ArrayList<>();
        String type = mod;
        for (int depth = 0; classes.containsKey(type) && depth < 64; depth++) {
            ClassReader reader = new ClassReader(classes.get(type));
            type = reader.getSuperName();
            declared(reader, out);
        }
        return out;
    }

    private static void declared(ClassReader reader, List<String> out) {
        reader.accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public MethodVisitor visitMethod(int access, String name, String desc, String signature,
                    String[] exceptions) {
                if (UNBRIDGED_CALLBACKS.contains(name) && !out.contains(name)) {
                    out.add(name);
                }
                return null;
            }
        }, ClassReader.SKIP_CODE);
    }
}
