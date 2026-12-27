package lazuli.loader.adapter.bridge125;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.TreeMap;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;

/** Rule {@code mods.copy-files}: a 1.2.5 copy of a mod another ecosystem has too keeps its files in era125/. */
public final class Era125FolderTests {
    private static final String WORLDS = "lazuli/loader/adapter/bridge125/api/era/Worlds";

    private Era125FolderTests() {
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    /** A copy's asks for the game's folder go to its own; a class that asks none is left as it was. */
    public static void testACopysGameFolderIsItsOwn() throws Exception {
        Map<String, byte[]> entries = new TreeMap<>();
        entries.put("buildcraft/core/CoreProxy.class", type("buildcraft/core/CoreProxy", true));
        byte[] plain = type("buildcraft/core/Other", false);
        entries.put("buildcraft/core/Other.class", plain);
        entries.put("buildcraft/lang.txt", new byte[] {1});
        OwnFolders.keepApart(entries);
        ClassNode node = new ClassNode();
        new ClassReader(entries.get("buildcraft/core/CoreProxy.class")).accept(node, 0);
        StringBuilder calls = new StringBuilder();
        for (AbstractInsnNode insn : node.methods.get(0).instructions) {
            if (insn instanceof MethodInsnNode) {
                calls.append(((MethodInsnNode) insn).name).append(' ');
            }
        }
        check(calls.toString().equals("ownDirectory ownGameDir "), calls.toString());
        check(entries.get("buildcraft/core/Other.class") == plain, "a class with no ask was rewritten");
    }

    /** Only the archives the plan names keep their own folder. */
    public static void testOnlyTheNamedCopiesKeepTheirOwnFolder() throws Exception {
        Path dir = Files.createTempDirectory("folders");
        Path copy = dir.resolve("mods/bc.zip");
        String before = System.getProperty(OwnFolders.PROPERTY);
        try {
            System.setProperty(OwnFolders.PROPERTY, copy.toAbsolutePath() + java.io.File.pathSeparator + "/other.zip");
            check(OwnFolders.own(copy) && !OwnFolders.own(dir.resolve("mods/forestry.zip")), "own folders");
            System.clearProperty(OwnFolders.PROPERTY);
            check(!OwnFolders.own(copy), "without a plan, the game folder");
        } finally {
            if (before != null) {
                System.setProperty(OwnFolders.PROPERTY, before);
            }
        }
    }

    private static byte[] type(String name, boolean asks) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC, name, null, "java/lang/Object", null);
        MethodVisitor m = writer.visitMethod(Opcodes.ACC_STATIC, "base", "(Ljava/lang/Object;)V", null, null);
        m.visitCode();
        if (asks) {
            m.visitMethodInsn(Opcodes.INVOKESTATIC, WORLDS, "runDirectory", "()Ljava/io/File;", false);
            m.visitInsn(Opcodes.POP);
            m.visitVarInsn(Opcodes.ALOAD, 0);
            m.visitMethodInsn(Opcodes.INVOKESTATIC, WORLDS, "gameDir", "(Ljava/lang/Object;)Ljava/io/File;", false);
            m.visitInsn(Opcodes.POP);
        }
        m.visitInsn(Opcodes.RETURN);
        m.visitMaxs(0, 0);
        m.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }
}
