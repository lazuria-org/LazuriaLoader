package lazuli.loader.tests;

import static lazuli.loader.tests.RunTests.check;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.TreeMap;
import lazuli.loader.adapter.modloader.ModArchives;
import lazuli.loader.adapter.modloader.client.ClientAdapter;
import lazuli.loader.core.discovery.ArchiveFile;
import lazuli.loader.core.mapping.ReflectRedirect;
import lazuli.loader.spi.Archive;
import lazuli.loader.spi.Environment;
import lazuli.loader.spi.Side;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/** The player's own ModLoader passed through: mod archive detection and reflective name lookups. */
public final class PassThroughTests {
    private PassThroughTests() {
    }

    public static void testRedirectsReflectiveLookupsByName() {
        byte[] changed = new ReflectRedirect().transform("Caller", caller(true));
        check(changed != null, "a class with reflective lookups is rewritten");
        List<String> calls = calls(changed);
        check(calls.equals(Arrays.asList(
                "184 lazuli/loader/core/mapping/ReflectNames.forName(Ljava/lang/String;)Ljava/lang/Class;",
                "184 lazuli/loader/core/mapping/ReflectNames.getDeclaredField"
                        + "(Ljava/lang/Class;Ljava/lang/String;)Ljava/lang/reflect/Field;",
                "184 lazuli/loader/core/mapping/ReflectNames.getDeclaredMethod"
                        + "(Ljava/lang/Class;Ljava/lang/String;[Ljava/lang/Class;)Ljava/lang/reflect/Method;",
                "184 lazuli/loader/core/mapping/ReflectNames.getName(Ljava/lang/Class;)Ljava/lang/String;",
                "182 java/lang/Class.isArray()Z")), "calls " + calls);
        check(new ReflectRedirect().transform("Plain", caller(false)) == null, "a class without them is unchanged");
    }

    public static void testFindsBetaModsAndThePlayersModLoader() {
        Archive mods = archive("mods.zip", Archive.Origin.MODS, "mod_Beta", "Version", "mod_Later", "load",
                "mod_Later", "getVersion", "pkg/mod_Nested", "Version");
        check(ModArchives.modClasses(mods).equals(Arrays.asList("mod_Beta")), "Beta mod_ classes at the root only");
        Archive loader = archive("ml.zip", Archive.Origin.JARMODS, "ModLoader", "init", "BaseMod", "Version");
        Archive copy = archive("ml-in-mods.zip", Archive.Origin.MODS, "ModLoader", "init", "BaseMod", "Version");
        check(ModArchives.originalModLoader(Arrays.asList(mods, loader)), "a jar-mod ModLoader is the player's own");
        check(!ModArchives.originalModLoader(Arrays.asList(mods, copy)), "only a jar-mod counts");
    }

    public static void testClientAdapterClaimsModsOnTheClientOnly() {
        Archive mods = archive("mods.zip", Archive.Origin.MODS, "mod_Beta", "Version");
        Archive jar = archive("jar.zip", Archive.Origin.JARMODS, "mod_Beta", "Version");
        ClientAdapter adapter = new ClientAdapter();
        check(adapter.classify(mods, environment(Side.CLIENT)).owns(), "client claims a mods/ ModLoader mod");
        check(!adapter.classify(jar, environment(Side.CLIENT)).owns(), "jar-mods stay with the jarmod adapter");
        check(!adapter.classify(mods, environment(Side.SERVER)).owns(), "the server adapter owns the server side");
    }

    /** An archive of classes {@code name method} pairs; a name repeated gets every method listed. */
    private static Archive archive(String file, Archive.Origin origin, String... pairs) {
        TreeMap<String, List<String>> methods = new TreeMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            methods.computeIfAbsent(pairs[i], k -> new ArrayList<>()).add(pairs[i + 1]);
        }
        TreeMap<String, byte[]> entries = new TreeMap<>();
        for (String name : methods.keySet()) {
            ClassWriter writer = new ClassWriter(0);
            writer.visit(Opcodes.V1_5, Opcodes.ACC_PUBLIC, name, null, "java/lang/Object", null);
            for (String method : methods.get(name)) {
                String desc = method.equals("load") ? "()V" : "()Ljava/lang/String;";
                writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_ABSTRACT, method, desc, null, null).visitEnd();
            }
            writer.visitEnd();
            entries.put(name + ".class", writer.toByteArray());
        }
        return new ArchiveFile(file, Paths.get(file), file, origin, 0, entries);
    }

    private static byte[] caller(boolean reflective) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V1_5, Opcodes.ACC_PUBLIC, reflective ? "Caller" : "Plain", null, "java/lang/Object", null);
        MethodVisitor m = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "run", "()V", null, null);
        m.visitCode();
        if (reflective) {
            m.visitLdcInsn("ow");
            m.visitMethodInsn(Opcodes.INVOKESTATIC, "java/lang/Class", "forName",
                    "(Ljava/lang/String;)Ljava/lang/Class;", false);
            m.visitInsn(Opcodes.DUP);
            m.visitLdcInsn("a");
            m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/Class", "getDeclaredField",
                    "(Ljava/lang/String;)Ljava/lang/reflect/Field;", false);
            m.visitInsn(Opcodes.POP);
            m.visitLdcInsn("a");
            m.visitInsn(Opcodes.ICONST_0);
            m.visitTypeInsn(Opcodes.ANEWARRAY, "java/lang/Class");
            m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/Class", "getDeclaredMethod",
                    "(Ljava/lang/String;[Ljava/lang/Class;)Ljava/lang/reflect/Method;", false);
            m.visitInsn(Opcodes.POP);
        }
        if (reflective) {
            m.visitLdcInsn(org.objectweb.asm.Type.getType("Ljava/lang/Object;"));
            m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/Class", "getName", "()Ljava/lang/String;", false);
            m.visitInsn(Opcodes.POP);
        }
        m.visitLdcInsn(org.objectweb.asm.Type.getType("Ljava/lang/Object;"));
        m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/Class", "isArray", "()Z", false);
        m.visitInsn(Opcodes.POP);
        m.visitInsn(Opcodes.RETURN);
        m.visitMaxs(0, 0);
        m.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static List<String> calls(byte[] bytes) {
        List<String> out = new ArrayList<>();
        new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public MethodVisitor visitMethod(int access, String name, String desc, String sig, String[] exc) {
                return new MethodVisitor(Opcodes.ASM9) {
                    @Override
                    public void visitMethodInsn(int op, String owner, String call, String callDesc, boolean itf) {
                        out.add(op + " " + owner + "." + call + callDesc);
                    }
                };
            }
        }, 0);
        return out;
    }

    private static Environment environment(Side side) {
        Path game = Paths.get("game");
        return new Environment() {
            @Override
            public String gameVersion() {
                return "b1.7.3";
            }

            @Override
            public Side side() {
                return side;
            }

            @Override
            public String host() {
                return "test";
            }

            @Override
            public Path gameDir() {
                return game;
            }

            @Override
            public Path modsDir() {
                return game.resolve("mods");
            }

            @Override
            public Path configDir() {
                return game.resolve("config");
            }

            @Override
            public Path cacheDir() {
                return game.resolve(".lazuli");
            }

            @Override
            public String property(String key, String fallback) {
                return fallback;
            }
        };
    }
}
