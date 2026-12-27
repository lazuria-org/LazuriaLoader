package lazuria.tests.accept.audit;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FrameNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TryCatchBlockNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * The audit's copy of Sponge Mixin: the steps that apply one mixin's part (an injector, an accessor,
 * a mixin's shadows, a pass of a mixin) report a failure to {@code AuditLog} and go on, where Mixin
 * stops the game at the first. Everything else is Mixin as the game runs it. Written next to the
 * audit's other output; never shipped.
 */
final class MixinPatch {
    private static final String CONTEXT = "Lorg/spongepowered/asm/mixin/transformer/MixinTargetContext;";
    /** Class, method names, descriptor pattern: the steps that report and go on. */
    private static final String[][] STEPS = {
        {"org/spongepowered/asm/mixin/injection/struct/InjectionInfo", "prepare|preInject|inject|postInject",
            "\\(\\)V"},
        {"org/spongepowered/asm/mixin/gen/AccessorInfo", "locate|validate", "\\(\\)V"},
        {"org/spongepowered/asm/mixin/transformer/MixinPreProcessorStandard", "attachFields|attachMethods",
            "\\(" + CONTEXT + "\\)V"},
        {"org/spongepowered/asm/mixin/transformer/MixinApplicatorStandard", "apply(Signature|Interfaces|Attributes"
            + "|Annotations|Fields|Methods|Initialisers|PreInjections|Accessors|Injections)|prepareInjections",
            "\\(" + CONTEXT + "I?\\)V"},
    };

    private MixinPatch() {
    }

    /** Writes the patched copy of {@code mixin}, with the {@code extra} entries (the audit log's class) added. */
    static Path write(Path mixin, Map<String, byte[]> extra, Path out) throws IOException {
        Files.createDirectories(out.getParent());
        try (ZipFile in = new ZipFile(mixin.toFile()); OutputStream file = Files.newOutputStream(out);
                ZipOutputStream zip = new ZipOutputStream(file)) {
            for (Enumeration<? extends ZipEntry> entries = in.entries(); entries.hasMoreElements();) {
                ZipEntry entry = entries.nextElement();
                if (entry.getName().startsWith("META-INF/") && !entry.getName().equals("META-INF/MANIFEST.MF")
                        && !entry.getName().startsWith("META-INF/services/")) {
                    continue;
                }
                byte[] bytes;
                try (InputStream stream = in.getInputStream(entry)) {
                    bytes = stream.readAllBytes();
                }
                for (String[] step : STEPS) {
                    if (entry.getName().equals(step[0] + ".class")) {
                        bytes = wrap(bytes, step[1], step[2]);
                    }
                }
                zip.putNextEntry(new ZipEntry(entry.getName()));
                zip.write(bytes);
                zip.closeEntry();
            }
            for (Map.Entry<String, byte[]> entry : extra.entrySet()) {
                zip.putNextEntry(new ZipEntry(entry.getKey()));
                zip.write(entry.getValue());
                zip.closeEntry();
            }
        }
        return out;
    }

    /** Each matching method's body moves to a private copy; the method calls it and reports what it throws. */
    private static byte[] wrap(byte[] bytes, String names, String descriptors) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        List<MethodNode> added = new ArrayList<>();
        for (MethodNode method : node.methods) {
            if (!method.name.matches(names) || !method.desc.matches(descriptors)
                    || (method.access & Opcodes.ACC_STATIC) != 0) {
                continue;
            }
            String step = method.name;
            method.name = "audit$" + step;
            MethodNode wrapper = new MethodNode(method.access, step, method.desc, null, null);
            Type[] args = Type.getArgumentTypes(method.desc);
            LabelNode start = new LabelNode();
            LabelNode end = new LabelNode();
            LabelNode handler = new LabelNode();
            wrapper.instructions.add(start);
            wrapper.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
            int slot = 1;
            for (Type arg : args) {
                wrapper.instructions.add(new VarInsnNode(arg.getOpcode(Opcodes.ILOAD), slot));
                slot += arg.getSize();
            }
            wrapper.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, node.name, method.name, method.desc,
                    false));
            wrapper.instructions.add(end);
            wrapper.instructions.add(new InsnNode(Opcodes.RETURN));
            wrapper.instructions.add(handler);
            Object[] locals = new Object[args.length + 1];
            locals[0] = node.name;
            for (int i = 0; i < args.length; i++) {
                locals[i + 1] = args[i].getSort() == Type.INT ? Opcodes.INTEGER : args[i].getInternalName();
            }
            wrapper.instructions.add(new FrameNode(Opcodes.F_FULL, locals.length, locals, 1,
                    new Object[] {"java/lang/Throwable"}));
            wrapper.instructions.add(new VarInsnNode(Opcodes.ASTORE, slot));
            wrapper.instructions.add(new VarInsnNode(Opcodes.ALOAD, args.length == 0 ? 0 : 1));
            wrapper.instructions.add(new LdcInsnNode(step));
            wrapper.instructions.add(new VarInsnNode(Opcodes.ALOAD, slot));
            wrapper.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "lazuria/tests/accept/audit/AuditLog",
                    "failed", "(Ljava/lang/Object;Ljava/lang/String;Ljava/lang/Throwable;)V", false));
            wrapper.instructions.add(new InsnNode(Opcodes.RETURN));
            wrapper.tryCatchBlocks.add(new TryCatchBlockNode(start, end, handler, "java/lang/Throwable"));
            added.add(wrapper);
        }
        if (added.isEmpty()) {
            throw new IllegalStateException("this Mixin has no " + names + " in " + node.name);
        }
        node.methods.addAll(added);
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        node.accept(writer);
        return writer.toByteArray();
    }
}
