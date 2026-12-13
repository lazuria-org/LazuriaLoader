package lazuli.loader.adapter.bridge125;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import lazuli.loader.spi.Mappings;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Type;

/**
 * One side's Minecraft 1.2.5 official names, joined to the running Beta 1.7.3 game through Calamus
 * gen2 intermediary: a class or member both versions share has one intermediary name, so a 1.2.5
 * name maps to intermediary through the 1.2.5 Calamus file, then to the runtime namespace through
 * the host's {@link Mappings}. Classes the mod archive defines keep their names; the 1.2.5
 * ModLoader API is relocated to the bridge's own classes ({@link #API}).
 *
 * <p>The 1.2.5 class hierarchy is not read from a 1.2.5 JAR: a shared game class's parents are
 * Beta's. A member 1.2.5 declares on a class Beta lacks is therefore never found, and the reference
 * check refuses it.
 */
public final class Era125Names {
    /** The relocated 1.2.5 ModLoader API, by its 1.2.5 name. */
    public static final Map<String, String> API;

    static {
        Map<String, String> api = new HashMap<>();
        api.put("BaseMod", "lazuli/loader/adapter/bridge125/api/BaseMod");
        api.put("ModLoader", "lazuli/loader/adapter/bridge125/api/ModLoader");
        API = Collections.unmodifiableMap(api);
    }

    /** Where the bridge's own 1.2.5 API classes live; the Forge 1.2.5 API keeps its package below it. */
    static final String API_ROOT = "lazuli/loader/adapter/bridge125/api/";

    /**
     * The bridge's name for a 1.2.5 API class: ModLoader's {@code BaseMod} and {@code ModLoader}, or
     * a class of the Forge 1.2.5 API ({@code forge/}) moved under {@link #API_ROOT}; else {@code null}.
     * Whether the bridge provides that class is a separate question.
     */
    public static String api(String name) {
        String exact = API.get(name);
        return exact != null ? exact : name.startsWith("forge/") ? API_ROOT + name : null;
    }

    /** A game member resolved to the class that declares it, in intermediary names. */
    public static final class Member {
        public final String owner;
        public final String name;
        public final String desc;

        Member(String owner, String name, String desc) {
            this.owner = owner;
            this.name = name;
            this.desc = desc;
        }
    }

    private final Map<String, String> toIntermediary = new HashMap<>();
    private final Map<String, String> fromIntermediary = new HashMap<>();
    /** Members by intermediary class, keyed {@code m:<1.2.5 name>:<intermediary desc>} or {@code f:<1.2.5 name>}. */
    private final Map<String, Map<String, String>> members = new HashMap<>();
    private final Mappings mappings;
    private final Function<String, byte[]> game;
    private final Function<String, byte[]> archive;

    /**
     * @param tiny the 1.2.5 Calamus gen2 file ({@code intermediary clientOfficial serverOfficial})
     * @param side {@code clientOfficial} or {@code serverOfficial}
     * @param game a runtime game class's bytes, or {@code null}
     * @param archive a mod archive class's bytes by its 1.2.5 name, or {@code null}
     */
    public Era125Names(InputStream tiny, String side, Mappings mappings, Function<String, byte[]> game,
            Function<String, byte[]> archive) throws IOException {
        this.mappings = mappings;
        this.game = game;
        this.archive = archive;
        BufferedReader reader = new BufferedReader(new InputStreamReader(tiny, StandardCharsets.UTF_8));
        String[] header = reader.readLine().split("\t");
        int column = java.util.Arrays.asList(header).indexOf(side) - 3;
        if (header.length < 5 || !"intermediary".equals(header[3]) || column < 1) {
            throw new IOException("not a 1.2.5 Calamus file with " + side);
        }
        Map<String, String> current = null;
        for (String line = reader.readLine(); line != null; line = reader.readLine()) {
            String[] f = line.split("\t", -1);
            if (f[0].equals("c")) {
                current = new HashMap<>();
                members.put(f[1], current);
                if (column + 1 < f.length && !f[column + 1].isEmpty()) {
                    toIntermediary.put(f[column + 1], f[1]);
                    fromIntermediary.put(f[1], f[column + 1]);
                }
            } else if (current != null && f.length > column + 3 && f[0].isEmpty()
                    && (f[1].equals("m") || f[1].equals("f")) && !f[column + 3].isEmpty()) {
                String key = f[1].equals("m") ? "m:" + f[column + 3] + ":" + f[2] : "f:" + f[column + 3];
                current.put(key, f[3]);
                current.put(key + "#desc", f[2]);
            }
        }
    }

    /** Whether the name is a class of the mod archive. */
    public boolean inArchive(String name) {
        return archive.apply(name) != null;
    }

    /** A mod archive class's bytes in 1.2.5 names, or {@code null}. */
    public byte[] archiveBytes(String name) {
        return archive.apply(name);
    }

