package lazuria.mods.bridge125.sites;

import java.util.Collections;
import java.util.Set;
import lazuria.api.ClassTransform;
import lazuria.api.Mappings;
import lazuria.mods.bridge125.translate.Era125Members;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * Beta's bow shoots at the click; a 1.2.5 mod's own bow, built on the game's, is drawn and let go. As a {@code PATCH} of
 * Beta's bow, its use first asks {@code api/era/moves/Bows}, which answers for a mod's.
 */
public final class BowSite implements ClassTransform {
    private static final String U = "net/minecraft/unmapped/";
    private static final String USE = "(L" + U + "C_88708284;L" + U + "C_64041439;L" + U + "C_40996800;)L" + U + "C_88708284;";
    private final String bow;
    private final String desc;
    private final String use;

    public BowSite(Mappings m) {
        bow = m.mapClass("intermediary", U + "C_76154632");
        desc = m.mapDescriptor("intermediary", USE);
        use = m.mapMethod("intermediary", U + "C_98888256", "m_94551825", USE) + desc;
    }

    public Set<String> targets() {
        return Collections.singleton(bow);
    }

    @Override
    public byte[] transform(String name, byte[] bytes) {
        ClassReader reader = new ClassReader(bytes);
        int version = reader.readInt(4);
        boolean[] found = {false};
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        reader.accept(new ClassVisitor(Opcodes.ASM9, writer) {
            @Override
            public MethodVisitor visitMethod(int access, String n, String d, String sig, String[] ex) {
                MethodVisitor next = super.visitMethod(access, n, d, sig, ex);
                return !(n + d).equals(use) ? next : new MethodVisitor(Opcodes.ASM9, next) {
                    @Override
                    public void visitCode() {
                        found[0] = true;
                        super.visitCode();
                        for (int local = 0; local < 4; local++) {
                            super.visitVarInsn(Opcodes.ALOAD, local);
                        }
                        super.visitMethodInsn(Opcodes.INVOKESTATIC, Era125Members.HELPERS + "moves/Bows", "drawn",
                                "(Ljava/lang/Object;" + desc.substring(1, desc.indexOf(')')) + ")Z", false);
                        Label betas = new Label();
                        super.visitJumpInsn(Opcodes.IFEQ, betas);
                        super.visitVarInsn(Opcodes.ALOAD, 1);
                        super.visitInsn(Opcodes.ARETURN);
                        super.visitLabel(betas);
                        if ((version & 0xffff) >= Opcodes.V1_7) {
                            super.visitFrame(Opcodes.F_SAME, 0, null, 0, null);
                        }
                    }
                };
            }
        }, 0);
        return found[0] ? writer.toByteArray() : null;
    }
}
