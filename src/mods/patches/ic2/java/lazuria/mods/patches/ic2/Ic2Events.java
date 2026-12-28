package lazuria.mods.patches.ic2;

import java.util.Arrays;
import lazuria.api.AdapterContext;
import lazuria.api.ClassTransform;
import lazuria.api.Severity;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * IC2's {@code NetworkManager} of its client build plays what it should send ({@code updateTileEntityField},
 * {@code initiateTileEntityEvent}, {@code initiateItemEvent}): each first tells a host's guests ({@code GuestEvents}).
 */
final class Ic2Events {
    private static final String TYPE = "ic2/platform/NetworkManager";
    private static final String EVENTS = "lazuria/mods/bridge125/api/guests/GuestEvents";

    private Ic2Events() {
    }

    static void tell(AdapterContext context) {
        context.transforms().register("ic2-guest-events", ClassTransform.Phase.PATCH, 0, ClassTransform.Scope.MOD,
                Arrays.asList(TYPE, "era125/" + TYPE), (name, bytes) -> {
                    int[] found = new int[1];
                    byte[] out = open(bytes, found);
                    context.diagnostics().log(found[0] == 3 ? Severity.INFO : Severity.WARNING, name + ": " + found[0]
                            + " of 3 methods tell a host's guests");
                    return out;
                });
    }

    static byte[] open(byte[] bytes, int[] found) {
        ClassReader reader = new ClassReader(bytes);
        boolean frames = (reader.readInt(4) & 0xFFFF) >= Opcodes.V1_6;
        ClassWriter writer = new ClassWriter(0);
        reader.accept(new ClassVisitor(Opcodes.ASM9, writer) {
            @Override
            public MethodVisitor visitMethod(int access, String name, String desc, String sig, String[] ex) {
                MethodVisitor next = super.visitMethod(access, name, desc, sig, ex);
                String[] types = desc.substring(1).split(";");
                boolean field = name.equals("updateTileEntityField");
                boolean item = name.equals("initiateItemEvent");
                if (!field && !item && !name.equals("initiateTileEntityEvent")) {
                    return next;
                }
                found[0]++;
                return new MethodVisitor(Opcodes.ASM9, next) {
                    @Override
                    public void visitCode() {
                        super.visitCode();
                        super.visitVarInsn(Opcodes.ALOAD, 0);
                        if (field) {
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, EVENTS, "field", "(" + types[0] + ";)V", false);
                            return;
                        }
                        if (item) {
                            super.visitVarInsn(Opcodes.ALOAD, 1);
                        }
                        super.visitVarInsn(Opcodes.ILOAD, item ? 2 : 1);
                        super.visitMethodInsn(Opcodes.INVOKESTATIC, EVENTS, item ? "item" : "blockEntity",
                                "(" + types[0] + ";" + (item ? types[1] + ";" : "") + "I)Z", false);
                        Label own = new Label();
                        super.visitJumpInsn(Opcodes.IFEQ, own);
                        super.visitInsn(Opcodes.RETURN);
                        super.visitLabel(own);
                        if (frames) {
                            super.visitFrame(Opcodes.F_SAME, 0, null, 0, null);
                        }
                    }

                    @Override
                    public void visitMaxs(int stack, int locals) {
                        super.visitMaxs(Math.max(3, stack), locals);
                    }
                };
            }
        }, 0);
        return writer.toByteArray();
    }
}
