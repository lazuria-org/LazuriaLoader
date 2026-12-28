package lazuria.mods.patches.drawing;

import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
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
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * What a player of a network game does, on its own client: a click, a dig, a use runs the mods' code there too, before the
 * host's word, and a mod that throws ended the player's game: a Zeppelin started with ThaumCraft's infuser aboard. The act
 * fails alone, and the log names it once for each cause; the host was told of a use before it ran, and shows the player
 * what came of it. An error with no mod's code in it is the game's own and goes on as before, and so does single player's.
 */
public final class InputFaultsPatch implements Adapter {
    /** In each line that tells of one: what a play looks for in a client's log. */
    public static final String MARK = " failed in what this player did, left at that: ";
    private static final String SELF = "lazuria/mods/patches/drawing/InputFaultsPatch";
    private static final String OWN = "lazuria$input$";
    private static final Map<String, Boolean> GAME = new ConcurrentHashMap<>();
    private static Predicate<String> game;
    private static FaultLines lines;

    @Override
    public String id() {
        return "mod-patch.input-faults";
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
        using(type -> {
            try {
                return context.gameClassBytes(type.replace('.', '/')) != null;
            } catch (UnsupportedOperationException unknown) {
                return true;
            }
        }, new FaultLines(context.diagnostics()));
        Mappings names = context.mappings();
        context.transforms().register("input-faults", ClassTransform.Phase.PATCH, 900, ClassTransform.Scope.GAME,
                java.util.Collections.singletonList(names.mapClass("intermediary", "net/minecraft/unmapped/C_45175654")),
                (name, bytes) -> guard(bytes));
    }

    static void using(Predicate<String> games, FaultLines log) {
        game = games;
        lines = log;
        GAME.clear();
    }

    /** It threw: the act is left at that, unless no mod's code is in it or nothing can go on. */
    public static void failed(Throwable error) throws Throwable {
        String mod = null;
        for (StackTraceElement frame : error.getStackTrace()) {
            if (mod != null || frame.getMethodName().startsWith(OWN)) {
                break; // who asked for the act is no longer about it
            }
            mod = games(frame.getClassName()) ? null : frame.getClassName();
        }
        if (mod == null || error instanceof VirtualMachineError && !(error instanceof StackOverflowError)
                || error instanceof ThreadDeath) {
            throw error;
        }
        lines.tell(InputFaultsPatch.class, mod + MARK, error);
    }

    private static boolean games(String type) {
        return GAME.computeIfAbsent(type, name -> name.startsWith("java.") || name.startsWith("jdk.") || name.startsWith("sun.")
                || name.startsWith("org.lwjgl.") || name.startsWith("lazuria.hooks.") || name.startsWith("lazuria.multiplayer.")
                || game.test(name));
    }

    /** The class with each of its public methods behind a guard: one that threw answers with nothing, or with no. */
    static byte[] guard(byte[] bytes) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        for (MethodNode own : new ArrayList<>(node.methods)) {
            if (!Modifier.isPublic(own.access) || Modifier.isStatic(own.access) || Modifier.isAbstract(own.access)
                    || own.name.startsWith("<")) {
                continue;
            }
            MethodVisitor guard = node.visitMethod(own.access, own.name, own.desc, null, null);
            own.name = OWN + own.name;
            own.access = own.access & ~Opcodes.ACC_PUBLIC | Opcodes.ACC_PRIVATE;
            write(guard, node, own.name, own.desc);
        }
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        node.accept(writer);
        return writer.toByteArray();
    }

    private static void write(MethodVisitor m, ClassNode node, String own, String desc) {
        Type answer = Type.getReturnType(desc);
        Label from = new Label();
        Label to = new Label();
        Label caught = new Label();
        m.visitCode();
        m.visitTryCatchBlock(from, to, caught, "java/lang/Throwable");
        m.visitLabel(from);
        int local = 0;
        m.visitVarInsn(Opcodes.ALOAD, local++);
        for (Type type : Type.getArgumentTypes(desc)) {
            m.visitVarInsn(type.getOpcode(Opcodes.ILOAD), local);
            local += type.getSize();
        }
        m.visitMethodInsn(Opcodes.INVOKESPECIAL, node.name, own, desc, false);
        m.visitLabel(to);
        m.visitInsn(answer.getOpcode(Opcodes.IRETURN));
        m.visitLabel(caught);
        if ((node.version & 0xFFFF) >= Opcodes.V1_6) {
            m.visitFrame(Opcodes.F_SAME1, 0, null, 1, new Object[] {"java/lang/Throwable"});
        }
        m.visitMethodInsn(Opcodes.INVOKESTATIC, SELF, "failed", "(Ljava/lang/Throwable;)V", false);
        switch (answer.getSort()) {
            case Type.VOID:
                break;
            case Type.FLOAT:
                m.visitInsn(Opcodes.FCONST_0);
                break;
            case Type.OBJECT:
            case Type.ARRAY:
                m.visitInsn(Opcodes.ACONST_NULL);
                break;
            case Type.LONG:
                m.visitInsn(Opcodes.LCONST_0);
                break;
            case Type.DOUBLE:
                m.visitInsn(Opcodes.DCONST_0);
                break;
            default:
                m.visitInsn(Opcodes.ICONST_0);
        }
        m.visitInsn(answer.getOpcode(Opcodes.IRETURN));
        m.visitMaxs(0, 0);
        m.visitEnd();
    }
}
