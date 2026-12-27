package lazuria.mods.bridge125.sites;

import java.util.Collections;
import java.util.Set;
import lazuria.api.ClassTransform;
import lazuria.api.Mappings;
import lazuria.mods.bridge125.translate.Api125;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * The head of the client's game tick, where Forge 1.2.5 starts the tick handlers ({@code ITickHandler.tickStart}), as a
 * {@code PATCH}: it calls {@code api/Callbacks.tickStart}. The loader's own event comes once the tick is over, which is
 * where they end: started there too, what a mod does as a tick starts (the lift of IC2's jetpack) came a tick late. A
 * dedicated host never runs this method: it says {@code hosting.tick-start} at the head of its own tick.
 */
public final class TickSite implements ClassTransform {
    private static final String GAME = "net/minecraft/client/Minecraft";
    private final String game;
    private final String tick;

    public TickSite(Mappings m) {
        game = m.mapClass("intermediary", GAME);
        tick = m.mapMethod("intermediary", GAME, "m_67975642", "()V") + "()V";
    }

    public Set<String> targets() {
        return Collections.singleton(game);
    }

    @Override
    public byte[] transform(String name, byte[] bytes) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9, writer) {
            @Override
            public MethodVisitor visitMethod(int access, String n, String d, String sig, String[] ex) {
                MethodVisitor next = super.visitMethod(access, n, d, sig, ex);
                return !(n + d).equals(tick) ? next : new MethodVisitor(Opcodes.ASM9, next) {
                    @Override
                    public void visitCode() {
                        super.visitCode();
                        super.visitVarInsn(Opcodes.ALOAD, 0);
                        super.visitMethodInsn(Opcodes.INVOKESTATIC, Api125.ROOT + "Callbacks", "tickStart",
                                "(Ljava/lang/Object;)V", false);
                    }
                };
            }
        }, 0);
        return writer.toByteArray();
    }
}
