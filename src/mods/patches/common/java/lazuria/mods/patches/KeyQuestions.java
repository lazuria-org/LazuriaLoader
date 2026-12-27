package lazuria.mods.patches;

import java.util.Arrays;
import java.util.List;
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
 * A 1.2.5 mod's questions whether a player holds a key ({@code isBoostKeyDown(player)}), asked of a host's guest: the
 * client build answers with the one keyboard it has. Each first asks the bridge's {@code GuestKeys}, and the mod's own
 * answer stands for a player that is no guest.
 */
public final class KeyQuestions {
    private static final String KEYS = "lazuria/mods/bridge125/api/guests/GuestKeys";

    private KeyQuestions() {
    }

    /** The class's questions of these names, in the order of the channel's bits. */
    public static void answer(AdapterContext context, String id, String type, String channel, String... names) {
        patch(context, id, type, names.length, asks(channel, Arrays.asList(names)), names);
    }

    static Opening asks(String channel, List<String> bits) {
        return (next, name, player) -> {
            Label own = new Label();
            ask(next, player, channel, bits.indexOf(name));
            next.visitJumpInsn(Opcodes.IFLT, own);
            ask(next, player, channel, bits.indexOf(name));
            next.visitInsn(Opcodes.IRETURN);
            return own;
        };
    }

    /** The class's methods of these names do nothing for a guest, whose own client did it. */
    public static void leave(AdapterContext context, String id, String type, String... names) {
        patch(context, id, type, names.length, (next, name, player) -> {
            Label own = new Label();
            next.visitVarInsn(Opcodes.ALOAD, 0);
            next.visitMethodInsn(Opcodes.INVOKESTATIC, KEYS, "isGuest", "(" + player + ")Z", false);
            next.visitJumpInsn(Opcodes.IFEQ, own);
            next.visitInsn(Opcodes.RETURN);
            return own;
        }, names);
    }

    private static void ask(MethodVisitor next, String player, String channel, int bit) {
        next.visitVarInsn(Opcodes.ALOAD, 0);
        next.visitLdcInsn(channel);
        next.visitLdcInsn(bit);
        next.visitMethodInsn(Opcodes.INVOKESTATIC, KEYS, "held", "(" + player + "Ljava/lang/String;I)I", false);
    }

    /** What a method opens with; the label is where its own code goes on. */
    interface Opening {
        Label write(MethodVisitor next, String name, String player);
    }

    private static void patch(AdapterContext context, String id, String type, int expected, Opening opening,
            String... names) {
        context.transforms().register(id, ClassTransform.Phase.PATCH, 0, ClassTransform.Scope.MOD,
                Arrays.asList(type, "era125/" + type), (name, bytes) -> {
                    int[] found = new int[1];
                    byte[] out = open(bytes, opening, Arrays.asList(names), found);
                    context.diagnostics().log(found[0] == expected ? Severity.INFO : Severity.WARNING, name + ": "
                            + found[0] + " of " + expected + " methods answer for a guest");
                    return out;
                });
    }

    /** Opens each static method of these names whose first argument is the player. */
    static byte[] open(byte[] bytes, Opening opening, List<String> names, int[] found) {
        ClassReader reader = new ClassReader(bytes);
        boolean frames = (reader.readInt(4) & 0xFFFF) >= Opcodes.V1_6;
        ClassWriter writer = new ClassWriter(0);
        reader.accept(new ClassVisitor(Opcodes.ASM9, writer) {
            @Override
            public MethodVisitor visitMethod(int access, String name, String desc, String sig, String[] ex) {
                MethodVisitor next = super.visitMethod(access, name, desc, sig, ex);
                if (!names.contains(name) || (access & Opcodes.ACC_STATIC) == 0 || !desc.startsWith("(L")) {
                    return next;
                }
                found[0]++;
                return new MethodVisitor(Opcodes.ASM9, next) {
                    @Override
                    public void visitCode() {
                        super.visitCode();
                        super.visitLabel(opening.write(mv, name, desc.substring(1, desc.indexOf(';') + 1)));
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
