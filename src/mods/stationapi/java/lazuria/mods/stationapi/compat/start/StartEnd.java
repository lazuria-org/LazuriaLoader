package lazuria.mods.stationapi.compat.start;

import java.util.ArrayList;
import java.util.List;
import lazuria.mods.stationapi.compat.blocks.StationIds;
import lazuria.mods.stationapi.compat.recipes.RecipePlan;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * The end of the game's start where its title screen opens, when ModLoader and StationAPI share the game
 * (docs/resolver/start.md, "The start's end"). The game's start ({@code Minecraft.init}) opens the title
 * screen as its last act, and Fabric mods do their start's end work after it: StationAPI registers the game's
 * dimensions at the start's tail, and posts its init-finished event and checks its registries after the start
 * returns to {@code run}. A ModLoader mod may run the whole game loop inside that title screen (BetaTweaks'
 * {@code GuiInitialHijack} does, until a world opens), so a world would open before that work and find no
 * dimension. A {@code PATCH} (after Mixin) moves the mixin callbacks that need nothing from their call (the
 * {@code this, null} calls Mixin makes for a callback that ignores its {@code CallbackInfo}) from the start's
 * tail and from right after the start in {@code run} to just before each title screen opening, in their order,
 * then records the mod dimensions ({@link StationIds#dimensions}). Callbacks of another shape stay where
 * they are.
 */
public final class StartEnd {
    public static final String MINECRAFT = ModLoaderTiming.MINECRAFT;
    private static final String START = "m_81815981";
    private static final String RUN = "run";
    private static final String OPEN_SCREEN = "m_52715402";
    private static final String SCREEN = "net/minecraft/unmapped/C_85740840";
    private static final String CALLBACK = "(Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfo;)V";
    private static final String ENDED = StartEnd.class.getName().replace('.', '/');

    private StartEnd() {
    }

    /** Records the mod dimensions and settles the recipe plan once the start's end work has run. */
    public static void ended(Object minecraft) {
        try {
            StationIds.dimensions(minecraft.getClass().getClassLoader());
        } catch (ReflectiveOperationException | java.io.IOException error) {
            throw new IllegalStateException("resolver-ids dimensions: " + error, error);
        }
        try {
            RecipePlan.settleRecipes(minecraft.getClass().getClassLoader());
        } catch (ReflectiveOperationException | java.io.IOException error) {
            throw new IllegalStateException("recipe plan: " + error, error);
        }
    }

    /** The patched class, or null when the start opens no title screen at its end. */
    public static byte[] patch(byte[] bytes) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        MethodNode start = method(node, START, "()V");
        if (start == null) {
            return null;
        }
        List<AbstractInsnNode> openings = openings(start);
        if (openings.isEmpty()) {
            return null;
        }
        List<MethodInsnNode> moved = new ArrayList<>(tail(start, openings.get(openings.size() - 1)));
        MethodNode run = method(node, RUN, "()V");
        if (run != null) {
            moved.addAll(afterStart(run));
        }
        for (MethodInsnNode call : moved) {
            InsnList owner = start.instructions.contains(call) ? start.instructions : run.instructions;
            owner.remove(call.getPrevious().getPrevious());
            owner.remove(call.getPrevious());
            owner.remove(call);
        }
        for (AbstractInsnNode opening : openings) {
            InsnList calls = new InsnList();
            for (MethodInsnNode call : moved) {
                calls.add(new VarInsnNode(Opcodes.ALOAD, 0));
                calls.add(new InsnNode(Opcodes.ACONST_NULL));
                calls.add(new MethodInsnNode(call.getOpcode(), call.owner, call.name, call.desc, call.itf));
            }
            calls.add(new VarInsnNode(Opcodes.ALOAD, 0));
            calls.add(new MethodInsnNode(Opcodes.INVOKESTATIC, ENDED, "ended", "(Ljava/lang/Object;)V", false));
            start.instructions.insertBefore(opening, calls);
        }
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        node.accept(writer);
        return writer.toByteArray();
    }

    private static MethodNode method(ClassNode node, String name, String desc) {
        for (MethodNode method : node.methods) {
            if (method.name.equals(name) && method.desc.equals(desc)) {
                return method;
            }
        }
        return null;
    }

    /**
     * The title screen openings: each {@code openScreen} call of the start after which only moved callbacks,
     * jumps forward and the loader's own hooks come before the start returns.
     */
    static List<AbstractInsnNode> openings(MethodNode start) {
        List<AbstractInsnNode> out = new ArrayList<>();
        for (AbstractInsnNode insn : start.instructions.toArray()) {
            if ((isCall(insn, OPEN_SCREEN) || wrappedOpening(insn)) && endsAfter(insn.getNext())) {
                out.add(insn);
            }
        }
        return out;
    }

    /**
     * An {@code openScreen} call a mod wrapped (MixinExtras' {@code @WrapOperation}: UniTweaks' title screen
     * choice): the start calls the wrapper with the game and the screen, and the wrapper opens it.
     */
    private static boolean wrappedOpening(AbstractInsnNode insn) {
        if (!(insn instanceof MethodInsnNode) || !((MethodInsnNode) insn).owner.equals(MINECRAFT)
                || !((MethodInsnNode) insn).name.startsWith("wrapOperation$")) {
            return false;
        }
        org.objectweb.asm.Type[] args = org.objectweb.asm.Type.getArgumentTypes(((MethodInsnNode) insn).desc);
        return args.length == 3 && args[0].getInternalName().equals(MINECRAFT) && args[1].getInternalName()
                .equals(SCREEN) && ((MethodInsnNode) insn).desc.endsWith(")V");
    }

    private static boolean endsAfter(AbstractInsnNode from) {
        AbstractInsnNode insn = from;
        for (int steps = 0; insn != null && steps < 64; steps++) {
            if (insn.getOpcode() == Opcodes.RETURN) {
                return true;
            }
            if (insn.getOpcode() == Opcodes.GOTO) {
                insn = ((JumpInsnNode) insn).label;
            } else if (insn.getOpcode() >= 0 && !nullCallback(insn) && !loaderHook(insn)) {
                return false;
            }
            insn = insn.getNext();
        }
        return false;
    }

    /** The {@code this, null} callback calls after the last title screen opening of the start. */
    private static List<MethodInsnNode> tail(MethodNode start, AbstractInsnNode last) {
        List<MethodInsnNode> out = new ArrayList<>();
        for (AbstractInsnNode insn = last.getNext(); insn != null; insn = insn.getNext()) {
            if (insn instanceof MethodInsnNode && callback((MethodInsnNode) insn)) {
                out.add((MethodInsnNode) insn);
            }
        }
        return out;
    }

    /** The {@code this, null} callback calls right after {@code run} calls the start. */
    private static List<MethodInsnNode> afterStart(MethodNode run) {
        List<MethodInsnNode> out = new ArrayList<>();
        for (AbstractInsnNode insn : run.instructions.toArray()) {
            if (!isCall(insn, START)) {
                continue;
            }
            for (AbstractInsnNode next = insn.getNext(); next != null; next = next.getNext()) {
                if (next instanceof MethodInsnNode && callback((MethodInsnNode) next)) {
                    out.add((MethodInsnNode) next);
                } else if (next.getOpcode() >= 0 && !nullCallback(next)) {
                    break;
                }
            }
            break;
        }
        return out;
    }

    private static boolean isCall(AbstractInsnNode insn, String name) {
        return insn instanceof MethodInsnNode && ((MethodInsnNode) insn).owner.equals(MINECRAFT)
                && ((MethodInsnNode) insn).name.equals(name);
    }

    /** A mixin callback that takes its {@code CallbackInfo} as null: {@code this, null, call}. */
    private static boolean callback(MethodInsnNode call) {
        AbstractInsnNode arg = call.getPrevious();
        return call.owner.equals(MINECRAFT) && call.name.startsWith("handler$") && call.desc.equals(CALLBACK)
                && arg != null && arg.getOpcode() == Opcodes.ACONST_NULL && arg.getPrevious() != null
                && arg.getPrevious().getOpcode() == Opcodes.ALOAD && ((VarInsnNode) arg.getPrevious()).var == 0;
    }

    /** Part of a {@code this, null, call} callback call. */
    private static boolean nullCallback(AbstractInsnNode insn) {
        AbstractInsnNode call = insn;
        for (int i = 0; i < 2 && call != null && !(call instanceof MethodInsnNode); i++) {
            call = call.getNext();
        }
        return call instanceof MethodInsnNode && callback((MethodInsnNode) call)
                && (insn == call || insn == call.getPrevious() || insn == call.getPrevious().getPrevious());
    }

    /** The loader's own hook at the start's end ({@code ALOAD 0; INVOKESTATIC lazuria/...}). */
    private static boolean loaderHook(AbstractInsnNode insn) {
        AbstractInsnNode call = insn.getOpcode() == Opcodes.ALOAD ? insn.getNext() : insn;
        return call instanceof MethodInsnNode && call.getOpcode() == Opcodes.INVOKESTATIC
                && ((MethodInsnNode) call).owner.startsWith("lazuria/");
    }
}
