package lazuria.tests.accept.rendered;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

/**
 * The real LWJGL 2 with two seams: each finished frame calls {@code Eye.frame()} before the buffers swap, and the
 * window's raw input ({@code LinuxDisplay}'s mouse and keyboard reads) comes from {@code EyeInput}. LWJGL's own
 * {@code Mouse} and {@code Keyboard}, the GL calls and the window stay the original's, so a game and its mods run
 * the code a player's launcher runs. With the display's own input ({@code input=display}) the second seam stays out:
 * the window reads its display server as a player's does, and a tool sends it X events.
 */
final class LwjglEyes {
    private static final String EYE = "lazuria/tests/accept/rendered/eye/Eye";
    private static final String INPUT = "lazuria/tests/accept/rendered/eye/EyeInput";
    private static final Set<String> FROM_INPUT = new HashSet<>(List.of("pollMouse", "readMouse", "pollKeyboard",
            "readKeyboard", "setCursorPosition", "isActive", "isVisible"));

    private LwjglEyes() {
    }

    /** Writes {@code out}: {@code lwjgl} with the seams, and the eye's classes of {@code classes}. */
    static void write(Path lwjgl, Path classes, Path out, boolean scripted) throws IOException {
        try (ZipFile in = new ZipFile(lwjgl.toFile()); OutputStream file = Files.newOutputStream(out);
                ZipOutputStream zip = new ZipOutputStream(file)) {
            for (ZipEntry entry : Collections.list(in.entries())) {
                if (entry.isDirectory()) {
                    continue;
                }
                try (InputStream bytes = in.getInputStream(entry)) {
                    put(zip, entry.getName(), patched(entry.getName(), bytes.readAllBytes(), scripted));
                }
            }
            try (Stream<Path> walk = Files.walk(classes.resolve(EYE).getParent())) {
                for (Path p : walk.filter(Files::isRegularFile).sorted().toList()) {
                    put(zip, classes.relativize(p).toString(), Files.readAllBytes(p));
                }
            }
        }
    }

    private static void put(ZipOutputStream zip, String name, byte[] bytes) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(bytes);
        zip.closeEntry();
    }

    private static byte[] patched(String name, byte[] bytes, boolean scripted) {
        boolean display = name.equals("org/lwjgl/opengl/Display.class");
        if (!display && (!scripted || !name.equals("org/lwjgl/opengl/LinuxDisplay.class"))) {
            return bytes;
        }
        int[] seams = new int[1];
        ClassWriter out = new ClassWriter(0);
        new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9, out) {
            @Override
            public MethodVisitor visitMethod(int access, String method, String desc, String signature, String[] errors) {
                MethodVisitor code = super.visitMethod(access, method, desc, signature, errors);
                if (display) {
                    boolean swap = method.equals("swapBuffers") && desc.equals("()V");
                    boolean destroy = method.equals("destroy") && desc.equals("()V");
                    if (swap || destroy) {
                        seams[0]++;
                        return new MethodVisitor(Opcodes.ASM9, code) {
                            @Override
                            public void visitCode() {
                                super.visitCode();
                                visitMethodInsn(Opcodes.INVOKESTATIC, EYE, swap ? "frame" : "closing", "()V", false);
                            }
                        };
                    }
                } else if (FROM_INPUT.contains(method) && (access & Opcodes.ACC_STATIC) == 0) {
                    seams[0]++;
                    answer(code, method, desc);
                    return null;
                }
                return code;
            }
        }, 0);
        if (seams[0] != (display ? 2 : FROM_INPUT.size())) {
            throw new IllegalStateException(name + " has " + seams[0] + " of the expected methods: not LWJGL 2?");
        }
        return out.toByteArray();
    }

    /** The whole body: {@code return EyeInput.method(arguments)}. */
    private static void answer(MethodVisitor code, String method, String desc) {
        code.visitCode();
        int local = 1;
        for (Type type : Type.getArgumentTypes(desc)) {
            code.visitVarInsn(type.getOpcode(Opcodes.ILOAD), local);
            local += type.getSize();
        }
        code.visitMethodInsn(Opcodes.INVOKESTATIC, INPUT, method, desc, false);
        code.visitInsn(Type.getReturnType(desc).getOpcode(Opcodes.IRETURN));
        code.visitMaxs(Math.max(2, local), local);
        code.visitEnd();
    }
}
