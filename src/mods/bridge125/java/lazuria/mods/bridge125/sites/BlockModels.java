package lazuria.mods.bridge125.sites;

import lazuria.api.ClassTransform;
import lazuria.api.Mappings;
import lazuria.mods.bridge125.translate.Era125Members;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * ModLoader 1.2.5's block models on Beta's block renderer, as a {@code PATCH}: where the renderer
 * is done with a block type it does not know, as ModLoader's patched renderer is, the mod that took
 * the type with {@code getUniqueBlockModelID} draws it ({@code api/era/Models}). Each return of
 * {@code tesselateInWorld}, {@code renderAsItem} and {@code isItem3d} passes through the helper,
 * which leaves Beta's own types as they are.
 */
public final class BlockModels implements ClassTransform {
    private static final String U = "net/minecraft/unmapped/";
    private static final String OWNER = U + "C_03670941";
    private static final String HELPERS = Era125Members.HELPERS + "Models";
    private final String renderer;
    private final String block;
    private final String worldView;
    private final String world;
    private final String tesselate;
    private final String item;
    private final String item3d;
    private final java.util.Set<String> faces = new java.util.HashSet<>();

    public BlockModels(Mappings mappings) {
        renderer = mappings.mapClass("intermediary", OWNER);
        block = "L" + mappings.mapClass("intermediary", U + "C_81592558") + ";";
        worldView = "L" + mappings.mapClass("intermediary", U + "C_46108969") + ";";
        world = mappings.mapField("intermediary", OWNER, "f_46550232", "L" + U + "C_46108969;");
        tesselate = key(mappings, "m_99270071", "(L" + U + "C_81592558;III)Z");
        item = key(mappings, "m_96377958", "(L" + U + "C_81592558;IF)V");
        item3d = key(mappings, "m_23090332", "(I)Z");
        for (String face : new String[] {"m_52572467", "m_53051530", "m_01007294", "m_11750528", "m_46310987", "m_13161429"}) {
            faces.add(key(mappings, face, "(L" + U + "C_81592558;DDDI)V"));
        }
    }

    private static String key(Mappings mappings, String name, String desc) {
        return mappings.mapMethod("intermediary", OWNER, name, desc) + mappings.mapDescriptor("intermediary", desc);
    }

    /** The runtime name of the block renderer, the transform's one target. */
    public String target() {
        return renderer;
    }

    @Override
    public byte[] transform(String name, byte[] bytes) {
        ClassWriter writer = new ClassWriter(0);
        new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9, writer) {
            @Override
            public MethodVisitor visitMethod(int access, String n, String d, String sig, String[] ex) {
                MethodVisitor next = super.visitMethod(access, n, d, sig, ex);
                String key = n + d;
                if (key.equals(tesselate)) {
                    return returns(next, Opcodes.IRETURN, true);
                } else if (key.equals(item)) {
                    return returns(next, Opcodes.RETURN, false);
                } else if (key.equals(item3d)) {
                    return returns(next, Opcodes.IRETURN, false);
                } else if (faces.contains(key)) {
                    return face(next);
                }
                return next;
            }
        }, 0);
        return writer.toByteArray();
    }

    /** A face first tells {@code Models.face(world, block)}, which binds the block's own file again in a slot. */
    private MethodVisitor face(MethodVisitor next) {
        return new MethodVisitor(Opcodes.ASM9, next) {
            @Override
            public void visitCode() {
                super.visitCode();
                super.visitVarInsn(Opcodes.ALOAD, 0);
                super.visitFieldInsn(Opcodes.GETFIELD, renderer, world, worldView);
                super.visitVarInsn(Opcodes.ALOAD, 1);
                super.visitMethodInsn(Opcodes.INVOKESTATIC, HELPERS, "face", "(" + worldView + block + ")V", false);
            }

            @Override
            public void visitMaxs(int stack, int locals) {
                super.visitMaxs(Math.max(stack, 2), locals);
            }
        };
    }

    /**
     * Before each {@code returnOp}, the helper call: {@code world(result, renderer, world, block,
     * x, y, z)}, {@code inventory(renderer, block, metadata)} or {@code item3d(result, type)}.
     */
    private MethodVisitor returns(MethodVisitor next, int returnOp, boolean inWorld) {
        return new MethodVisitor(Opcodes.ASM9, next) {
            @Override
            public void visitInsn(int opcode) {
                if (opcode == returnOp && inWorld) {
                    super.visitVarInsn(Opcodes.ALOAD, 0);
                    super.visitVarInsn(Opcodes.ALOAD, 0);
                    super.visitFieldInsn(Opcodes.GETFIELD, renderer, world, worldView);
                    super.visitVarInsn(Opcodes.ALOAD, 1);
                    super.visitVarInsn(Opcodes.ILOAD, 2);
                    super.visitVarInsn(Opcodes.ILOAD, 3);
                    super.visitVarInsn(Opcodes.ILOAD, 4);
                    super.visitMethodInsn(Opcodes.INVOKESTATIC, HELPERS, "world",
                            "(ZL" + renderer + ";" + worldView + block + "III)Z", false);
                } else if (opcode == returnOp && returnOp == Opcodes.RETURN) {
                    super.visitVarInsn(Opcodes.ALOAD, 0);
                    super.visitVarInsn(Opcodes.ALOAD, 1);
                    super.visitVarInsn(Opcodes.ILOAD, 2);
                    super.visitMethodInsn(Opcodes.INVOKESTATIC, HELPERS, "inventory",
                            "(L" + renderer + ";" + block + "I)V", false);
                } else if (opcode == returnOp) {
                    super.visitVarInsn(Opcodes.ILOAD, 0);
                    super.visitMethodInsn(Opcodes.INVOKESTATIC, HELPERS, "item3d", "(ZI)Z", false);
                }
                super.visitInsn(opcode);
            }

            @Override
            public void visitMaxs(int stack, int locals) {
                super.visitMaxs(stack + 7, locals);
            }
        };
    }
}
