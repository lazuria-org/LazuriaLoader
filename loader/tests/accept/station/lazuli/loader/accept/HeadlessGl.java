package lazuli.loader.accept;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * The null-GL LWJGL of the StationAPI acceptance. The classic acceptance's stub ({@code LAZULI_HEADLESS_LWJGL})
 * covers what the game calls; StationAPI's renderer reaches more of LWJGL's GL classes. Each stub class of
 * {@code org/lwjgl/opengl} gets the real LWJGL's public static methods it lacks as no-ops (returning 0, null
 * or an empty string) and its constants; the GL, ARB, EXT, NV and ATI classes the stub has not are made the
 * same way, and LWJGL's {@code Drawable} gets a no-op {@code SharedDrawable}, which the display answers for
 * its drawable. Nothing draws: a windowless client only needs the calls to link.
 */
final class HeadlessGl {
    private static final String DRAWABLE = "org/lwjgl/opengl/Drawable";
    private static final String SHARED = "org/lwjgl/opengl/SharedDrawable";

    private HeadlessGl() {
    }

    /** Writes the completed stub to {@code out} from the stub folders and the real {@code lwjgl} JAR. */
    static Path complete(List<Path> stub, Path lwjgl, Path out) throws IOException {
        Map<String, byte[]> real = new TreeMap<>();
        try (ZipFile zip = new ZipFile(lwjgl.toFile())) {
            for (ZipEntry entry : Collections.list(zip.entries())) {
                if (entry.getName().startsWith("org/lwjgl/opengl/") && entry.getName().endsWith(".class")) {
                    real.put(entry.getName(), zip.getInputStream(entry).readAllBytes());
                }
            }
        }
        Map<String, byte[]> classes = new TreeMap<>();
        for (Path dir : stub) {
            if (!Files.isDirectory(dir)) {
                throw new IllegalStateException("LAZULI_HEADLESS_LWJGL entries must be folders: " + dir);
            }
            try (Stream<Path> walk = Files.walk(dir)) {
                for (Path file : walk.filter(Files::isRegularFile).toList()) {
                    // the first folder's class wins, as on a class path
                    classes.putIfAbsent(dir.relativize(file).toString().replace('\\', '/'), Files.readAllBytes(file));
                }
            }
        }
        for (Map.Entry<String, byte[]> e : real.entrySet()) {
            String name = e.getKey();
            byte[] stubbed = classes.get(name);
            if (stubbed != null || name.equals(DRAWABLE + ".class")) {
                classes.put(name, complete(stubbed != null ? stubbed : drawable(), e.getValue()));
            } else if (name.matches("org/lwjgl/opengl/(GL\\d+|ARB\\w+|EXT\\w+|NV\\w+|ATI\\w+)\\.class")) {
                ClassNode node = node(e.getValue());
                if ((node.access & Opcodes.ACC_PUBLIC) != 0 && (node.access & Opcodes.ACC_INTERFACE) == 0) {
                    classes.put(name, complete(empty(node.name), e.getValue()));
                }
            }
        }
        classes.putIfAbsent(SHARED + ".class", shared());
        for (Map.Entry<String, byte[]> e : classes.entrySet()) {
            Path file = out.resolve(e.getKey());
            Files.createDirectories(file.getParent());
            Files.write(file, e.getValue());
        }
        return out;
    }