    /** The intermediary name of a 1.2.5 game class, or {@code null} when it is not one. */
    public String intermediary(String name) {
        return toIntermediary.get(name);
    }

    /** A 1.2.5 class name in the runtime namespace: archive classes keep theirs, the API is relocated. */
    public String runtimeClass(String name) {
        if (inArchive(name)) {
            return name;
        }
        String api = api(name);
        if (api != null) {
            return api;
        }
        String inter = toIntermediary.get(name);
        return inter == null ? name : mappings.mapClass("intermediary", inter);
    }

    /** A 1.2.5 descriptor in intermediary names (archive and JDK classes unchanged). */
    public String intermediaryDesc(String desc) {
        return remapDesc(desc, n -> {
            String inter = toIntermediary.get(n);
            return inter == null ? n : inter;
        });
    }

    /**
     * The game member a reference to {@code owner.name desc} (1.2.5 names) reaches, through the mod's
     * own classes and then the game's, or {@code null} when no game class declares it.
     */
    public Member resolve(String owner, String name, String desc, boolean method) {
        String key = method ? "m:" + name + ":" + intermediaryDesc(desc) : "f:" + name;
        return find(owner, key, name, 0);
    }

    private Member find(String owner, String key, String name, int depth) {
        if (owner == null || depth > 64) {
            return null;
        }
        if (key.startsWith("f:") && inArchive(owner) && declaresField(archive.apply(owner), name)) {
            return null; // the mod's own field, which hides any game field of that name
        }
        String inter = toIntermediary.get(owner);
        Map<String, String> declared = inter == null || inArchive(owner) ? null : members.get(inter);
        if (declared != null && declared.containsKey(key)) {
            return new Member(inter, declared.get(key), declared.get(key + "#desc"));
        }
        for (String parent : parents(owner)) {
            Member found = find(parent, key, name, depth + 1);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    private static boolean declaresField(byte[] bytes, String name) {
        boolean[] found = new boolean[1];
        new ClassReader(bytes).accept(new org.objectweb.asm.ClassVisitor(org.objectweb.asm.Opcodes.ASM9) {
            @Override
            public org.objectweb.asm.FieldVisitor visitField(int access, String n, String d, String s, Object v) {
                found[0] |= n.equals(name);
                return null;
            }
        }, ClassReader.SKIP_CODE);
        return found[0];
    }

    /** The parents of a class in 1.2.5 names: the archive's own, else the Beta game class's. */
    public List<String> parents(String name) {
        byte[] bytes = archive.apply(name);
        boolean fromGame = bytes == null;
        if (fromGame) {
            String inter = toIntermediary.get(name);
            bytes = inter == null ? null : game.apply(mappings.mapClass("intermediary", inter));
        }
        List<String> out = new ArrayList<>();
        if (bytes == null) {
            return out;
        }
        ClassReader reader = new ClassReader(bytes);
        List<String> raw = new ArrayList<>();
        if (reader.getSuperName() != null) {
            raw.add(reader.getSuperName());
        }
        Collections.addAll(raw, reader.getInterfaces());
        for (String parent : raw) {
            // a Beta-only parent has no 1.2.5 name and is left out; JDK parents keep theirs
            String back = fromGame ? fromIntermediary.get(mappings.unmapClass("intermediary", parent)) : parent;
            if (back != null || parent.startsWith("java/")) {
                out.add(back == null ? parent : back);
            }
        }
        return out;
    }

    /** A resolved member's {@code {owner, name, descriptor}} in the runtime namespace. */
    public String[] runtime(Member member, boolean method) {
        String name = method ? mappings.mapMethod("intermediary", member.owner, member.name, member.desc)
                : mappings.mapField("intermediary", member.owner, member.name, member.desc);
        return new String[] {mappings.mapClass("intermediary", member.owner), name,
            mappings.mapDescriptor("intermediary", member.desc)};
    }

    /** A 1.2.5 descriptor in runtime names. */
    public String runtimeDesc(String desc) {
        return remapDesc(desc, this::runtimeClass);
    }

    /** Maps the class names of a field or method descriptor. */
    public static String remapDesc(String desc, Function<String, String> map) {
        if (desc.startsWith("(")) {
            Type[] args = Type.getArgumentTypes(desc);
            StringBuilder out = new StringBuilder("(");
            for (Type arg : args) {
                out.append(remapDesc(arg.getDescriptor(), map));
            }
            return out.append(')').append(remapDesc(Type.getReturnType(desc).getDescriptor(), map)).toString();
        }
        Type type = Type.getType(desc);
        if (type.getSort() == Type.ARRAY) {
            String element = remapDesc(type.getElementType().getDescriptor(), map);
            return desc.substring(0, type.getDimensions()) + element;
        }
        return type.getSort() == Type.OBJECT ? "L" + map.apply(type.getInternalName()) + ";" : desc;
    }
}
