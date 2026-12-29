package lazuria.mods.patches.clay;

import lazuria.mods.patches.PersonalFields;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

public final class DisruptorTests {
    public static void testOneWorldHookCountsDownEachDisruptorOnce() {
        ClassNode node = new ClassNode();
        MethodNode tick = new MethodNode(0, "OnTickInGame", "(Ljava/lang/Object;)Z", null, null);
        tick.visitFieldInsn(Opcodes.GETSTATIC, "mod_ClayMan", "waveTime", "I");
        node.methods.add(tick);
        if (!DisruptorPatch.separate(node, null) || tick.instructions.size() != 4) {
            throw new AssertionError("old countdown missed");
        }
        String time = "mod_ClayMan.waveTime";
        Object a = new Object();
        Object b = new Object();
        PersonalFields.write(150, a, time);
        PersonalFields.countDown(time);
        if (!PersonalFields.read(0, b, time).equals(0)) {
            throw new AssertionError("the second guest cannot fire");
        }
        PersonalFields.write(150, b, time);
        for (int i = 0; i < 149; i++) {
            PersonalFields.countDown(time);
        }
        if (!PersonalFields.read(0, a, time).equals(0) || !PersonalFields.read(0, b, time).equals(1)) {
            throw new AssertionError("wrong rearm order");
        }
    }
}
