package lazuria.mods.bridge125.sites;

import java.util.Collections;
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
 * Forge 1.2.5's fire hooks in Beta's fire, as a {@code PATCH} registered only while 1.2.5 mods are
 * installed: the chance a neighbour burns ({@code burnNeighbor}), whether a place is flammable
 * ({@code isFlammable}) and how much a place spreads fire ({@code getFlammability}) read Beta's table and
 * hand the value, with the place, to {@code api/era/Fires}, which asks a mod block's
 * {@code getFlammability}, {@code isFlammable} and {@code getFireSpreadSpeed}.
 */
public final class FireSites implements ClassTransform {
    private static final String U = "net/minecraft/unmapped/";
    private static final String FIRE = U + "C_32290952";
    private final String fire;
    private final String view;
    private final String[] methods;

    public FireSites(Mappings m) {
        fire = m.mapClass("intermediary", FIRE);
        view = m.mapClass("intermediary", U + "C_46108969");
        String world = "L" + U + "C_64041439;";
        String[][] asked = {{"m_92774180", "(" + world + "IIIILjava/util/Random;I)V"},
            {"m_35963391", "(L" + U + "C_46108969;III)Z"}, {"m_94469362", "(" + world + "IIII)I"}};
        methods = new String[asked.length];
        for (int i = 0; i < asked.length; i++) {
            methods[i] = m.mapMethod("intermediary", FIRE, asked[i][0], asked[i][1])
                    + m.mapDescriptor("intermediary", asked[i][1]);
        }
    }

    public Set<String> targets() {
        return Collections.singleton(fire);
    }

    @Override
    public byte[] transform(String name, byte[] bytes) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9, writer) {
            @Override
            public MethodVisitor visitMethod(int access, String n, String d, String sig, String[] ex) {
                MethodVisitor next = super.visitMethod(access, n, d, sig, ex);
                int kind = java.util.Arrays.asList(methods).indexOf(n + d);
                return kind < 0 ? next : new MethodVisitor(Opcodes.ASM9, next) {
                    @Override
                    public void visitInsn(int opcode) {
                        super.visitInsn(opcode);
                        if (opcode == Opcodes.IALOAD) {
                            super.visitVarInsn(Opcodes.ALOAD, 1);
                            for (int local = 2; local <= 4; local++) {
                                super.visitVarInsn(Opcodes.ILOAD, local);
                            }
                            super.visitLdcInsn(kind);
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, Era125Members.HELPERS + "Fires", "chance",
                                    "(IL" + view + ";IIII)I", false);
                        }
                    }
                };
            }
        }, 0);
        return writer.toByteArray();
    }
}
