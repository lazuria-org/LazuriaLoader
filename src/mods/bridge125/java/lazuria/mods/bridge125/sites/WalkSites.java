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
 * A {@code PATCH} of {@code MobEntity}: the 0.1 a mob is pushed by on the ground and the 0.02 in the air, two numbers of
 * Beta's own movement that 1.2.5 reads from the player, go through {@code api/era/moves/Walk}. The 0.02 of water and
 * lava, which come before them in the method, stay.
 */
public final class WalkSites implements ClassTransform {
    private static final String U = "net/minecraft/unmapped/";
    private static final Float GROUND = 0.1f;
    private static final Float AIR = 0.02f;
    private final String mob;
    private final String move;

    public WalkSites(Mappings m) {
        mob = m.mapClass("intermediary", U + "C_74425583");
        move = m.mapMethod("intermediary", U + "C_74425583", "m_52468627", "(FF)V") + "(FF)V";
    }

    public Set<String> targets() {
        return Collections.singleton(mob);
    }

    @Override
    public byte[] transform(String name, byte[] bytes) {
        ClassWriter writer = new ClassWriter(0);
        new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9, writer) {
            @Override
            public MethodVisitor visitMethod(int access, String n, String d, String sig, String[] ex) {
                MethodVisitor next = super.visitMethod(access, n, d, sig, ex);
                return !(n + d).equals(move) ? next : new MethodVisitor(Opcodes.ASM9, next) {
                    private boolean ground;
                    private boolean air;

                    @Override
                    public void visitLdcInsn(Object value) {
                        super.visitLdcInsn(value);
                        if (!ground && value.equals(GROUND)) {
                            ground = true;
                            ask("ground");
                        } else if (ground && !air && value.equals(AIR)) {
                            air = true;
                            ask("air");
                        }
                    }

                    private void ask(String what) {
                        super.visitVarInsn(Opcodes.ALOAD, 0);
                        super.visitMethodInsn(Opcodes.INVOKESTATIC, Era125Members.HELPERS + "moves/Walk", what,
                                "(FL" + mob + ";)F", false);
                    }

                    @Override
                    public void visitMaxs(int stack, int locals) {
                        super.visitMaxs(stack + 1, locals);
                    }
                };
            }
        }, 0);
        return writer.toByteArray();
    }
}
