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
 * A {@code PATCH} of {@code MonsterEntity}: 1.2.5 asks a hostile mob whether the light suits it
 * ({@code isValidLightLevel()}), then its parent whether it may spawn there; Beta has the light test within {@code
 * canSpawn()}. A mob with an answer of its own (the silverfish's, which any light suits) is asked for it
 * ({@code api/era/Mobs.spawnLight}) in place of Beta's test.
 */
public final class SpawnSites implements ClassTransform {
    private static final String U = "net/minecraft/unmapped/";
    private final String monster;
    private final String canSpawn;

    public SpawnSites(Mappings m) {
        monster = m.mapClass("intermediary", U + "C_12192847");
        canSpawn = m.mapMethod("intermediary", U + "C_74425583", "m_83348684", "()Z");
    }

    public Set<String> targets() {
        return Collections.singleton(monster);
    }

    @Override
    public byte[] transform(String name, byte[] bytes) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9, writer) {
            private String parent;

            @Override
            public void visit(int version, int access, String self, String sig, String superName, String[] itfs) {
                parent = superName;
                super.visit(version, access, self, sig, superName, itfs);
            }

            @Override
            public MethodVisitor visitMethod(int access, String n, String d, String sig, String[] ex) {
                MethodVisitor next = super.visitMethod(access, n, d, sig, ex);
                return !n.equals(canSpawn) || !d.equals("()Z") ? next : new MethodVisitor(Opcodes.ASM9, next) {
                    @Override
                    public void visitCode() {
                        super.visitCode();
                        Label beta = new Label();
                        ask("answersLight");
                        super.visitJumpInsn(Opcodes.IFEQ, beta);
                        ask("spawnLight");
                        super.visitVarInsn(Opcodes.ALOAD, 0);
                        super.visitMethodInsn(Opcodes.INVOKESPECIAL, parent, canSpawn, "()Z", false);
                        super.visitInsn(Opcodes.IAND);
                        super.visitInsn(Opcodes.IRETURN);
                        super.visitLabel(beta); // Beta's classes are older than stack map frames
                    }

                    private void ask(String what) {
                        super.visitVarInsn(Opcodes.ALOAD, 0);
                        super.visitMethodInsn(Opcodes.INVOKESTATIC, Era125Members.HELPERS + "Mobs", what,
                                "(Ljava/lang/Object;)Z", false);
                    }
                };
            }
        }, 0);
        return writer.toByteArray();
    }
}
