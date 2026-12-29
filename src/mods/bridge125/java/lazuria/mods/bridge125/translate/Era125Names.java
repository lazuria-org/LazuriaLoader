package lazuria.mods.bridge125.translate;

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
import lazuria.api.Mappings;
import lazuria.mods.bridge125.jar125.Game125;
import org.objectweb.asm.ClassReader;

/**
 * One side's Minecraft 1.2.5 official names, joined to the running Beta 1.7.3 game through Calamus
 * gen2 intermediary: a class or member both versions share has one intermediary name, so a 1.2.5
 * name maps to intermediary through the 1.2.5 Calamus file, then to the runtime namespace through
 * the host's {@link Mappings}. Classes the mod archive defines keep their names; the 1.2.5
 * ModLoader API is relocated to the bridge's own classes ({@link Api125}).
 *
 * <p>The 1.2.5 class hierarchy is not read from a 1.2.5 JAR: a shared game class's parents are
 * Beta's. A member 1.2.5 declares on a class Beta lacks is therefore never found, and the reference
 * check refuses it.
 */
public final class Era125Names {
    /** A game member resolved to the class that declares it, in intermediary names. */
    public static final class Member {
        public final String owner;
        public final String name;
        public final String desc;
        /** A member of a class translated from the 1.2.5 JAR: Beta has neither it nor its class. */
        public final boolean translated;

        Member(String owner, String name, String desc) {
            this(owner, name, desc, false);
        }

        Member(String owner, String name, String desc, boolean translated) {
            this.owner = owner;
            this.name = name;
            this.desc = desc;
            this.translated = translated;
        }
    }

    private final Map<String, String> toIntermediary = new HashMap<>();
    private final Map<String, String> fromIntermediary = new HashMap<>();
    /** Members by intermediary class, keyed {@code m:<1.2.5 name>:<intermediary desc>} or {@code f:<1.2.5 name>}. */
    private final Map<String, Map<String, String>> members = new HashMap<>();
    private final Mappings mappings;
    private final Function<String, byte[]> game;
    private final Function<String, byte[]> archive;
    private final Game125 game125;
    private final Map<String, Boolean> translated = new HashMap<>();
    private final Map<String, byte[]> holders = new HashMap<>();
    private String gamePackage;
    /** The bridge's API classes by runtime name, which a mod class may extend ({@link #api}). */
    private Function<String, byte[]> api = n -> null;

