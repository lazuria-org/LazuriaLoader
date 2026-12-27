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
 * Gives Beta's item stack 1.2.5's tag ({@code stackTagCompound}), as a {@code PATCH} of the game's
 * {@code ItemStack}: a public field {@link #FIELD}, saved as {@code tag} beside {@code id},
 * {@code Count} and {@code Damage} (Beta's reader skips keys it does not know), copied by
 * {@code copy} and {@code split}, and compared by the instance {@code matches} (1.2.5's
 * {@code isItemStackEqual}). The work is done by {@code api/era/ItemStacks}.
 */
public final class StackTags implements ClassTransform {
    /** The added field, of the runtime {@code NbtCompound} type. */
    static final String FIELD = "lazuria$tag";
    static final String STACK = "net/minecraft/unmapped/C_88708284";
    private static final String COMPOUND = "net/minecraft/unmapped/C_74087615";
    private static final String HELPERS = Era125Members.HELPERS + "ItemStacks";
    private final Mappings mappings;
    private final String stack;
    private final String compound;

    public StackTags(Mappings mappings) {
        this.mappings = mappings;
        this.stack = mappings.mapClass("intermediary", STACK);
        this.compound = mappings.mapClass("intermediary", COMPOUND);
    }

    /** The runtime name of the game's item stack class, the transform's one target. */
    public String target() {
        return stack;
    }

    private String method(String name, String desc) {
        return mappings.mapMethod("intermediary", STACK, name, desc) + mappings.mapDescriptor("intermediary", desc);
    }

    @Override
    public byte[] transform(String name, byte[] bytes) {
        String write = method("m_58480627", "(L" + COMPOUND + ";)L" + COMPOUND + ";");
        String read = method("m_76047407", "(L" + COMPOUND + ";)V");
        String copy = method("m_73216943", "()L" + STACK + ";");
        String split = method("m_67861752", "(I)L" + STACK + ";");
        String matches = method("m_08870726", "(L" + STACK + ";)Z");
        String s = "L" + stack + ";";
        String c = "L" + compound + ";";
        ClassWriter writer = new ClassWriter(0);
        new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9, writer) {
            @Override
            public MethodVisitor visitMethod(int access, String n, String d, String sig, String[] ex) {
                MethodVisitor next = super.visitMethod(access, n, d, sig, ex);
                String key = n + d;
                if (key.equals(write)) {
                    return before(next, Opcodes.ARETURN, "written", "(" + s + c + ")V", 1);
                } else if (key.equals(read)) {
                    return before(next, Opcodes.RETURN, "read", "(" + s + c + ")V", 1);
                } else if (key.equals(copy) || key.equals(split)) {
                    return before(next, Opcodes.ARETURN, "copied", "(" + s + s + ")" + s, 0);
                } else if (key.equals(matches)) {
                    return before(next, Opcodes.IRETURN, "andTags", "(Z" + s + s + ")Z", 1);
                }
                return next;
            }

            @Override
            public void visitEnd() {
                super.visitField(Opcodes.ACC_PUBLIC, FIELD, c, null, null).visitEnd();
                super.visitEnd();
            }
        }, 0);
        return writer.toByteArray();
    }

    /**
     * Before each {@code returnOp}: pushes {@code this} (and argument 1 when {@code argument} is 1)
     * and calls the helper. A helper whose descriptor starts with the returned value's type takes
     * it and gives back the value to return; {@code written} and {@code read} leave it in place.
     */
    private static MethodVisitor before(MethodVisitor next, int returnOp, String helper, String desc, int argument) {
        return new MethodVisitor(Opcodes.ASM9, next) {
            @Override
            public void visitInsn(int opcode) {
                if (opcode == returnOp) {
                    super.visitVarInsn(Opcodes.ALOAD, 0);
                    if (argument == 1) {
                        super.visitVarInsn(Opcodes.ALOAD, 1);
                    }
                    super.visitMethodInsn(Opcodes.INVOKESTATIC, HELPERS, helper, desc, false);
                }
                super.visitInsn(opcode);
            }

            @Override
            public void visitMaxs(int stack, int locals) {
                super.visitMaxs(stack + 2, locals);
            }
        };
    }
}
