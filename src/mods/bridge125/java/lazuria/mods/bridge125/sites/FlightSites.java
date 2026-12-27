package lazuria.mods.bridge125.sites;

import java.util.Collections;
import java.util.Set;
import lazuria.api.ClassTransform;
import lazuria.api.Mappings;
import lazuria.mods.bridge125.translate.Era125Members;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * Where 1.2.5's player flies, Beta's asks {@code api/era/moves/Flight}, as a {@code PATCH} of {@code PlayerEntity}:
 * at the start and end of its own tick (the keys, the landing), around the mob's movement by its keys (the push and the
 * glide), and at the start of its fall, which ends there for a player a mod lets fly.
 */
public final class FlightSites implements ClassTransform {
    private static final String U = "net/minecraft/unmapped/";
    private static final String FLIGHT = Era125Members.HELPERS + "moves/Flight";
    private final String player;
    private final String tick;
    private final String move;
    private final String fall;

    public FlightSites(Mappings m) {
        player = m.mapClass("intermediary", U + "C_40996800");
        tick = m.mapMethod("intermediary", U + "C_74425583", "m_11642923", "()V") + "()V";
        move = m.mapMethod("intermediary", U + "C_74425583", "m_52468627", "(FF)V") + "(FF)V";
        fall = m.mapMethod("intermediary", U + "C_42232651", "m_43538800", "(F)V") + "(F)V";
    }

    public Set<String> targets() {
        return Collections.singleton(player);
    }

    @Override
    public byte[] transform(String name, byte[] bytes) {
        ClassReader reader = new ClassReader(bytes);
        boolean frames = (reader.readInt(4) & 0xFFFF) >= Opcodes.V1_6;
        ClassWriter writer = new ClassWriter(0);
        reader.accept(new ClassVisitor(Opcodes.ASM9, writer) {
            @Override
            public MethodVisitor visitMethod(int access, String n, String d, String sig, String[] ex) {
                MethodVisitor next = super.visitMethod(access, n, d, sig, ex);
                String method = n + d;
                return method.equals(tick) || method.equals(move) || method.equals(fall)
                        ? new Asking(next, method, frames) : next;
            }
        }, 0);
        return writer.toByteArray();
    }

    private final class Asking extends MethodVisitor {
        private final String method;
        private final boolean frames;

        Asking(MethodVisitor next, String method, boolean frames) {
            super(Opcodes.ASM9, next);
            this.method = method;
            this.frames = frames;
        }

        @Override
        public void visitCode() {
            super.visitCode();
            if (method.equals(tick)) {
                ask("before");
            } else if (method.equals(fall)) {
                Label beta = new Label();
                super.visitVarInsn(Opcodes.ALOAD, 0);
                super.visitMethodInsn(Opcodes.INVOKESTATIC, FLIGHT, "fallsSoftly", "(L" + player + ";)Z", false);
                super.visitJumpInsn(Opcodes.IFEQ, beta);
                super.visitInsn(Opcodes.RETURN);
                super.visitLabel(beta);
                if (frames) {
                    super.visitFrame(Opcodes.F_SAME, 0, null, 0, null);
                }
            }
        }

        @Override
        public void visitMethodInsn(int opcode, String owner, String n, String d, boolean itf) {
            boolean moves = method.equals(move) && opcode == Opcodes.INVOKESPECIAL && move.equals(n + d);
            if (moves) {
                super.visitVarInsn(Opcodes.ALOAD, 0);
                super.visitVarInsn(Opcodes.FLOAD, 1);
                super.visitVarInsn(Opcodes.FLOAD, 2);
                super.visitMethodInsn(Opcodes.INVOKESTATIC, FLIGHT, "push", "(L" + player + ";FF)V", false);
            }
            super.visitMethodInsn(opcode, owner, n, d, itf);
            if (moves) {
                ask("glide");
            }
        }

        @Override
        public void visitInsn(int opcode) {
            if (opcode == Opcodes.RETURN && method.equals(tick)) {
                ask("after");
            }
            super.visitInsn(opcode);
        }

        private void ask(String what) {
            super.visitVarInsn(Opcodes.ALOAD, 0);
            super.visitMethodInsn(Opcodes.INVOKESTATIC, FLIGHT, what, "(L" + player + ";)V", false);
        }

        @Override
        public void visitMaxs(int stack, int locals) {
            super.visitMaxs(stack + 3, locals);
        }
    }
}
