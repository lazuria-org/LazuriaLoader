package lazuria.mods.patches.wireless;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

public final class ClockerTickTests {
    private ClockerTickTests() {
    }

    public static void testAButtonDoesNotPulseTheSameClockTwice() {
        Object first = new String("clock");
        Object second = new String("clock");
        if (!ClockerTickPatch.switchNow(first, false, true, 200)
                || ClockerTickPatch.switchNow(first, true, true, 200)
                || !ClockerTickPatch.switchNow(second, true, true, 200)) {
            throw new AssertionError("one pulse for each clock, even when a button runs an extra update");
        }
        for (int tick = 1; tick <= 4; tick++) {
            ClockerTickPatch.advance();
            if (ClockerTickPatch.switchNow(first, true, true, 200) != (tick == 4)) {
                throw new AssertionError("the next pulse was lost or came early");
            }
        }
    }

    public static void testClockerRunsOnGameTicksWithoutStartingItsWorker() {
        ClassNode worker = new ClassNode();
        worker.name = "ThreadWirelessClocker";
        MethodNode add = new MethodNode(1, "addTileEntity", "(LTileEntityRedstoneWirelessClocker;)V", null, null);
        add.visitVarInsn(Opcodes.ALOAD, 0);
        add.visitMethodInsn(Opcodes.INVOKESPECIAL, worker.name, "start", "()V", false);
        add.visitInsn(Opcodes.RETURN);
        worker.methods.add(add);
        if (!ClockerTickPatch.tick(worker, "Lfd;", "d", "B") || add.instructions.size() != 1
                || add.instructions.getFirst().getOpcode() != Opcodes.RETURN) {
            throw new AssertionError("a clocker still starts its worker");
        }
        for (int period : new int[] {200, 210, 375, 1000, 2000000000}) {
            for (int tick = 0; tick < 5000; tick += 50) {
                int expected = 0;
                for (int sample = tick; sample < tick + 50; sample += 10) {
                    expected += sample % period == 0 ? 1 : 0;
                }
                if (ClockerTickPatch.due(tick, period) != (expected == 1)) {
                    throw new AssertionError("wrong pulse at " + tick);
                }
            }
        }
        Object tile = new Object();
        if (ClockerTickPatch.switchNow(tile, false, false, 200)
                || !ClockerTickPatch.switchNow(tile, true, false, 200)
                || ClockerTickPatch.due(0, 0)) {
            throw new AssertionError("stopped clock");
        }
    }
}
