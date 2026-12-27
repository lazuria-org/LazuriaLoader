package lazuria.mods.bridge125.sites;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import lazuria.api.ClassTransform;
import lazuria.api.Mappings;
import lazuria.mods.bridge125.translate.Era125Members;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * Where Beta asks an item's sprite and name by a stack, as a {@code PATCH} registered only while 1.2.5 mods are
 * installed: {@code Item.getSprite(stack)}'s call of {@code getSprite(damage)} and
 * {@code ItemStack.getTranslationKey()}'s call of {@code Item.getTranslationKey(stack)} go through
 * {@code api/era/ItemProbes}, which hands a 1.2.5 item's refusal of an unknown damage to the caller as Beta's own
 * items refuse it.
 */
final class ItemProbeSites implements ClassTransform {
    private static final String U = "net/minecraft/unmapped/";
    private final String item;
    private final String stack;
    private final String stackSprite;
    private final String sprite;
    private final String stackKey;
    private final String key;
    private final String keyDesc;

    ItemProbeSites(Mappings m) {
        item = m.mapClass("intermediary", U + "C_98888256");
        stack = m.mapClass("intermediary", U + "C_88708284");
        String byStack = "(L" + U + "C_88708284;)I";
        stackSprite = m.mapMethod("intermediary", U + "C_98888256", "m_36365924", byStack)
                + m.mapDescriptor("intermediary", byStack);
        sprite = m.mapMethod("intermediary", U + "C_98888256", "m_27460772", "(I)I");
        stackKey = m.mapMethod("intermediary", U + "C_88708284", "m_27822537", "()Ljava/lang/String;")
                + "()Ljava/lang/String;";
        String named = "(L" + U + "C_88708284;)Ljava/lang/String;";
        key = m.mapMethod("intermediary", U + "C_98888256", "m_81802680", named);
        keyDesc = m.mapDescriptor("intermediary", named);
    }

    Set<String> targets() {
        return new HashSet<>(Arrays.asList(item, stack));
    }

    @Override
    public byte[] transform(String name, byte[] bytes) {
        ClassWriter writer = new ClassWriter(0);
        new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9, writer) {
            @Override
            public MethodVisitor visitMethod(int access, String n, String d, String sig, String[] ex) {
                MethodVisitor next = super.visitMethod(access, n, d, sig, ex);
                boolean spriteSite = name.equals(item) && (n + d).equals(stackSprite);
                boolean keySite = name.equals(stack) && (n + d).equals(stackKey);
                return !spriteSite && !keySite ? next : new MethodVisitor(Opcodes.ASM9, next) {
                    @Override
                    public void visitMethodInsn(int op, String owner, String m, String desc, boolean itf) {
                        String probes = Era125Members.HELPERS + "ItemProbes";
                        if (op == Opcodes.INVOKEVIRTUAL && owner.equals(item) && spriteSite && m.equals(sprite)
                                && desc.equals("(I)I")) {
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, probes, "sprite", "(L" + item + ";I)I", false);
                        } else if (op == Opcodes.INVOKEVIRTUAL && owner.equals(item) && keySite && m.equals(key)
                                && desc.equals(keyDesc)) {
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, probes, "key", "(L" + item + ";"
                                    + keyDesc.substring(1), false);
                        } else {
                            super.visitMethodInsn(op, owner, m, desc, itf);
                        }
                    }
                };
            }
        }, 0);
        return writer.toByteArray();
    }
}
