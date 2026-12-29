package lazuria.mods.bridge125;

import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.Collections;
import lazuria.mods.patches.railcraft.CartBatchPatch;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.MethodNode;

public final class Era125BatchTests {
    private Era125BatchTests() {
    }

    public static void testAFilterCannotCopyTheLastRejectedSlot() throws Exception {
        ClassNode tools = new ClassNode();
        MethodNode m = new MethodNode(Opcodes.ACC_STATIC, "moveOneItem", "(Llw;ILlw;ILiz;)Z", null, null);
        tools.methods.add(m);
        LabelNode insert = new LabelNode();
        LabelNode stop = new LabelNode();
        m.visitTypeInsn(Opcodes.INSTANCEOF, "api/ISpecialInventory");
        m.visitMethodInsn(Opcodes.INVOKEINTERFACE, "lw", "a", "()I", true);
        JumpInsnNode exhausted = new JumpInsnNode(Opcodes.IF_ICMPGE, insert);
        JumpInsnNode match = new JumpInsnNode(Opcodes.IFNE, insert);
        m.instructions.add(exhausted);
        m.instructions.add(match);
        m.instructions.add(insert);
        m.visitVarInsn(Opcodes.ALOAD, 5);
        m.visitVarInsn(Opcodes.ALOAD, 2);
        m.visitVarInsn(Opcodes.ILOAD, 3);
        m.visitMethodInsn(Opcodes.INVOKESTATIC, "Tools", "moveItemStack", "(Liz;Llw;I)Liz;", false);
        m.visitVarInsn(Opcodes.ASTORE, 6);
        m.visitVarInsn(Opcodes.ALOAD, 6);
        m.instructions.add(new JumpInsnNode(Opcodes.IFNONNULL, stop));
        m.instructions.add(stop);
        if (!CartBatchPatch.guard(tools, Bridge125Tests.mappings("clientOfficial"))
                || exhausted.label != stop || match.label != insert) {
            throw new AssertionError("only a match can reach insertion");
        }
    }

    public static void testAWholeRecipeMustFitOnTheCartSide() throws Exception {
        ClassLoader game = Bridge125Tests.client(Collections.emptyMap());
        Bridge125Tests.Game beta = new Bridge125Tests.Game(Bridge125Tests.mappings("clientOfficial"), game);
        beta.staticField("C_81592558", "f_44428008");
        Class<?> sided = game.loadClass("lazuria.mods.bridge125.api.forge.ISidedInventory");
        int[] range = {1, 1};
        Object[] slots = {null, beta.stack(1, 63), null};
        Object cart = Proxy.newProxyInstance(game, new Class<?>[] {sided}, (self, method, args) -> {
            switch (method.getName()) {
                case "getStartInventorySide": return range[0];
                case "getSizeInventorySide": return range[1];
                case "a": return slots.length;
                case "d": return 64;
                case "f_": return slots[(Integer) args[0]];
                default: throw new AssertionError(method);
            }
        });
        Method fits = game.loadClass("lazuria.mods.bridge125.api.era.Inventories")
                .getMethod("fits", game.loadClass("iz"), game.loadClass("lw"), int.class, boolean.class);
        Object result = beta.stack(1, 4);
        if ((Boolean) fits.invoke(null, result, cart, 2, false) || beta.sizeOf(slots[1]) != 63) {
            throw new AssertionError("one free place made part of the result");
        }
        range[1] = 2;
        if (!(Boolean) fits.invoke(null, result, cart, 2, false) || beta.sizeOf(result) != 4
                || (Boolean) fits.invoke(null, result, cart, 2, true)) {
            throw new AssertionError("only a known four places can accept the batch");
        }
        range[1] = Integer.MAX_VALUE;
        if ((Boolean) fits.invoke(null, result, cart, 2, false)) {
            throw new AssertionError("bad range");
        }
    }
}