    /** An empty {@code Drawable} interface, for {@link #complete} to fill. */
    private static byte[] drawable() {
        ClassNode node = new ClassNode();
        node.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC | Opcodes.ACC_INTERFACE | Opcodes.ACC_ABSTRACT, DRAWABLE, null,
                "java/lang/Object", null);
        return write(node);
    }

    /** {@code SharedDrawable}, a {@code Drawable} whose constructor takes the one to share with. */
    private static byte[] shared() {
        ClassNode node = new ClassNode();
        node.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC | Opcodes.ACC_FINAL, SHARED, null, "java/lang/Object",
                new String[] {DRAWABLE});
        MethodNode init = new MethodNode(Opcodes.ACC_PUBLIC, "<init>", "(L" + DRAWABLE + ";)V", null, null);
        init.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        init.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false));
        init.instructions.add(new InsnNode(Opcodes.RETURN));
        node.methods.add(init);
        return write(node);
    }

    /** A public final class with a private constructor. */
    private static byte[] empty(String name) {
        ClassNode node = new ClassNode();
        node.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC | Opcodes.ACC_FINAL, name, null, "java/lang/Object", null);
        MethodNode init = new MethodNode(Opcodes.ACC_PRIVATE, "<init>", "()V", null, null);
        init.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        init.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false));
        init.instructions.add(new InsnNode(Opcodes.RETURN));
        node.methods.add(init);
        return write(node);
    }

    /**
     * The stub class with the real class's constants and the public static methods it lacks, as no-ops; a stub
     * interface gets the real one's methods it lacks as no-op defaults (StationAPI makes the display's current).
     */
    private static byte[] complete(byte[] stubbed, byte[] original) {
        ClassNode stub = node(stubbed);
        ClassNode real = node(original);
        Set<String> methods = new HashSet<>();
        stub.methods.forEach(m -> methods.add(m.name + m.desc));
        Set<String> fields = new HashSet<>();
        stub.fields.forEach(f -> fields.add(f.name));
        for (FieldNode field : real.fields) {
            if ((field.access & Opcodes.ACC_PUBLIC) != 0 && field.value != null && fields.add(field.name)) {
                stub.fields.add(field);
            }
        }
        boolean face = (stub.access & Opcodes.ACC_INTERFACE) != 0;
        int access = face ? Opcodes.ACC_PUBLIC : Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC;
        for (MethodNode method : real.methods) {
            boolean wanted = face ? (method.access & Opcodes.ACC_STATIC) == 0 : (method.access & access) == access;
            if (wanted && (method.access & Opcodes.ACC_PUBLIC) != 0 && methods.add(method.name + method.desc)) {
                MethodNode none = new MethodNode(access, method.name, method.desc, null, null);
                none.instructions.add(noOp(Type.getReturnType(method.desc)));
                stub.methods.add(none);
            }
        }
        return write(stub);
    }

    /** A body returning nothing: 0, an empty string, a {@code SharedDrawable} for a {@code Drawable}, else null. */
    private static InsnList noOp(Type type) {
        InsnList body = new InsnList();
        switch (type.getSort()) {
            case Type.VOID -> body.add(new InsnNode(Opcodes.RETURN));
            case Type.LONG -> body.add(new InsnNode(Opcodes.LCONST_0));
            case Type.FLOAT -> body.add(new InsnNode(Opcodes.FCONST_0));
            case Type.DOUBLE -> body.add(new InsnNode(Opcodes.DCONST_0));
            case Type.OBJECT, Type.ARRAY -> {
                if (type.getInternalName().equals(DRAWABLE)) {
                    body.add(new TypeInsnNode(Opcodes.NEW, SHARED));
                    body.add(new InsnNode(Opcodes.DUP));
                    body.add(new InsnNode(Opcodes.ACONST_NULL));
                    body.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, SHARED, "<init>", "(L" + DRAWABLE + ";)V", false));
                } else {
                    body.add(type.getDescriptor().equals("Ljava/lang/String;") ? new LdcInsnNode("")
                            : new InsnNode(Opcodes.ACONST_NULL));
                }
            }
            default -> body.add(new InsnNode(Opcodes.ICONST_0));
        }
        if (type.getSort() != Type.VOID) {
            body.add(new InsnNode(type.getOpcode(Opcodes.IRETURN)));
        }
        return body;
    }

    private static ClassNode node(byte[] bytes) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        return node;
    }

    private static byte[] write(ClassNode node) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        node.accept(writer);
        return writer.toByteArray();
    }
}
