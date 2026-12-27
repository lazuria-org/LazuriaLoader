package lazuria.mods.patches;

import java.util.Arrays;
import lazuria.api.AdapterContext;
import lazuria.api.ClassTransform;
import lazuria.api.Severity;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * A worn item's tick ({@code onTick(player, stack)}) that reads its wearer's upward motion, on a host: for a guest it
 * reads what the guest's client did ({@code GuestMotion}), and the push it gives stays with that client.
 */
public final class WornMotion {
    private static final String MOTION = "lazuria/mods/bridge125/api/guests/GuestMotion";

    private WornMotion() {
    }

    public static void read(AdapterContext context, String id, String type) {
        context.transforms().register(id, ClassTransform.Phase.PATCH, 0, ClassTransform.Scope.MOD,
                Arrays.asList(type, "era125/" + type), (name, bytes) -> {
                    int[] found = new int[1];
                    byte[] out = wrap(bytes, found);
                    context.diagnostics().log(found[0] == 1 ? Severity.INFO : Severity.WARNING, name + ": " + found[0]
                            + " of 1 worn tick reads a guest's motion");
                    return out;
                });
    }

    static byte[] wrap(byte[] bytes, int[] found) {
        ClassWriter writer = new ClassWriter(0);
        new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9, writer) {
            @Override
            public MethodVisitor visitMethod(int access, String name, String desc, String sig, String[] ex) {
                MethodVisitor next = super.visitMethod(access, name, desc, sig, ex);
                if (!name.equals("onTick") || !desc.startsWith("(L") || !desc.endsWith(")Z")) {
                    return next;
                }
                found[0]++;
                String player = "(" + desc.substring(1, desc.indexOf(';') + 1) + ")V";
                return new MethodVisitor(Opcodes.ASM9, next) {
                    @Override
                    public void visitCode() {
                        super.visitCode();
                        tell("lend");
                    }

                    @Override
                    public void visitInsn(int opcode) {
                        if (opcode == Opcodes.IRETURN) {
                            tell("takeBack");
                        }
                        super.visitInsn(opcode);
                    }

                    private void tell(String what) {
                        super.visitVarInsn(Opcodes.ALOAD, 1);
                        super.visitMethodInsn(Opcodes.INVOKESTATIC, MOTION, what, player, false);
                    }

                    @Override
                    public void visitMaxs(int stack, int locals) {
                        super.visitMaxs(stack + 1, locals);
                    }
                };
            }
        }, 0);
        return writer.toByteArray();
    }
}
