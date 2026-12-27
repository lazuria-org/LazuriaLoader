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
 * Where 1.2.5's mobs heal up to their own most health ({@code getMaxHealth()}), Beta's heal up to 20: a
 * {@code PATCH} registered only while 1.2.5 mods are installed sends each 20 of {@code MobEntity.heal} to
 * {@code api/era/Mobs.maxHealth(this)}, which answers 20 for Beta's own mobs and players. Its ladder test
 * ({@code isClimbing}) reads the block through {@code api/era/Mobs.ladder}, which answers the ladder for a mod
 * block whose Forge {@code isLadder} says so. The end of its base tick ticks the mob's 1.2.5 status effects
 * ({@code api/era/MobEffects.tick}), as 1.2.5's {@code onEntityUpdate} ends in {@code updatePotionEffects()}. A dead mob
 * that dropped its items gives what 1.2.5 adds ({@code api/GameSources.died}).
 */
public final class MobSites implements ClassTransform {
    private static final String U = "net/minecraft/unmapped/";
    /** The most health Beta's {@code heal} lets a mob have. */
    private static final int MOST = 20;
    private final String mob;
    private final String heal;
    private final String climbing;
    private final String mobTick;
    private final String aiTick;
    private final String baseTick;
    private final String world;
    private final String die;
    private final String entity;
    private final String drops;

    public MobSites(Mappings mappings) {
        mob = mappings.mapClass("intermediary", U + "C_74425583");
        heal = mappings.mapMethod("intermediary", U + "C_74425583", "m_36201314", "(I)V");
        climbing = mappings.mapMethod("intermediary", U + "C_74425583", "m_05676876", "()Z");
        mobTick = mappings.mapMethod("intermediary", U + "C_74425583", "m_11642923", "()V");
        aiTick = mappings.mapMethod("intermediary", U + "C_74425583", "m_85081302", "()V");
        baseTick = mappings.mapMethod("intermediary", U + "C_42232651", "m_13230383", "()V");
        world = mappings.mapClass("intermediary", U + "C_64041439");
        entity = "L" + mappings.mapClass("intermediary", U + "C_42232651") + ";";
        die = mappings.mapMethod("intermediary", U + "C_74425583", "m_21437816", "(L" + U + "C_42232651;)V") + "(" + entity
                + ")V";
        drops = mappings.mapMethod("intermediary", U + "C_74425583", "m_88345579", "()V");
    }

    /** The runtime names of the patched classes. */
    public Set<String> targets() {
        return Collections.singleton(mob);
    }

    @Override
    public byte[] transform(String name, byte[] bytes) {
        if (!name.equals(mob)) {
            return bytes;
        }
        ClassWriter writer = new ClassWriter(0);
        new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9, writer) {
            @Override
            public MethodVisitor visitMethod(int access, String n, String d, String sig, String[] ex) {
                MethodVisitor next = super.visitMethod(access, n, d, sig, ex);
                return n.equals(heal) && d.equals("(I)V") ? most(next) : n.equals(climbing) && d.equals("()Z")
                        ? ladder(next) : n.equals(mobTick) && d.equals("()V") ? ai(next)
                        : n.equals(baseTick) && d.equals("()V") ? effects(next) : (n + d).equals(die) ? dead(next) : next;
            }
        }, 0);
        return writer.toByteArray();
    }

    /** {@code bipush 20} becomes {@code Mobs.maxHealth(this)}. */
    private MethodVisitor most(MethodVisitor next) {
        return new MethodVisitor(Opcodes.ASM9, next) {
            @Override
            public void visitIntInsn(int opcode, int operand) {
                if (opcode == Opcodes.BIPUSH && operand == MOST) {
                    super.visitVarInsn(Opcodes.ALOAD, 0);
                    super.visitMethodInsn(Opcodes.INVOKESTATIC, Era125Members.HELPERS + "Mobs", "maxHealth",
                            "(L" + mob + ";)I", false);
                } else {
                    super.visitIntInsn(opcode, operand);
                }
            }
        };
    }

    /** The block read at the mob's feet comes from {@code Mobs.ladder(world, x, y, z)}. */
    private MethodVisitor ladder(MethodVisitor next) {
        return new MethodVisitor(Opcodes.ASM9, next) {
            @Override
            public void visitMethodInsn(int opcode, String owner, String member, String desc, boolean itf) {
                if (opcode == Opcodes.INVOKEVIRTUAL && owner.equals(world) && desc.equals("(III)I")) {
                    super.visitMethodInsn(Opcodes.INVOKESTATIC, Era125Members.HELPERS + "Mobs", "ladder",
                            "(L" + world + ";III)I", false);
                } else {
                    super.visitMethodInsn(opcode, owner, member, desc, itf);
                }
            }
        };
    }

    /** Each return of the base tick first calls {@code MobEffects.tick(this)}. */
    private MethodVisitor effects(MethodVisitor next) {
        return new MethodVisitor(Opcodes.ASM9, next) {
            @Override
            public void visitInsn(int opcode) {
                if (opcode == Opcodes.RETURN) {
                    super.visitVarInsn(Opcodes.ALOAD, 0);
                    super.visitMethodInsn(Opcodes.INVOKESTATIC, Era125Members.HELPERS + "MobEffects", "tick",
                            "(L" + mob + ";)V", false);
                }
                super.visitInsn(opcode);
            }
        };
    }

    /** Once a dead mob dropped its items, {@code GameSources.died(this, killer)}. */
    private MethodVisitor dead(MethodVisitor next) {
        return new MethodVisitor(Opcodes.ASM9, next) {
            @Override
            public void visitMethodInsn(int opcode, String owner, String member, String desc, boolean itf) {
                super.visitMethodInsn(opcode, owner, member, desc, itf);
                if (opcode == Opcodes.INVOKEVIRTUAL && member.equals(drops) && desc.equals("()V")) {
                    super.visitVarInsn(Opcodes.ALOAD, 0);
                    super.visitVarInsn(Opcodes.ALOAD, 1);
                    super.visitMethodInsn(Opcodes.INVOKESTATIC, "lazuria/mods/bridge125/api/GameSources", "died",
                            "(L" + mob + ";" + entity + ")V", false);
                }
            }
        };
    }

    /** The mob tick's call of {@code aiTick()} asks {@code MobAi.aiTick(this)}, which runs 1.2.5's AI where enabled. */
    private MethodVisitor ai(MethodVisitor next) {
        return new MethodVisitor(Opcodes.ASM9, next) {
            @Override
            public void visitMethodInsn(int opcode, String owner, String member, String desc, boolean itf) {
                if (opcode == Opcodes.INVOKEVIRTUAL && member.equals(aiTick) && desc.equals("()V")) {
                    super.visitMethodInsn(Opcodes.INVOKESTATIC, Era125Members.HELPERS + "MobAi", "aiTick",
                            "(L" + mob + ";)V", false);
                } else {
                    super.visitMethodInsn(opcode, owner, member, desc, itf);
                }
            }
        };
    }
}
