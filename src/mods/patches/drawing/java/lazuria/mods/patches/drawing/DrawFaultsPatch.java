package lazuria.mods.patches.drawing;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import lazuria.api.Adapter;
import lazuria.api.AdapterContext;
import lazuria.api.Archive;
import lazuria.api.Claim;
import lazuria.api.ClassTransform;
import lazuria.api.Diagnostics;
import lazuria.api.Environment;
import lazuria.api.Mappings;
import lazuria.api.Severity;
import lazuria.api.Side;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * A mod's block whose drawing throws, on every client. The error ended the game while the chunk was drawn, and again at
 * each start near it: one machine without its block entity (IC2's Advanced Machines ask it whether they run), set by a
 * command, and nobody could come near the place any more. Such a block is left out of its chunk's picture, the tesselator
 * goes on where it was before it, and the log names it once for each cause. What is the game's own draws as before.
 */
public final class DrawFaultsPatch implements Adapter {
    /** In each line that tells of one: what a play looks for in a client's log. */
    public static final String MARK = " could not be drawn, left out of its chunk's picture: ";
    private static final String U = "net/minecraft/unmapped/";
    private static final String SELF = "lazuria/mods/patches/drawing/DrawFaultsPatch";
    private static final String OWN = "lazuria$drawn";
    private static final int FRAMES = 14;
    private static final Map<Class<?>, Boolean> MODS = new ConcurrentHashMap<>();
    private static final Set<String> TOLD = new HashSet<>();
    private static Predicate<String> game;
    private static Diagnostics diagnostics;
    private static DrawState state;

    @Override
    public String id() {
        return "mod-patch.draw-faults";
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
        String renderer = names.mapClass("intermediary", U + "C_03670941");
        String draws = names.mapMethod("intermediary", U + "C_03670941", "m_99270071", "(L" + U + "C_81592558;III)Z");
        String desc = names.mapDescriptor("intermediary", "(L" + U + "C_81592558;III)Z");
        using(type -> {
            try {
                return context.gameClassBytes(type.replace('.', '/')) != null;
            } catch (UnsupportedOperationException unknown) {
                return true;
            }
        }, new DrawState(names.mapClass("intermediary", U + "C_96603444").replace('/', '.'),
                names.mapField("intermediary", U + "C_96603444", "f_99414865", "L" + U + "C_96603444;"),
                names.mapField("intermediary", U + "C_96603444", "f_15150430", "I"),
                names.mapField("intermediary", U + "C_96603444", "f_42570949", "I")), context.diagnostics());
        context.transforms().register("draw-faults", ClassTransform.Phase.PATCH, 900, ClassTransform.Scope.GAME,
                java.util.Collections.singletonList(renderer), (name, bytes) -> guard(bytes, draws, desc));
    }

    static void using(Predicate<String> games, DrawState of, Diagnostics log) {
        game = games;
        state = of;
        diagnostics = log;
    }

    /** What the block about to be drawn may leave wrong; null for one of the game's own. */
    public static Object before(Object renderer, Object block) {
        return MODS.computeIfAbsent(block.getClass(), type -> !game.test(type.getName())) ? state.now(renderer) : null;
    }

    /** The block threw: the drawing goes on without it, unless it is the game's own or nothing can go on. */
    public static void failed(Object before, Object renderer, Object block, int x, int y, int z, Throwable error)
            throws Throwable {
        if (before == null || error instanceof VirtualMachineError && !(error instanceof StackOverflowError)
                || error instanceof ThreadDeath) {
            throw error;
        }
        state.restore(renderer, before);
        StackTraceElement[] stack = error.getStackTrace();
        String kind = block.getClass().getName() + " " + error.getClass().getName();
        if (stack.length == 0 && TOLD.contains(kind) || !TOLD.add(kind + (stack.length == 0 ? "" : " " + stack[0]))) {
            return; // thrown often, Java leaves the stack out: the same cause
        }
        TOLD.add(kind);
        StringBuilder out = new StringBuilder("the block ").append(block.getClass().getName()).append(" at ").append(x)
                .append(' ').append(y).append(' ').append(z).append(MARK).append(error);
        for (int i = 0; i < stack.length && i < FRAMES; i++) {
            out.append("\n\tat ").append(stack[i]);
        }
        diagnostics.log(Severity.WARNING, out.toString());
        System.out.println("[lazuria-loader] " + out); // where the game's own errors go, too
    }

    /**
     * The block renderer with its drawing of a block behind a guard, or null when it has none by that name. The guard is in
     * the renderer, not at its callers: a pack draws its chunks from a class of its own (MangoPack's shaders).
     */
    public static byte[] guard(byte[] bytes, String draws, String desc) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        MethodNode own = null;
        for (MethodNode method : node.methods) {
            own = method.name.equals(draws) && method.desc.equals(desc) ? method : own;
        }
        if (own == null || (own.access & (Opcodes.ACC_STATIC | Opcodes.ACC_ABSTRACT)) != 0) {
            return null;
        }
        MethodVisitor guard = node.visitMethod(own.access, draws, desc, null, null);
        own.name = OWN;
        own.access = own.access & ~(Opcodes.ACC_PUBLIC | Opcodes.ACC_PROTECTED) | Opcodes.ACC_PRIVATE;
        guard(guard, node, desc);
        ClassWriter writer = new ClassWriter(0);
        node.accept(writer);
        return writer.toByteArray();
    }

    /** {@code before = before(this, block); try { return drawn(...); } catch (Throwable t) { failed(...); return false; }} */
    private static void guard(MethodVisitor m, ClassNode node, String desc) {
        String block = desc.substring(2, desc.indexOf(';'));
        Label from = new Label();
        Label to = new Label();
        Label caught = new Label();
        m.visitCode();
        m.visitTryCatchBlock(from, to, caught, "java/lang/Throwable");
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitVarInsn(Opcodes.ALOAD, 1);
        m.visitMethodInsn(Opcodes.INVOKESTATIC, SELF, "before", "(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;", false);
        m.visitVarInsn(Opcodes.ASTORE, 5);
        m.visitLabel(from);
        m.visitVarInsn(Opcodes.ALOAD, 0);
        arguments(m);
        m.visitMethodInsn(Opcodes.INVOKESPECIAL, node.name, OWN, desc, false);
        m.visitLabel(to);
        m.visitInsn(Opcodes.IRETURN);
        m.visitLabel(caught);
        if ((node.version & 0xFFFF) >= Opcodes.V1_6) {
            m.visitFrame(Opcodes.F_FULL, 6, new Object[] {node.name, block, Opcodes.INTEGER, Opcodes.INTEGER, Opcodes.INTEGER,
                "java/lang/Object"}, 1, new Object[] {"java/lang/Throwable"});
        }
        m.visitVarInsn(Opcodes.ASTORE, 6);
        m.visitVarInsn(Opcodes.ALOAD, 5);
        m.visitVarInsn(Opcodes.ALOAD, 0);
        arguments(m);
        m.visitVarInsn(Opcodes.ALOAD, 6);
        m.visitMethodInsn(Opcodes.INVOKESTATIC, SELF, "failed",
                "(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;IIILjava/lang/Throwable;)V", false);
        m.visitInsn(Opcodes.ICONST_0);
        m.visitInsn(Opcodes.IRETURN);
        m.visitMaxs(7, 7);
        m.visitEnd();
    }

    private static void arguments(MethodVisitor m) {
        m.visitVarInsn(Opcodes.ALOAD, 1);
        for (int local = 2; local <= 4; local++) {
            m.visitVarInsn(Opcodes.ILOAD, local);
        }
    }
}
