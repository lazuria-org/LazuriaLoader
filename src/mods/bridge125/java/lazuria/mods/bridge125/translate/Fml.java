package lazuria.mods.bridge125.translate;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.SortedSet;
import java.util.TreeSet;
import java.util.function.Function;
import lazuria.mods.bridge125.jar125.Game125;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.FieldVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

/**
 * Forge ModLoader (FML), which Forge 1.2.5 ships: where its API moves, and the field table its
 * {@code ReflectionHelper} reads. That helper finds a field by its index among a class's declared
 * fields, or by name, as 1.2.5 declares them; on a game class Beta declares other fields, so each
 * 1.2.5 game class a mod hands it as a class constant gets a table of its 1.2.5 fields and the
 * Beta field each one is ({@code api/fml/common/PrivateFields}). A mod's own reflection over a
 * class's declared fields ({@code Class.getDeclaredFields}, {@code getDeclaredField}) reads the same
 * table, for each game class constant of an archive that reflects so.
 */
final class Fml {
    /** FML's package, which moves to {@code api/fml/}. */
    static final String PACKAGE = "cpw/mods/fml/";
    private static final String REFLECTION = PACKAGE + "common/ReflectionHelper";
    /** The JDK's reflection over declared fields, which a 1.2.5 mod's class goes through by the table. */
    static final java.util.Set<String> JDK_REFLECTION = new java.util.HashSet<>(java.util.Arrays.asList(
            "java/lang/Class.getDeclaredFields()[Ljava/lang/reflect/Field;",
            "java/lang/Class.getDeclaredField(Ljava/lang/String;)Ljava/lang/reflect/Field;"));

    /** The JDK's method lookup, which a 1.2.5 mod uses to test for Forge's added methods ({@code api/era/ForgeMethods}). */
    static final String GET_METHOD = "java/lang/Class.getMethod(Ljava/lang/String;[Ljava/lang/Class;)Ljava/lang/reflect/Method;";

    /** The JDK's code source lookup, which shows a 1.2.5 mod the archive the player installed ({@code api/era/CodeSources}). */
    static final String CODE_SOURCE = "java/lang/Class.getProtectionDomain()Ljava/security/ProtectionDomain;";

    private Fml() {
    }

    /**
     * The table lines ({@code <runtime class>\t<name>\t<helper class>\t<helper name>}, dotted) of the methods
     * Forge 1.2.5 adds to game classes that the bridge carries out by a helper: Forge's own names, which no
     * obfuscated 1.2.5 member has.
     */
    static List<String> methods(Era125Names names) {
        List<String> out = new ArrayList<>();
        for (String key : new TreeSet<>(Era125Members.redirects())) {
            int dot = key.indexOf('.');
            int paren = key.indexOf('(');
            String owner = key.substring(0, dot);
            String name = paren < 0 ? "" : key.substring(dot + 1, paren);
            if (name.length() <= 3 || name.startsWith("m_") || names.intermediary(owner) == null
                    || names.isTranslated(owner)) {
                continue;
            }
            String[] helper = Era125Members.redirect(names, org.objectweb.asm.Opcodes.INVOKEVIRTUAL, owner, name,
                    key.substring(paren));
            out.add(names.runtimeClass(owner).replace('/', '.') + "\t" + name + "\t" + helper[0].replace('/', '.')
                    + "\t" + helper[1]);
        }
        return out;
    }

    /**
     * The table lines ({@code <runtime class>\t<index>\t<1.2.5 name>\t<runtime owner>.<runtime name>},
     * or {@code -} for a field Beta lacks) of the 1.2.5 game classes that classes calling FML's
     * reflection helper name as class constants. Without the player's 1.2.5 JAR such a class is a
     * {@code bridge125.client-jar} problem.
     */
    static List<String> fields(Era125Names names, Function<String, byte[]> game, Collection<byte[]> classes,
            Game125 game125,
            SortedSet<String> problems) {
        SortedSet<String> constants = new TreeSet<>();
        boolean[] jdk = new boolean[1];
        for (byte[] bytes : classes) {
            reflected(bytes, false, jdk);
        }
        for (byte[] bytes : classes) {
            constants.addAll(reflected(bytes, jdk[0], jdk));
        }
        List<String> out = new ArrayList<>();
        for (String type : constants) {
            if (names.intermediary(type) == null || names.inArchive(type) && !names.isTranslated(type)) {
                continue; // a mod class keeps its fields as they are
            }
            byte[] bytes = game125.classBytes(type);
            if (bytes == null) {
                problems.add("bridge125.client-jar\t" + type + "\t" + game125.missing());
                continue;
            }
            String runtime = names.runtimeClass(type);
            new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9) {
                private int index;

                @Override
                public FieldVisitor visitField(int access, String name, String desc, String signature, Object value) {
                    Era125Names.Member m = names.resolve(type, name, desc, false);
                    String[] target = m == null ? null : names.runtime(m, false);
                    boolean there = target != null && (m.translated || declares(game.apply(target[0]), target[1]));
                    String holder = there || (access & Opcodes.ACC_STATIC) == 0 ? null : names.holder(type, name, desc);
                    String[] kept = there || holder != null ? null
                            : Era125Members.redirect(names, Opcodes.GETFIELD, type, name, desc);
                    String to = there ? target[0] + "." + target[1]
                            : holder != null ? names.runtimeClass(holder) + "." + Content125.BUILT
                            : kept != null ? "=" + kept[0] + "." + kept[1] : "-";
                    out.add(runtime + "\t" + index++ + "\t" + name + "\t" + to);
                    return null;
                }
            }, ClassReader.SKIP_CODE);
        }
        return out;
    }

    private static boolean declares(byte[] bytes, String field) {
        boolean[] found = new boolean[1];
        if (bytes != null) {
            new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9) {
                @Override
                public FieldVisitor visitField(int access, String name, String desc, String signature, Object value) {
                    found[0] |= name.equals(field);
                    return null;
                }
            }, ClassReader.SKIP_CODE);
        }
        return found[0];
    }

    /**
     * The class constants of a class that calls FML's reflection helper, or of any class when
     * {@code all}, else none; {@code jdk[0]} is set when the class reflects over declared fields.
     */
    private static List<String> reflected(byte[] bytes, boolean all, boolean[] jdk) {
        List<String> constants = new ArrayList<>();
        boolean[] reflects = new boolean[1];
        new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] ex) {
                return new MethodVisitor(Opcodes.ASM9) {
                    @Override
                    public void visitLdcInsn(Object value) {
                        if (value instanceof Type && ((Type) value).getSort() == Type.OBJECT) {
                            constants.add(((Type) value).getInternalName());
                        }
                    }

                    @Override
                    public void visitMethodInsn(int opcode, String owner, String member, String d, boolean itf) {
                        reflects[0] |= owner.equals(REFLECTION);
                        jdk[0] |= JDK_REFLECTION.contains(owner + "." + member + d);
                    }
                };
            }
        }, 0);
        return reflects[0] || all ? constants : new ArrayList<>();
    }
}
