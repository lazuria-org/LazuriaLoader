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
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * Where 1.2.5 calls an entity's, a mob's or a mob renderer's own member that Beta inlines, Beta's code asks
 * {@code api/era/Mounts}, as a {@code PATCH} registered only while 1.2.5 mods are installed:
 *
 * <ul>
 *   <li>{@code WorldChunk.getEntities(except, box, list)} adds each entity through {@code Mounts.added}, which adds
 *       its parts in the box after it ({@code getParts});
 *   <li>{@code MobEntity.baseTick}, with the mob dead, first asks {@code Mounts.dying}, and skips Beta's death when
 *       the mob's own {@code onDeathUpdate} ran;
 *   <li>{@code Entity.move}'s step sounds go through {@code Mounts.step} with the block stepped on
 *       ({@code playStepSound});
 *   <li>{@code MobRenderer.render} draws its model through {@code Mounts.rendered} ({@code renderModel}).
 * </ul>
 */
public final class MountSites implements ClassTransform {
    private static final String U = "net/minecraft/unmapped/";
    private static final String MOUNTS = Era125Members.HELPERS + "Mounts";
    /** The locals of {@code Entity.move}'s step: the block's place and id. */
    private static final int[] STEP = {25, 26, 27, 28};
    private final Mappings m;
    private final String chunk;
    private final String mob;
    private final String entity;
    private final String renderer;
    private final String world;
    private final String box;

    public MountSites(Mappings mappings) {
        m = mappings;
        chunk = mappings.mapClass("intermediary", U + "C_14917579");
        mob = mappings.mapClass("intermediary", U + "C_74425583");
        entity = mappings.mapClass("intermediary", U + "C_42232651");
        renderer = mappings.mapClass("intermediary", U + "C_71252617");
        world = mappings.mapClass("intermediary", U + "C_64041439");
        box = mappings.mapClass("intermediary", U + "C_82690114");
    }

    public Set<String> targets() {
        return new HashSet<>(Arrays.asList(chunk, mob, entity, renderer));
    }

    private String method(String owner, String name, String desc) {
        return m.mapMethod("intermediary", U + owner, name, desc) + m.mapDescriptor("intermediary", desc);
    }

    @Override
    public byte[] transform(String name, byte[] bytes) {
        String entities = method("C_14917579", "m_98719212", "(L" + U + "C_42232651;L" + U + "C_82690114;Ljava/util/List;)V");
        String baseTick = method("C_42232651", "m_13230383", "()V");
        String move = method("C_42232651", "m_15512507", "(DDD)V");
        String render = method("C_71252617", "m_61535805", "(L" + U + "C_74425583;DDDFF)V");
        String health = m.mapField("intermediary", U + "C_74425583", "f_05442563", "I");
        String playSound = m.mapMethod("intermediary", U + "C_64041439", "m_94717335", "(L" + U + "C_42232651;"
                + "Ljava/lang/String;FF)V");
        String draw = m.mapMethod("intermediary", U + "C_36076665", "m_61514729", "(FFFFFF)V");
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9, writer) {
            @Override
            public MethodVisitor visitMethod(int access, String n, String d, String sig, String[] ex) {
                MethodVisitor next = super.visitMethod(access, n, d, sig, ex);
                String key = n + d;
                if (name.equals(chunk) && key.equals(entities)) {
                    return call(next, Opcodes.INVOKEINTERFACE, "add", "(Ljava/lang/Object;)Z", "added",
                            "(Ljava/util/List;Ljava/lang/Object;L" + entity + ";L" + box + ";)Z", 1, 2);
                } else if (name.equals(entity) && key.equals(move)) {
                    return call(next, Opcodes.INVOKEVIRTUAL, playSound, "(L" + entity + ";Ljava/lang/String;FF)V",
                            "step", "(L" + world + ";L" + entity + ";Ljava/lang/String;FFIIII)V", -1, -1);
                } else if (name.equals(renderer) && key.equals(render)) {
                    return call(next, Opcodes.INVOKEVIRTUAL, draw, "(FFFFFF)V", "rendered", "(L" + m.mapClass("intermediary", U + "C_36076665")
                            + ";FFFFFFL" + renderer + ";L" + mob + ";)V", 0, 1);
                } else if (name.equals(mob) && key.equals(baseTick)) {
                    return dying(next, health);
                }
                return next;
            }
        }, 0);
        return writer.toByteArray();
    }

    /**
     * Each call of {@code member desc} becomes the static {@code Mounts.helper}, with locals {@code a} and {@code b}
     * loaded after the call's own arguments ({@code -1, -1}: the step's place and block).
     */
    private MethodVisitor call(MethodVisitor next, int opcode, String member, String desc, String helper,
            String helperDesc, int a, int b) {
        return new MethodVisitor(Opcodes.ASM9, next) {
            /** The renderer's model is drawn through its {@code renderModel} once: overlays draw it again directly. */
            private boolean drawn;

            @Override
            public void visitMethodInsn(int op, String owner, String n, String d, boolean itf) {
                if (op != opcode || !n.equals(member) || !d.equals(desc) || drawn) {
                    super.visitMethodInsn(op, owner, n, d, itf);
                    return;
                }
                if (a < 0) {
                    for (int local : STEP) {
                        super.visitVarInsn(Opcodes.ILOAD, local);
                    }
                } else {
                    super.visitVarInsn(Opcodes.ALOAD, a);
                    super.visitVarInsn(Opcodes.ALOAD, b);
                }
                super.visitMethodInsn(Opcodes.INVOKESTATIC, MOUNTS, helper, helperDesc, false);
                drawn = helper.equals("rendered");
            }
        };
    }

    /** Right after the dead mob's test ({@code health > 0} jumps past Beta's death): {@code if (Mounts.dying(this)) skip}. */
    private MethodVisitor dying(MethodVisitor next, String health) {
        return new MethodVisitor(Opcodes.ASM9, next) {
            private boolean readHealth;
            private boolean done;

            @Override
            public void visitFieldInsn(int opcode, String owner, String n, String d) {
                super.visitFieldInsn(opcode, owner, n, d);
                readHealth = opcode == Opcodes.GETFIELD && n.equals(health) && d.equals("I");
            }

            @Override
            public void visitJumpInsn(int opcode, Label label) {
                super.visitJumpInsn(opcode, label);
                if (readHealth && opcode == Opcodes.IFGT && !done) {
                    done = true;
                    super.visitVarInsn(Opcodes.ALOAD, 0);
                    super.visitMethodInsn(Opcodes.INVOKESTATIC, MOUNTS, "dying", "(L" + mob + ";)Z", false);
                    super.visitJumpInsn(Opcodes.IFNE, label);
                }
                readHealth = false;
            }

            @Override
            public void visitVarInsn(int opcode, int var) {
                readHealth = false;
                super.visitVarInsn(opcode, var);
            }

            @Override
            public void visitInsn(int opcode) {
                readHealth = false;
                super.visitInsn(opcode);
            }
        };
    }
}
