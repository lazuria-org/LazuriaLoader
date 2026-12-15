package lazuli.loader.tool.nullgl;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;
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
 * The null-GL LWJGL a dedicated host runs on ({@code lazuli-loader-nullgl-VERSION.jar}): LWJGL 2's window, GL and
 * input classes with nothing behind them, for a client that has no window. The stand-ins written by hand
 * ({@code loader/tools/nullgl/stubs}) keep the little state the game reads back (texture names and sizes, the
 * matrix stacks, the display mode); each stand-in class of {@code org/lwjgl/opengl} gets the real LWJGL's public
 * static methods it lacks as no-ops (returning 0, null or an empty string), its constants and its public fields;
 * the GL, ARB, EXT, NV and ATI classes without a stand-in are made the same way, and LWJGL's {@code Drawable} gets
 * a no-op {@code SharedDrawable}, which the display answers for its drawable. Nothing draws: a windowless client
 * only needs the calls to link. The real LWJGL JAR stays on the class path behind it, for its plain Java classes.
 *
 * <p>{@code NullGl LWJGL_JAR STUB_CLASSES OUT_JAR NOTICES}: writes the archive, entries sorted, times fixed, with
 * the notices file (LWJGL's BSD-3-Clause notice among them) as {@code META-INF/NOTICES}.
 */
public final class NullGl {
    private static final String DRAWABLE = "org/lwjgl/opengl/Drawable";
    private static final String SHARED = "org/lwjgl/opengl/SharedDrawable";

    private NullGl() {
    }

    public static void main(String[] args) throws IOException {
        Map<String, byte[]> classes = complete(Collections.singletonList(Paths.get(args[1])), Paths.get(args[0]));
        classes.put("META-INF/NOTICES", Files.readAllBytes(Paths.get(args[3])));
        Path out = Paths.get(args[2]);
        Files.createDirectories(out.toAbsolutePath().getParent());
        try (OutputStream file = Files.newOutputStream(out); ZipOutputStream zip = new ZipOutputStream(file)) {
            for (Map.Entry<String, byte[]> e : classes.entrySet()) {
                ZipEntry entry = new ZipEntry(e.getKey());
                entry.setTime(new java.util.GregorianCalendar(2020, 0, 1).getTimeInMillis());
                zip.putNextEntry(entry);
                zip.write(e.getValue());
                zip.closeEntry();
            }
        }
    }

    /** Writes the completed classes of {@link #complete} under {@code out}, as a class folder. */
    public static Path write(Map<String, byte[]> classes, Path out) throws IOException {
        for (Map.Entry<String, byte[]> e : classes.entrySet()) {
            Path file = out.resolve(e.getKey());
            Files.createDirectories(file.getParent());
            Files.write(file, e.getValue());
        }
        return out;
    }

    /** The completed stand-ins, by entry name, from the stand-in class folders and the real {@code lwjgl} JAR. */
    public static Map<String, byte[]> complete(List<Path> stub, Path lwjgl) throws IOException {
        Map<String, byte[]> real = new TreeMap<>();
        try (ZipFile zip = new ZipFile(lwjgl.toFile())) {
            for (ZipEntry entry : Collections.list(zip.entries())) {
                if (entry.getName().startsWith("org/lwjgl/opengl/") && entry.getName().endsWith(".class")) {
                    try (InputStream in = zip.getInputStream(entry)) {
                        real.put(entry.getName(), read(in));
                    }
                }
            }
        }
        Map<String, byte[]> classes = new TreeMap<>();
        for (Path dir : stub) {
            if (!Files.isDirectory(dir)) {
                throw new IllegalStateException("null-GL stand-ins must be class folders: " + dir);
            }
            try (Stream<Path> walk = Files.walk(dir)) {
                for (Path file : walk.filter(Files::isRegularFile).collect(Collectors.toList())) {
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
        return classes;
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
     * The stub class with the real class's constants, its public instance fields (left at their default: false
     * for {@code ContextCapabilities}' extension flags) and the public static methods it lacks, as no-ops; a stub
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
            boolean instance = (field.access & Opcodes.ACC_STATIC) == 0;
            if ((field.access & Opcodes.ACC_PUBLIC) != 0 && (field.value != null || instance) && fields.add(field.name)) {
                if (instance) {
                    field.access &= ~Opcodes.ACC_FINAL;
                }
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
            case Type.VOID:
                body.add(new InsnNode(Opcodes.RETURN));
                return body;
            case Type.LONG:
                body.add(new InsnNode(Opcodes.LCONST_0));
                break;
            case Type.FLOAT:
                body.add(new InsnNode(Opcodes.FCONST_0));
                break;
            case Type.DOUBLE:
                body.add(new InsnNode(Opcodes.DCONST_0));
                break;
            case Type.OBJECT:
            case Type.ARRAY:
                if (type.getInternalName().equals(DRAWABLE)) {
                    body.add(new TypeInsnNode(Opcodes.NEW, SHARED));
                    body.add(new InsnNode(Opcodes.DUP));
                    body.add(new InsnNode(Opcodes.ACONST_NULL));
                    body.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, SHARED, "<init>", "(L" + DRAWABLE + ";)V",
                            false));
                } else {
                    body.add(type.getDescriptor().equals("Ljava/lang/String;") ? new LdcInsnNode("")
                            : new InsnNode(Opcodes.ACONST_NULL));
                }
                break;
            default:
                body.add(new InsnNode(Opcodes.ICONST_0));
        }
        body.add(new InsnNode(type.getOpcode(Opcodes.IRETURN)));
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

    private static byte[] read(InputStream in) throws IOException {
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        for (int n = in.read(buffer); n > 0; n = in.read(buffer)) {
            out.write(buffer, 0, n);
        }
        return out.toByteArray();
    }
}
