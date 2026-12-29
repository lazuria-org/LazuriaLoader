package lazuria.mods.bridge125;

import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.Collections;
import lazuria.mods.patches.ic2.TradePatch;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;

public final class Era125TradeTests {
    private Era125TradeTests() {
    }

    public static void testThePriceAndTheDepositKeepTheirTags() throws Exception {
        ClassNode node = merchant();
        if (!TradePatch.store(node, Bridge125Tests.mappings("clientOfficial"))
                || !TradePatch.trade(node, Bridge125Tests.mappings("clientOfficial"))) {
            throw new AssertionError("missed a transfer");
        }
        ClassWriter out = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        node.accept(out);
        ClassLoader game = Bridge125Tests.client(Collections.singletonMap("Shop.class", out.toByteArray()));
        Bridge125Tests.Game beta = new Bridge125Tests.Game(Bridge125Tests.mappings("clientOfficial"), game);
        beta.staticField("C_81592558", "f_44428008");
        Object price = beta.stack(1, 6);
        Object wrong = beta.stack(1, 6);
        Object tag = beta.type("C_74087615").getConstructor().newInstance();
        price.getClass().getField("lazuria$tag").set(price, tag);
        Class<?> shop = game.loadClass("Shop");
        Class<?> inv = game.loadClass("lw");
        Object box = Proxy.newProxyInstance(game, new Class<?>[] {inv}, (self, method, args) -> 1);
        shop.getField("box").set(null, box);
        shop.getField("price").set(null, price);
        Method check = shop.getMethod("getFromInventory", price.getClass(), price.getClass());
        if ((Boolean) check.invoke(null, price, wrong)) {
            throw new AssertionError("different data counted as stock");
        }
        shop.getMethod("quote").invoke(null);
        Object order = shop.getField("out").get(null);
        Object paid = shop.getMethod("putInInventory", inv, price.getClass()).invoke(null, box, order);
        if (!(Boolean) check.invoke(null, price, paid) || tag == paid.getClass().getField("lazuria$tag").get(paid)
                || shop.getField("space").getInt(null) != 2 || beta.sizeOf(paid) != 1) {
            throw new AssertionError("two single spaces and one tagged payment");
        }
    }

    private static ClassNode merchant() {
        int access = Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC;
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        w.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC, "Shop", null, "java/lang/Object", null);
        w.visitField(access, "price", "Liz;", null, null).visitEnd();
        w.visitField(access, "out", "Liz;", null, null).visitEnd();
        w.visitField(access, "box", "Llw;", null, null).visitEnd();
        w.visitField(access, "space", "I", null, null).visitEnd();
        MethodVisitor m = w.visitMethod(access, "quote", "()V", null, null);
        m.visitCode();
        m.visitFieldInsn(Opcodes.GETSTATIC, "Shop", "box", "Llw;");
        m.visitTypeInsn(Opcodes.CHECKCAST, "lw");
        m.visitVarInsn(Opcodes.ASTORE, 0);
        m.visitFieldInsn(Opcodes.GETSTATIC, "Shop", "price", "Liz;");
        m.visitVarInsn(Opcodes.ASTORE, 1);
        amounts(m);
        m.visitFieldInsn(Opcodes.PUTSTATIC, "Shop", "space", "I");
        for (int i = 0; i < 2; i++) {
            sample(m);
            m.visitFieldInsn(Opcodes.PUTSTATIC, "Shop", "out", "Liz;");
        }
        m.visitInsn(Opcodes.RETURN);
        end(m);
        m = w.visitMethod(access, "putInInventory", "(Llw;Liz;)Liz;", null, null);
        m.visitCode();
        m.visitVarInsn(Opcodes.ALOAD, 1);
        m.visitInsn(Opcodes.DUP);
        m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "iz", "a", "(Liz;)Z", false);
        m.visitInsn(Opcodes.POP);
        amounts(m);
        m.visitInsn(Opcodes.POP);
        sample(m);
        m.visitInsn(Opcodes.ARETURN);
        end(m);
        m = w.visitMethod(access, "isStackEqual", "(Liz;Liz;)Z", null, null);
        m.visitCode();
        m.visitInsn(Opcodes.ICONST_1);
        m.visitInsn(Opcodes.IRETURN);
        end(m);
        m = w.visitMethod(access, "getFromInventory", "(Liz;Liz;)Z", null, null);
        m.visitCode();
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitVarInsn(Opcodes.ALOAD, 1);
        m.visitMethodInsn(Opcodes.INVOKESTATIC, "Shop", "isStackEqual", "(Liz;Liz;)Z", false);
        m.visitInsn(Opcodes.IRETURN);
        end(m);
        w.visitEnd();
        return Bridge125Tests.fullNode(w.toByteArray());
    }

    private static void amounts(MethodVisitor m) {
        m.visitInsn(Opcodes.ICONST_0);
        for (int i = 0; i < 2; i++) {
            m.visitVarInsn(Opcodes.ALOAD, 1);
            m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "iz", "c", "()I", false);
            m.visitInsn(Opcodes.IADD);
        }
    }

    private static void sample(MethodVisitor m) {
        m.visitTypeInsn(Opcodes.NEW, "iz");
        m.visitInsn(Opcodes.DUP);
        m.visitInsn(Opcodes.ICONST_1);
        m.visitInsn(Opcodes.ICONST_1);
        m.visitVarInsn(Opcodes.ALOAD, 1);
        m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "iz", "i", "()I", false);
        m.visitMethodInsn(Opcodes.INVOKESPECIAL, "iz", "<init>", "(III)V", false);
    }

    private static void end(MethodVisitor m) {
        m.visitMaxs(0, 0);
        m.visitEnd();
    }
}
