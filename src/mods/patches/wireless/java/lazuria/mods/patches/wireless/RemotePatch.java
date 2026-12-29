package lazuria.mods.patches.wireless;

import java.util.ArrayDeque;
import java.util.Queue;
import java.util.function.IntConsumer;
import lazuria.api.AdapterContext;
import lazuria.api.Lifecycle;
import lazuria.mods.patches.GuestMessages;
import lazuria.mods.patches.HostedMod;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** The game's world can change even between a remote button press and the start of its worker. */
public final class RemotePatch extends HostedMod implements Opcodes {
    private static final String SHA = "d103a077299d06dfb50ccf766f72db4e910a0c08ddf70f303dd5d314010a608d";
    private static final String SELF = "lazuria/mods/patches/wireless/RemotePatch";
    private static final Queue<Pulse> PULSES = new ArrayDeque<>();
    private static int tick;

    private static final class Pulse {
        final int end = tick + 20;
        final IntConsumer release;
        final int frequency;

        Pulse(IntConsumer release, int frequency) {
            this.release = release;
            this.frequency = frequency;
        }
    }

    @Override
    public String id() {
        return "mod-patch.wireless-remote";
    }

    @Override
    public void configure(AdapterContext context) {
        if (GuestMessages.plays(context, SHA) && !context.environment().property("host.mode", "off").equals("off")) {
            context.events().on(Lifecycle.CLIENT_TICK, 0, e -> advance());
            patch(context, SHA, RemotePatch::pulse, "GuiRedstoneWirelessRemote", "ThreadWirelessRemote");
        }
    }

    public static void releaseAfter(IntConsumer release, int frequency) {
        PULSES.add(new Pulse(release, frequency));
    }

    static void advance() {
        tick++;
        while (!PULSES.isEmpty() && tick - PULSES.peek().end >= 0) {
            Pulse pulse = PULSES.remove();
            pulse.release.accept(pulse.frequency);
        }
    }

    static boolean pulse(ClassNode node) {
        for (MethodNode m : node.methods) {
            if (m.name.equals("run") && m.desc.equals("()V")) {
                return split(node, m);
            }
            for (AbstractInsnNode i : m.instructions) {
                if (call(i, "java/lang/Thread", "start")) {
                    ((MethodInsnNode) i).name = "run";
                    return true;
                }
            }
        }
        return false;
    }

    /** Keep the original release code and its frequency even if the user retunes during the pulse. */
    private static boolean split(ClassNode node, MethodNode run) {
        FieldInsnNode world = null;
        AbstractInsnNode wait = null;
        AbstractInsnNode release = null;
        int reads = 0;
        for (AbstractInsnNode i : run.instructions.toArray()) {
            if (i instanceof FieldInsnNode && ((FieldInsnNode) i).name.equals("world")) {
                world = (FieldInsnNode) i;
            }
            if (world != null && i.getOpcode() == INVOKESTATIC && i.getNext() instanceof FieldInsnNode
                    && ((FieldInsnNode) i.getNext()).desc.equals(world.desc)) {
                run.instructions.set(i.getNext(), world.clone(null));
                run.instructions.set(i, new VarInsnNode(ALOAD, 0));
                reads++;
            } else if (call(i, "java/lang/Thread", "sleep")) {
                wait = i.getPrevious();
            } else if (wait != null && release == null && i.getOpcode() == INVOKESTATIC) {
                release = i;
            }
        }
        if (reads != 3 || wait == null || release == null || wait.getOpcode() != LDC) {
            return false;
        }
        node.interfaces.add("java/util/function/IntConsumer");
        MethodNode end = new MethodNode(ACC_PUBLIC, "accept", "(I)V", null, null);
        node.methods.add(end);
        for (AbstractInsnNode i = release; i != null; i = i.getNext()) {
            if (i.getOpcode() >= 0) {
                end.instructions.add(i.clone(null));
            }
        }
        run.tryCatchBlocks.clear();
        run.localVariables = null;
        AbstractInsnNode last = run.instructions.getLast();
        while (last.getOpcode() < 0) {
            last = last.getPrevious();
        }
        if (last.getOpcode() != RETURN) {
            return false;
        }
        while (last.getPrevious().getOpcode() < 0) {
            last = last.getPrevious();
        }
        // Keep the button's null branch to the original return and its stack map.
        run.instructions.insertBefore(wait, new VarInsnNode(ALOAD, 0));
        run.instructions.insertBefore(wait, new VarInsnNode(ILOAD, 1));
        run.instructions.insertBefore(wait, new MethodInsnNode(INVOKESTATIC, SELF, "releaseAfter", "(Ljava/util/function/IntConsumer;I)V", false));
        while (wait != last) {
            AbstractInsnNode remove = wait;
            wait = wait.getNext();
            run.instructions.remove(remove);
        }
        return true;
    }

    private static boolean call(AbstractInsnNode i, String owner, String name) {
        return i instanceof MethodInsnNode && ((MethodInsnNode) i).owner.equals(owner) && ((MethodInsnNode) i).name.equals(name);
    }
}
