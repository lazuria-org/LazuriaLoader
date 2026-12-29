package lazuria.multiplayer.modcode;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Predicate;
import lazuria.api.AdapterContext;
import lazuria.api.ClassTransform;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TryCatchBlockNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * A joined client whose game fails tells its host why it goes (rule {@code guest.failure-told}): the error, the first
 * method of a mod's in its stack, and as much of its message as the game's own word of a leaving has room for. The game
 * catches what fails in its loop and ends; a pack's own copy of the game may catch more and show a screen instead. Each of
 * those places in the loop tells of the error first.
 */
public final class GameFailure implements Opcodes {
    /** What the client's word begins with. */
    public static final String MARK = "game failed: ";
    /** Fired with the game and the error. */
    public static final String EVENT = "guest.game-failed";
    /** The longest text the game reads as the reason of a leaving. */
    static final int MOST = 100;
    private static final List<String> FAILURES = java.util.Arrays.asList("java/lang/Throwable", "java/lang/Error",
            "java/lang/RuntimeException", "java/lang/OutOfMemoryError");
    private static final String BRIDGED = "era125.";

    private GameFailure() {
    }

    public static void register(AdapterContext context, boolean join) {
        if (!join) {
            return;
        }
        context.transforms().register("game-failure", ClassTransform.Phase.PATCH, 0, ClassTransform.Scope.ANY,
                Collections.singleton("net/minecraft/client/Minecraft"), (name, bytes) -> {
                    ClassNode node = new ClassNode();
                    new ClassReader(bytes).accept(node, 0);
                    if (loop(node) == 0) {
                        return null;
                    }
                    ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
                    node.accept(writer);
                    return writer.toByteArray();
                });
    }

    /** How many places of the game's loop now tell of what they catch. */
    static int loop(ClassNode game) {
        List<AbstractInsnNode> done = new ArrayList<>();
        for (MethodNode m : game.methods) {
            if (!m.name.equals("run") || !m.desc.equals("()V")) {
                continue;
            }
            for (TryCatchBlockNode caught : m.tryCatchBlocks) {
                AbstractInsnNode kept = caught.handler;
                while (kept != null && kept.getOpcode() < 0) {
                    kept = kept.getNext();
                }
                if (FAILURES.contains(caught.type) && kept != null && kept.getOpcode() == ASTORE && !done.contains(kept)) {
                    done.add(kept);
                    m.instructions.insert(kept, tell(((VarInsnNode) kept).var));
                }
            }
        }
        return done.size();
    }

    private static InsnList tell(int error) {
        InsnList out = new InsnList();
        out.add(new LdcInsnNode(EVENT));
        out.add(new InsnNode(ICONST_2));
        out.add(new TypeInsnNode(ANEWARRAY, "java/lang/Object"));
        for (int i = 0; i < 2; i++) {
            out.add(new InsnNode(DUP));
            out.add(new InsnNode(i == 0 ? ICONST_0 : ICONST_1));
            out.add(new VarInsnNode(ALOAD, i == 0 ? 0 : error));
            out.add(new InsnNode(AASTORE));
        }
        out.add(new MethodInsnNode(INVOKESTATIC, "lazuria/core/Hooks", "fire",
                "(Ljava/lang/String;[Ljava/lang/Object;)Llazuria/api/Event;", false));
        out.add(new InsnNode(POP));
        return out;
    }

    /** What the client tells of the error; {@code mods}: whether a class of that name is a mod's. */
    public static String words(Throwable error, Predicate<String> mods) {
        List<Throwable> causes = new ArrayList<>();
        for (Throwable each = error; each != null && !causes.contains(each); each = each.getCause()) {
            causes.add(0, each); // the first cause first
        }
        String at = null;
        for (Throwable each : causes) {
            for (StackTraceElement frame : each.getStackTrace()) {
                if (at == null && mods.test(frame.getClassName())) {
                    String type = frame.getClassName();
                    at = (type.startsWith(BRIDGED) ? type.substring(BRIDGED.length()) : type) + "." + frame.getMethodName();
                }
            }
        }
        Throwable first = causes.get(0);
        String message = first.getMessage();
        String home = System.getProperty("user.home", "");
        if (message != null && !home.isEmpty()) {
            message = message.replace(home, "~"); // a player's own name is often in it
        }
        return plain(MARK + first.getClass().getSimpleName() + (at == null ? "" : ", in " + at)
                + (message == null || message.isEmpty() ? "" : ": " + message));
    }

    /** The reason a host logs for a client that says its game failed, or null when it says something else. */
    public static String told(String reason) {
        return reason != null && reason.startsWith(MARK) ? plain(reason) : null;
    }

    /** One short line of plain characters, whoever wrote it. */
    private static String plain(String text) {
        StringBuilder out = new StringBuilder();
        int most = text.length() > MOST ? MOST - 3 : text.length();
        for (int i = 0; i < most; i++) {
            char c = text.charAt(i);
            out.append(c < ' ' || c > '~' ? '?' : c);
        }
        return out.append(text.length() > MOST ? "..." : "").toString();
    }
}
