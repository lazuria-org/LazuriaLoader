package lazuria.mods.patches.drawing;

import java.util.Collections;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import lazuria.api.Adapter;
import lazuria.api.AdapterContext;
import lazuria.api.Archive;
import lazuria.api.Claim;
import lazuria.api.ClassTransform;
import lazuria.api.Environment;
import lazuria.api.Mappings;
import lazuria.api.Side;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * The world's picture keeps a plain list of the parts to be drawn anew. A mod that changes blocks from a thread of its own
 * adds to it while the game does: the list then holds a gap, the next frame throws, and the player is back at the title.
 * What another thread marks waits here for the game's next look at the list.
 */
public final class RedrawMarksPatch implements Adapter {
    private static final String SELF = "lazuria/mods/patches/drawing/RedrawMarksPatch";
    private static final String OWN = "lazuria$marked";
    private static final String BOX = "(IIIIII)V";
    private static final Queue<Object[]> WAITING = new ConcurrentLinkedQueue<>();
    private static volatile Thread game;

    /** The picture, asked to mark a box itself. */
    public interface Picture {
        void lazuria$mark(int x1, int y1, int z1, int x2, int y2, int z2);
    }

    @Override
    public String id() {
        return "mod-patch.redraw-marks";
    }

    @Override
    public int priority() {
        return 900;
    }

    @Override
    public Claim classify(Archive archive, Environment environment) {
        return Claim.none();
    }

    @Override
    public void configure(AdapterContext context) {
        if (context.environment().side() != Side.CLIENT) {
            return;
        }
        Mappings names = context.mappings();
        String marks = names.mapMethod("official", "n", "a", BOX);
        String draws = names.mapMethod("official", "n", "a", "(Lls;Z)Z");
        String desc = names.mapDescriptor("official", "(Lls;Z)Z");
        context.transforms().register("redraw-marks", ClassTransform.Phase.PATCH, 900, ClassTransform.Scope.GAME,
                Collections.singletonList(names.mapClass("official", "n")), (name, bytes) -> guard(bytes, marks, draws, desc));
    }

    /** Whether the box waits: another thread than the one that draws has marked it. */
    public static boolean elsewhere(Object picture, int x1, int y1, int z1, int x2, int y2, int z2) {
        Thread draws = game;
        if (draws == null || draws == Thread.currentThread()) {
            return false;
        }
        WAITING.add(new Object[] {picture, new int[] {x1, y1, z1, x2, y2, z2}});
        return true;
    }

    /** The game is about to go through its list: what waits for this picture comes into it. */
    public static void look(Object picture) {
        game = Thread.currentThread();
        for (Object[] each = WAITING.poll(); each != null; each = WAITING.poll()) {
            if (each[0] == picture) {
                int[] box = (int[]) each[1];
                ((Picture) picture).lazuria$mark(box[0], box[1], box[2], box[3], box[4], box[5]);
            }
        }
    }

    /** The class with both at the head of its two methods, or null when it has not both. */
    static byte[] guard(byte[] bytes, String marks, String draws, String desc) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        MethodNode mark = null;
        MethodNode draw = null;
        for (MethodNode method : node.methods) {
            mark = method.name.equals(marks) && method.desc.equals(BOX) ? method : mark;
            draw = method.name.equals(draws) && method.desc.equals(desc) ? method : draw;
        }
        if (mark == null || draw == null) {
            return null;
        }
        InsnList look = new InsnList();
        look.add(new VarInsnNode(Opcodes.ALOAD, 0));
        look.add(new MethodInsnNode(Opcodes.INVOKESTATIC, SELF, "look", "(Ljava/lang/Object;)V", false));
        draw.instructions.insert(look);
        MethodVisitor asked = node.visitMethod(mark.access, marks, BOX, null, null);
        mark.name = OWN;
        mark.access = mark.access & ~(Opcodes.ACC_PUBLIC | Opcodes.ACC_PROTECTED) | Opcodes.ACC_PRIVATE;
        Label waits = new Label();
        asked.visitCode();
        box(asked);
        asked.visitMethodInsn(Opcodes.INVOKESTATIC, SELF, "elsewhere", "(Ljava/lang/Object;IIIIII)Z", false);
        asked.visitJumpInsn(Opcodes.IFNE, waits);
        box(asked);
        asked.visitMethodInsn(Opcodes.INVOKESPECIAL, node.name, OWN, BOX, false);
        asked.visitLabel(waits);
        if ((node.version & 0xFFFF) >= Opcodes.V1_6) {
            asked.visitFrame(Opcodes.F_SAME, 0, null, 0, null);
        }
        asked.visitInsn(Opcodes.RETURN);
        asked.visitMaxs(7, 7);
        asked.visitEnd();
        MethodVisitor own = node.visitMethod(Opcodes.ACC_PUBLIC, "lazuria$mark", BOX, null, null);
        own.visitCode();
        box(own);
        own.visitMethodInsn(Opcodes.INVOKESPECIAL, node.name, OWN, BOX, false);
        own.visitInsn(Opcodes.RETURN);
        own.visitMaxs(7, 7);
        own.visitEnd();
        node.interfaces.add(SELF + "$Picture");
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        node.accept(writer);
        return writer.toByteArray();
    }

    private static void box(MethodVisitor m) {
        m.visitVarInsn(Opcodes.ALOAD, 0);
        for (int i = 1; i <= 6; i++) {
            m.visitVarInsn(Opcodes.ILOAD, i);
        }
    }
}
