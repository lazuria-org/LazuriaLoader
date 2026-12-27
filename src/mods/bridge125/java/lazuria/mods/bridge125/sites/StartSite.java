package lazuria.mods.bridge125.sites;

import java.util.Collections;
import java.util.Set;
import lazuria.api.ClassTransform;
import lazuria.api.Mappings;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * Rule {@code start.before-title}: the 1.2.5 mods start before the game's start opens its title screen. A classic mod
 * may run the whole game inside that screen (BetaTweaks' first screen does, until a world opens), and the loader's own
 * event comes when the start returns: the world was made with none of the 1.2.5 mods' blocks. Beside StationAPI the
 * mods start where its registries open, sooner still, and nothing is patched.
 */
public final class StartSite implements ClassTransform {
    /** Set while the site is in: a dedicated host then opens its world only once the start has ended. */
    public static final String PROPERTY = "lazuria.start.before-title";
    private static final String U = "net/minecraft/unmapped/";
    private static final String GAME = "net/minecraft/client/Minecraft";
    private final String game;
    private final String init;
    private final String open;

    StartSite(Mappings m) {
        game = m.mapClass("intermediary", GAME);
        init = m.mapMethod("intermediary", GAME, "m_81815981", "()V") + "()V";
        String desc = "(L" + U + "C_85740840;)V";
        open = m.mapMethod("intermediary", GAME, "m_52715402", desc) + m.mapDescriptor("intermediary", desc);
    }

    Set<String> targets() {
        return Collections.singleton(game);
    }

    @Override
    public byte[] transform(String name, byte[] bytes) {
        ClassWriter writer = new ClassWriter(0);
        new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9, writer) {
            @Override
            public MethodVisitor visitMethod(int access, String n, String d, String sig, String[] ex) {
                MethodVisitor next = super.visitMethod(access, n, d, sig, ex);
                return !(n + d).equals(init) ? next : new MethodVisitor(Opcodes.ASM9, next) {
                    @Override
                    public void visitMethodInsn(int op, String owner, String m, String desc, boolean itf) {
                        if (op == Opcodes.INVOKEVIRTUAL && owner.equals(game) && (m + desc).equals(open)) {
                            super.visitVarInsn(Opcodes.ALOAD, 0);
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, "lazuria/core/Hooks", "start",
                                    "(Ljava/lang/Object;)V", false);
                        }
                        super.visitMethodInsn(op, owner, m, desc, itf);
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