    /**
     * @param tiny the 1.2.5 Calamus gen2 file ({@code intermediary clientOfficial serverOfficial})
     * @param side {@code clientOfficial} or {@code serverOfficial}
     * @param game a runtime game class's bytes, or {@code null}
     * @param archive a mod archive class's bytes by its 1.2.5 name, or {@code null}
     * @param game125 the player's 1.2.5 JAR, out of which 1.2.5-only classes and constants translate
     */
    public Era125Names(InputStream tiny, String side, Mappings mappings, Function<String, byte[]> game,
            Function<String, byte[]> archive, Game125 game125) throws IOException {
        this.mappings = mappings;
        this.game = game;
        this.game125 = game125;
        this.archive = n -> {
            byte[] own = archive.apply(n);
            return own != null ? own : n.startsWith(Content125.PREFIX) ? holders.get(n)
                    : isTranslated(n) ? game125.classBytes(n) : null;
        };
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
                if (f[1].equals("f")) {
                    current.put(key + ":" + f[2], f[3]);
                    current.put(key + ":" + f[2] + "#desc", f[2]);
                }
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
        if (name.startsWith(Content125.PREFIX)) {
            return gamePackage() + name;
        }
        if (isTranslated(name)) {
            String inter = toIntermediary.get(name);
            return gamePackage() + inter.substring(inter.lastIndexOf('/') + 1);
        }
        if (inArchive(name)) {
            return name;
        }
        String api = Api125.of(name);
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
     * own classes and then the game's, or {@code null} when no game class declares it. A field is looked for by its type
     * too, as the JVM does: a mod's own {@code int i} does not hide the world its block entity has as {@code i}. One of
     * another type is the next best (Forge gave some of the game's fields a type of its own).
     */
    public Member resolve(String owner, String name, String desc, boolean method) {
        Member member = find(owner, (method ? "m:" : "f:") + name + ":" + intermediaryDesc(desc), name, desc, 0);
        return method || member != null ? member : find(owner, "f:" + name, name, null, 0);
    }

    private Member find(String owner, String key, String name, String desc, int depth) {
        if (owner == null || depth > 64) {
            return null;
        }
        if (isTranslated(owner)) {
            return translatedMember(owner, key, name, desc, depth);
        }
        if (key.startsWith("f:") && inArchive(owner) && declaresField(archive.apply(owner), name, desc)) {
            return null; // the mod's own field, which hides any game field of that name and type
        }
        String inter = toIntermediary.get(owner);
        Map<String, String> declared = inter == null || inArchive(owner) ? null : members.get(inter);
        if (declared != null && declared.containsKey(key)) {
            return new Member(inter, declared.get(key), declared.get(key + "#desc"));
        }
        return inParents(owner, key, name, desc, depth);
    }

    private Member inParents(String owner, String key, String name, String desc, int depth) {
        for (String parent : parents(owner)) {
            Member found = find(parent, key, name, desc, depth + 1);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    /**
     * A member of a class translated from the 1.2.5 JAR. A method it overrides keeps the name of the
     * game method above it; its own fields and methods take their intermediary names, which no Beta
     * member has, so a 1.2.5 name never lands on an unrelated Beta member by accident.
     */
    private Member translatedMember(String owner, String key, String name, String desc, int depth) {
        String inter = toIntermediary.get(owner);
        Map<String, String> declared = members.get(inter);
        boolean own = declared != null && declared.containsKey(key);
        Member above = own && key.startsWith("f:") ? null : inParents(owner, key, name, desc, depth);
        return above != null || !own ? above : new Member(inter, declared.get(key), declared.get(key + "#desc"), true);
    }

    /** Whether a 1.2.5 game class Beta 1.7.3 lacks is translated out of the player's 1.2.5 JAR. */
    public boolean isTranslated(String name) {
        return translated.computeIfAbsent(name, n -> toIntermediary.containsKey(n) && game125.classBytes(n) != null
                && game.apply(mappings.mapClass("intermediary", toIntermediary.get(n))) == null);
    }

    /**
     * The holder class ({@link Content125}, 1.2.5 names) of a 1.2.5-only static constant of a game class
     * Beta 1.7.3 also has, or {@code null} when Beta has the field or the JAR has no straight
     * initialiser for it.
     */
    public String holder(String owner, String name, String desc) {
        Member m = game125.present() ? resolve(owner, name, desc, false) : null;
        byte[] beta = m == null || m.translated ? null : game.apply(runtime(m, false)[0]);
        if (beta == null || declaresField(beta, runtime(m, false)[1], runtimeDesc(desc))) {
            return null;
        }
        String declaring = fromIntermediary.get(m.owner);
        String key = Content125.holder(declaring, name);
        if (!holders.containsKey(key)) {
            byte[] bytes = game125.classBytes(declaring);
            holders.put(key, bytes == null ? null : Content125.build(declaring, bytes, name));
        }
        return holders.get(key) == null ? null : key;
    }

    /** The runtime package of the game's classes, where translated 1.2.5 classes join them. */
    private String gamePackage() {
        if (gamePackage == null) {
            String block = mappings.mapClass("intermediary", "net/minecraft/unmapped/C_81592558"); // Block
            gamePackage = block.substring(0, block.lastIndexOf('/') + 1);
        }
        return gamePackage;
    }

    /** An intermediary class in runtime names: Beta's, else the translated 1.2.5 class's. */
    private String runtimeOfIntermediary(String inter) {
        String official = fromIntermediary.get(inter);
        return official != null && isTranslated(official) ? runtimeClass(official)
                : mappings.mapClass("intermediary", inter);
    }

    /** Whether the class declares a field of that name, and of that type unless that is null. */
    private static boolean declaresField(byte[] bytes, String name, String desc) {
        boolean[] found = new boolean[1];
        new ClassReader(bytes).accept(new org.objectweb.asm.ClassVisitor(org.objectweb.asm.Opcodes.ASM9) {
            @Override
            public org.objectweb.asm.FieldVisitor visitField(int access, String n, String d, String s, Object v) {
                found[0] |= n.equals(name) && (desc == null || d.equals(desc));
                return null;
            }
        }, ClassReader.SKIP_CODE);
        return found[0];
    }

    /** The bridge's API classes by runtime name, so a mod class extending one reaches the game class above it. */
    void api(Function<String, byte[]> classes) {
        api = classes;
    }

    /**
     * The parents of a class in 1.2.5 names: the archive's own, else the Beta game class's, or those of
     * the bridge's API class a 1.2.5 API class is relocated to (FML's {@code FMLTextureFX} extends Beta's
     * dynamic texture).
     */
    public List<String> parents(String name) {
        byte[] bytes = archive.apply(name);
        boolean fromGame = bytes == null;
        String relocated = fromGame ? Api125.of(name) : null;
        if (relocated != null) {
            bytes = api.apply(relocated);
        } else if (fromGame) {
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
        if (member.translated) {
            return new String[] {runtimeOfIntermediary(member.owner), member.name,
                remapDesc(member.desc, this::runtimeOfIntermediary)};
        }
        String name = method ? mappings.mapMethod("intermediary", member.owner, member.name, member.desc)
                : mappings.mapField("intermediary", member.owner, member.name, member.desc);
        return new String[] {mappings.mapClass("intermediary", member.owner), name,
            remapDesc(member.desc, this::runtimeOfIntermediary)};
    }

    /** A 1.2.5 descriptor in runtime names. */
    public String runtimeDesc(String desc) {
        return remapDesc(desc, this::runtimeClass);
    }

    /** Maps the class names of a field or method descriptor. */
    public static String remapDesc(String desc, Function<String, String> map) {
        org.objectweb.asm.commons.Remapper names = new org.objectweb.asm.commons.Remapper(
                org.objectweb.asm.Opcodes.ASM9) {
            @Override
            public String map(String internalName) {
                return map.apply(internalName);
            }
        };
        return desc.startsWith("(") ? names.mapMethodDesc(desc) : names.mapDesc(desc);
    }
}
