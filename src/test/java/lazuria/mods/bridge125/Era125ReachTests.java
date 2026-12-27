package lazuria.mods.bridge125;

import java.util.HashMap;
import java.util.Map;
import lazuria.mods.bridge125.jar125.Game125;
import lazuria.mods.bridge125.sites.PrivateReach;
import lazuria.mods.bridge125.translate.ModTranslation;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

/** A private game member a translated 1.2.5 class reaches is made public; others keep Beta's access. */
public final class Era125ReachTests {
    private Era125ReachTests() {
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    /** The tainted creeper calls its game parent's private fuse direction through its own class. */
    public static void testAPrivateMemberAModReachesIsOpened() throws Exception {
        Map<String, byte[]> game = new HashMap<>();
        game.put("gb", type("gb", "java/lang/Object", null));
        Map<String, byte[]> mine = new HashMap<>();
        mine.put("thaum/Creeper", type("thaum/Creeper", "gb", "thaum/Creeper"));
        Map<String, java.util.Set<String>> open = PrivateReach.find(mine, game::get);
        check(open.toString().equals("{gb=[v ()I]}"), open.toString());
        ClassNode node = new ClassNode();
        new ClassReader(new PrivateReach(open).transform("gb", game.get("gb"))).accept(node, 0);
        for (MethodNode m : node.methods) {
            if (m.name.equals("v")) {
                check((m.access & Opcodes.ACC_PUBLIC) != 0 && (m.access & Opcodes.ACC_PRIVATE) == 0, "opened");
            }
            if (m.name.equals("w")) {
                check((m.access & Opcodes.ACC_PRIVATE) != 0, "a member no mod reaches keeps Beta's access");
            }
        }
        check(PrivateReach.find(new HashMap<>(), game::get).isEmpty(), "no 1.2.5 class, nothing opened");
    }

    /** 1.2.5's OpenGlHelper: its unit is set by a method 1.2.5's game calls at its start, which Beta has not. */
    public static void testTheTextureUnitsAreSetAsTheirHolderLoads() throws Exception {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC, "es", null, "java/lang/Object", null);
        writer.visitField(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "a", "I", null, null).visitEnd();
        for (String m : new String[] {"<clinit>", "a"}) {
            MethodVisitor v = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, m, "()V", null, null);
            v.visitCode();
            v.visitLdcInsn(m.equals("a") ? 33984 : 0);
            v.visitFieldInsn(Opcodes.PUTSTATIC, "es", "a", "I");
            v.visitInsn(Opcodes.RETURN);
            v.visitMaxs(0, 0);
            v.visitEnd();
        }
        ClassWriter mod = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        mod.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC, "Glow", null, "java/lang/Object", null);
        MethodVisitor unit = mod.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "unit", "()I", null, null);
        unit.visitCode();
        unit.visitFieldInsn(Opcodes.GETSTATIC, "es", "a", "I");
        unit.visitInsn(Opcodes.IRETURN);
        unit.visitMaxs(0, 0);
        unit.visitEnd();
        java.util.SortedMap<String, byte[]> entries = new java.util.TreeMap<>();
        entries.put("Glow.class", mod.toByteArray());
        ModTranslation.Result result = ModTranslation.translate(entries, java.util.Collections.emptyMap(),
                java.util.Collections.singletonList("Glow"), Bridge125Tests.tiny(), "clientOfficial",
                Bridge125Tests.mappings("clientOfficial"), Bridge125Tests.game("clientOfficial")::get,
                Bridge125Tests.api("clientOfficial")::get,
                Game125.of(java.util.Collections.singletonMap("es.class", writer.toByteArray())));
        check(result.problems.isEmpty(), "refused: " + result.problems);
        Map<String, byte[]> all = new HashMap<>(result.entries);
        all.putAll(result.game125);
        Object read = new ClassLoader(null) {
            @Override
            protected Class<?> findClass(String name) throws ClassNotFoundException {
                byte[] bytes = all.get(name.replace('.', '/') + ".class");
                if (bytes == null) {
                    throw new ClassNotFoundException(name);
                }
                return defineClass(name, bytes, 0, bytes.length);
            }
        }.loadClass("Glow").getMethod("unit").invoke(null);
        check(read.equals(33984), "the unit is " + read);
    }

    /** A class with private v() and w(); with {@code calls}, a method calling {@code calls.v()}. */
    private static byte[] type(String name, String parent, String calls) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC, name, null, parent, null);
        for (String m : calls == null ? new String[] {"v", "w"} : new String[] {"tick"}) {
            MethodVisitor v = writer.visitMethod(calls == null ? Opcodes.ACC_PRIVATE : Opcodes.ACC_PUBLIC, m,
                    calls == null ? "()I" : "()V", null, null);
            v.visitCode();
            if (calls == null) {
                v.visitInsn(Opcodes.ICONST_0);
                v.visitInsn(Opcodes.IRETURN);
            } else {
                v.visitVarInsn(Opcodes.ALOAD, 0);
                v.visitMethodInsn(Opcodes.INVOKEVIRTUAL, calls, "v", "()I", false);
                v.visitInsn(Opcodes.POP);
                v.visitInsn(Opcodes.RETURN);
            }
            v.visitMaxs(0, 0);
            v.visitEnd();
        }
        writer.visitEnd();
        return writer.toByteArray();
    }
}
