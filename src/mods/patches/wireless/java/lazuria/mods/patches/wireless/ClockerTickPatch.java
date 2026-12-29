package lazuria.mods.patches.wireless;

import lazuria.api.AdapterContext;
import lazuria.api.Lifecycle;
import lazuria.api.Mappings;
import lazuria.core.WeakIdentities;
import lazuria.mods.patches.GuestMessages;
import lazuria.mods.patches.HostedMod;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Wireless Redstone's worker changes blocks while guests break them and iterates a list the game
 * modifies under it. A clocker already gets its own block entity tick while its world runs. The worker ran in a player's
 * own game and in a guest's too, where it tore the list of what is to be drawn anew and ended the game.
 */
public final class ClockerTickPatch extends HostedMod implements Opcodes {
    private static final String SHA = "0dc5b173a8c924f60d84894e3c98e8d4993d76281b2eaafd55e7cd57bedbf982";
    private static final String WORKER = "ThreadWirelessClocker";
    private static final String TILE = "TileEntityRedstoneWirelessClocker";
    private static final String BLOCK = "BlockRedstoneWirelessClocker";
    private static final String SELF = "lazuria/mods/patches/wireless/ClockerTickPatch";
    private static long time;
    private static final WeakIdentities<Object, Pulse> PULSES = new WeakIdentities<>();

    private static final class Pulse {
        long last = -1;
    }

    @Override
    public String id() {
        return "mod-patch.clocker-tick";
    }

    @Override
    public void configure(AdapterContext context) {
        if (!GuestMessages.plays(context, SHA)) {
            return;
        }
        Mappings names = context.mappings();
        String world = names.mapDescriptor("official", "Lfd;");
        String field = names.mapField("official", "ow", "d", "Lfd;");
        context.events().on(Lifecycle.CLIENT_TICK, 0, e -> advance());
        String remote = names.mapField("official", "fd", "B", "Z");
        inWorld(context, SHA, 1, n -> tick(n, world, field, remote), WORKER, TILE);
    }

    static void advance() {
        time += 50;
    }

    /** Five of the old 10 ms samples per game tick. A clock set in the screen has a period of at least 200 ms. */
    static boolean due(long start, int period) {
        for (int step = 0; period > 0 && step < 50; step += 10) {
            if ((start + step) % period == 0) {
                return true;
            }
        }
        return false;
    }

    public static boolean switchNow(Object clock, boolean on, boolean running, int period) {
        if (!running) {
            return on;
        }
        if (!due(time, period)) {
            return false;
        }
        // Changing frequency also calls the tile's update. Two toggles would cancel this pulse.
        Pulse pulse = PULSES.getOrCreate(clock, Pulse::new);
        if (pulse.last == time) {
            return false;
        }
        pulse.last = time;
        return true;
    }

    static boolean tick(ClassNode node, String world, String field, String remote) {
        if (node.name.equals(WORKER)) {
            for (MethodNode m : node.methods) {
                if (m.name.equals("addTileEntity") && m.desc.equals("(L" + TILE + ";)V")) {
                    // Placement and first tick both enrol the same block. Neither should keep it alive.
                    m.instructions.clear();
                    m.tryCatchBlocks.clear();
                    m.localVariables = null;
                    m.visitInsn(RETURN);
                    return true;
                }
            }
            return false;
        }
        FieldInsnNode clock = null;
        MethodNode update = null;
        for (MethodNode m : node.methods) {
            if (!m.desc.equals("()V") || m.name.startsWith("<") || (m.access & ACC_STATIC) != 0) {
                continue;
            }
            for (AbstractInsnNode i : m.instructions) {
                if (i.getOpcode() == GETSTATIC && ((FieldInsnNode) i).name.equals("blockClock")) {
                    clock = (FieldInsnNode) i;
                    update = m;
                }
            }
        }
        if (update == null) {
            return false;
        }
        String name = "lazuria$pulse";
        update.instructions.insert(new MethodInsnNode(INVOKESPECIAL, TILE, name, "()V", false));
        update.instructions.insert(new org.objectweb.asm.tree.VarInsnNode(ALOAD, 0));
        MethodVisitor v = node.visitMethod(ACC_PRIVATE, name, "()V", null, null);
        v.visitCode();
        Label done = new Label();
        v.visitVarInsn(ALOAD, 0);
        v.visitFieldInsn(GETFIELD, TILE, field, world);
        v.visitFieldInsn(GETFIELD, world.substring(1, world.length() - 1), remote, "Z");
        v.visitJumpInsn(IFNE, done); // in a guest's game the host says how the clock stands
        v.visitVarInsn(ALOAD, 0);
        place(v, clock, world, field);
        v.visitMethodInsn(INVOKEVIRTUAL, BLOCK, "getState", "(" + world + "III)Z", false);
        v.visitVarInsn(ALOAD, 0);
        v.visitMethodInsn(INVOKEVIRTUAL, TILE, "getClockState", "()Z", false);
        v.visitVarInsn(ALOAD, 0);
        v.visitMethodInsn(INVOKEVIRTUAL, TILE, "getClockFreq", "()I", false);
        v.visitMethodInsn(INVOKESTATIC, SELF, "switchNow", "(Ljava/lang/Object;ZZI)Z", false);
        v.visitJumpInsn(IFEQ, done);
        place(v, clock, world, field);
        v.visitMethodInsn(INVOKEVIRTUAL, BLOCK, "toggleState", "(" + world + "III)V", false);
        v.visitLabel(done);
        if ((node.version & 0xFFFF) >= V1_6) {
            v.visitFrame(F_SAME, 0, null, 0, null);
        }
        v.visitInsn(RETURN);
        v.visitMaxs(7, 1);
        v.visitEnd();
        return true;
    }

    private static void place(MethodVisitor v, FieldInsnNode clock, String world, String field) {
        v.visitFieldInsn(GETSTATIC, clock.owner, clock.name, clock.desc);
        v.visitTypeInsn(CHECKCAST, BLOCK);
        v.visitVarInsn(ALOAD, 0);
        v.visitFieldInsn(GETFIELD, TILE, field, world);
        for (int axis = 0; axis < 3; axis++) {
            v.visitVarInsn(ALOAD, 0);
            v.visitInsn(ICONST_0 + axis);
            v.visitMethodInsn(INVOKEVIRTUAL, TILE, "getBlockCoord", "(I)I", false);
        }
    }
}
