package lazuria.multiplayer.modcode;

import java.util.Collections;
import lazuria.api.AdapterContext;
import lazuria.api.ClassTransform;
import lazuria.api.Mappings;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * Rule {@code chunks.edge-ticks}: the block {@code World.tickChunks} ticks at a random place is the one
 * {@code EdgeTicks.at} answers. The call itself stays, whether the game's or the 1.2.5 bridge's ({@code RandomTicks}),
 * so the two patches meet in any order; there is no branch, so the class needs no new stack map.
 */
public final class RandomTickEdge implements ClassTransform {
    public static final String EDGE_TICKS = "lazuria/multiplayer/game/world/EdgeTicks";
    private static final String U = "net/minecraft/unmapped/";
    private final String world;
    private final String tickChunks;
    private final String block;
    private final String tick;
    private final String tickDesc;

    public RandomTickEdge(Mappings m) {
        this(m.mapClass("intermediary", U + "C_64041439"),
                m.mapMethod("intermediary", U + "C_64041439", "m_82871853", "()V"),
                m.mapClass("intermediary", U + "C_81592558"), m.mapMethod("intermediary", U + "C_81592558", "m_56075420",
                "(L" + U + "C_64041439;IIILjava/util/Random;)V"));
    }

    public RandomTickEdge(String world, String tickChunks, String block, String tick) {
        this.world = world;
        this.tickChunks = tickChunks;
        this.block = block;
        this.tick = tick;
        tickDesc = "L" + world + ";IIILjava/util/Random;)V";
    }

    public static void register(AdapterContext context) {
        RandomTickEdge edge = new RandomTickEdge(context.mappings());
        context.transforms().register("random-tick-edge", Phase.PATCH, 0, Scope.GAME,
                Collections.singleton(edge.world), edge);
    }

    @Override
    public byte[] transform(String name, byte[] bytes) {
        ClassWriter writer = new ClassWriter(0);
        new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9, writer) {
            @Override
            public MethodVisitor visitMethod(int access, String n, String d, String sig, String[] ex) {
                MethodVisitor next = super.visitMethod(access, n, d, sig, ex);
                return n.equals(tickChunks) && d.equals("()V") ? held(next) : next;
            }
        }, 0);
        return writer.toByteArray();
    }

    private MethodVisitor held(MethodVisitor next) {
        return new MethodVisitor(Opcodes.ASM9, next) {
            /** The first of six locals no other code of the method uses: world, x, y, z, random. */
            private static final int FREE = 60;
            private boolean found;

            @Override
            public void visitMethodInsn(int op, String owner, String m, String desc, boolean itf) {
                boolean game = op == Opcodes.INVOKEVIRTUAL && owner.equals(block) && m.equals(tick)
                        && desc.equals("(" + tickDesc);
                boolean bridge = op == Opcodes.INVOKESTATIC && desc.equals("(L" + block + ";" + tickDesc);
                if (game || bridge) {
                    found = true;
                    super.visitVarInsn(Opcodes.ASTORE, FREE + 4);
                    super.visitVarInsn(Opcodes.ISTORE, FREE + 3);
                    super.visitVarInsn(Opcodes.ISTORE, FREE + 2);
                    super.visitVarInsn(Opcodes.ISTORE, FREE + 1);
                    super.visitVarInsn(Opcodes.ASTORE, FREE);
                    place();
                    super.visitMethodInsn(Opcodes.INVOKESTATIC, EDGE_TICKS, "at", "(L" + block + ";L" + world
                            + ";III)L" + block + ";", false);
                    place();
                    super.visitVarInsn(Opcodes.ALOAD, FREE + 4);
                }
                super.visitMethodInsn(op, owner, m, desc, itf);
            }

            private void place() {
                super.visitVarInsn(Opcodes.ALOAD, FREE);
                super.visitVarInsn(Opcodes.ILOAD, FREE + 1);
                super.visitVarInsn(Opcodes.ILOAD, FREE + 2);
                super.visitVarInsn(Opcodes.ILOAD, FREE + 3);
            }

            @Override
            public void visitMaxs(int stack, int locals) {
                super.visitMaxs(stack, found ? Math.max(locals, FREE + 5) : locals);
            }
        };
    }
}
