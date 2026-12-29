package lazuria.mods.patches.hmi;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import lazuria.api.Mappings;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;

/** How Many Items beside 1.2.5 mods: each kind under the name its item gives it. */
public final class HmiNamesTests {
    private HmiNamesTests() {
    }

    /** The stack is noted before its key is asked for, the name asked after the translation, the kinds before the list is out. */
    public static void testTheListAsksAnItemForItsName() throws Exception {
        ClassWriter w = new ClassWriter(0);
        w.visit(Opcodes.V1_5, Opcodes.ACC_PUBLIC, "hmi/Utils", null, "java/lang/Object", null);
        MethodVisitor m = w.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "itemList", "()Ljava/util/ArrayList;", null, null);
        m.visitInsn(Opcodes.ACONST_NULL);
        m.visitInsn(Opcodes.ACONST_NULL);
        m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "iz", "l", "()Ljava/lang/String;", false);
        m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "nh", "b", "(Ljava/lang/String;)Ljava/lang/String;", false);
        m.visitInsn(Opcodes.POP);
        m.visitInsn(Opcodes.ACONST_NULL);
        m.visitInsn(Opcodes.ARETURN);
        m.visitMaxs(2, 0);
        w.visitEnd();
        Mappings names = (Mappings) Proxy.newProxyInstance(HmiNamesTests.class.getClassLoader(), new Class<?>[] {Mappings.class},
                (p, method, args) -> method.getName().equals("mapClass") ? args[1].toString().endsWith("C_88708284") ? "iz" : "nh"
                        : args[2].equals("m_27822537") ? "l" : "b");
        ClassNode node = new ClassNode();
        new ClassReader(HmiNamesPatch.patch(w.toByteArray(), names)).accept(node, 0);
        List<String> calls = new ArrayList<>();
        for (AbstractInsnNode insn : node.methods.get(0).instructions) {
            if (insn instanceof MethodInsnNode) {
                calls.add(((MethodInsnNode) insn).name);
            }
        }
        check(calls.equals(Arrays.asList("noted", "l", "b", "named", "listed")), "calls " + calls);
        check(node.methods.get(0).maxStack == 3, "room for the stack noted");
    }

    /** What the count left out goes in by its number, what is hidden stays the hidden stack, and none comes twice. */
    public static void testEachKindTheModsNameIsListed() {
        List<Object> all = new ArrayList<>(Arrays.asList("10 first", "30 conduit", "31 filter", "90 last"));
        Era125Kinds.insert(all, Arrays.asList("30 conduit with data", "33 tank", "32 bellows", "95 far"),
                Arrays.asList("32 bellows hidden"), each -> Long.parseLong(each.toString().split(" ")[0]));
        check(all.equals(Arrays.asList("10 first", "30 conduit with data", "31 filter", "32 bellows hidden", "33 tank", "90 last",
                "95 far")), "listed " + all);
    }

    private static void check(boolean holds, String what) {
        if (!holds) {
            throw new AssertionError(what);
        }
    }
}
