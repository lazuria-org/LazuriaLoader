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
 * Where 1.2.5 reads a stack's enchantments in its combat and item wear, Beta's player and item stack ask
 * {@code api/era/EnchantEffects}, as a {@code PATCH} registered only while 1.2.5 mods are installed (Beta's own stacks
 * carry no enchantment, so they play as before):
 *
 * <ul>
 *   <li>{@code PlayerEntity.attack(entity)}: the damage the held item deals takes its enchantments' extra damage
 *       ({@code EnchantEffects.attackDamage}), and the hit goes through {@code EnchantEffects.hit}, which pushes and sets fire;
 *   <li>{@code PlayerEntity.takeDamage(attacker, amount)} tells {@code EnchantEffects} who attacks while Beta's damage
 *       runs, and {@code applyDamage(amount)} hands the damage its armor left to {@code EnchantEffects.protect} before
 *       the mob's own;
 *   <li>{@code ItemStack.takeDamageAndBreak(amount, entity)} first asks {@code EnchantEffects.spared}: a stack whose
 *       unbreaking spares it takes no wear.
 * </ul>
 */
public final class EnchantSites implements ClassTransform {
    private static final String U = "net/minecraft/unmapped/";
    private static final String ENCHANTS = Era125Members.HELPERS + "EnchantEffects";
    private final String player;
    private final String mob;
    private final String entity;
    private final String stack;
    private final String attack;
    private final String attackDamage;
    private final String takeDamage;
    private final String applyDamage;
    private final String wear;

    public EnchantSites(Mappings m) {
        player = m.mapClass("intermediary", U + "C_40996800");
        mob = m.mapClass("intermediary", U + "C_74425583");
        entity = m.mapClass("intermediary", U + "C_42232651");
        stack = m.mapClass("intermediary", U + "C_88708284");
        String one = "(L" + U + "C_42232651;)";
        attack = m.mapMethod("intermediary", U + "C_40996800", "m_09197368", one + "V") + "(L" + entity + ";)V";
        attackDamage = m.mapMethod("intermediary", U + "C_87542771", "m_15830581", one + "I");
        takeDamage = m.mapMethod("intermediary", U + "C_42232651", "m_40469716", "(L" + U + "C_42232651;I)Z");
        applyDamage = m.mapMethod("intermediary", U + "C_74425583", "m_38176589", "(I)V");
        wear = m.mapMethod("intermediary", U + "C_88708284", "m_90945036", "(IL" + U + "C_42232651;)V")
                + "(IL" + entity + ";)V";
    }

    public Set<String> targets() {
        return new HashSet<>(Arrays.asList(player, stack));
    }

    @Override
    public byte[] transform(String name, byte[] bytes) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        boolean frames = (new ClassReader(bytes).readInt(4) & 0xFFFF) >= Opcodes.V1_6;
        new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9, writer) {
            @Override
            public MethodVisitor visitMethod(int access, String n, String d, String sig, String[] ex) {
                MethodVisitor next = super.visitMethod(access, n, d, sig, ex);
                String method = n + d;
                if (name.equals(player) && method.equals(attack)) {
                    return attacking(next);
                } else if (name.equals(player) && method.equals(takeDamage + "(L" + entity + ";I)Z")) {
                    return attacked(next);
                } else if (name.equals(player) && method.equals(applyDamage + "(I)V")) {
                    return protecting(next);
                } else if (name.equals(stack) && method.equals(wear)) {
                    return spared(next, frames);
                }
                return next;
            }
        }, 0);
        return writer.toByteArray();
    }

    /** The held item's damage takes its enchantments' share; the hit goes through {@code EnchantEffects.hit}. */
    private MethodVisitor attacking(MethodVisitor next) {
        return new MethodVisitor(Opcodes.ASM9, next) {
            @Override
            public void visitMethodInsn(int opcode, String owner, String n, String d, boolean itf) {
                if (opcode == Opcodes.INVOKEVIRTUAL && n.equals(takeDamage) && d.equals("(L" + entity + ";I)Z")) {
                    super.visitMethodInsn(Opcodes.INVOKESTATIC, ENCHANTS, "hit", "(L" + entity + ";L" + entity
                            + ";I)Z", false);
                    return;
                }
                super.visitMethodInsn(opcode, owner, n, d, itf);
                if (opcode == Opcodes.INVOKEVIRTUAL && n.equals(attackDamage) && d.equals("(L" + entity + ";)I")) {
                    super.visitVarInsn(Opcodes.ALOAD, 0);
                    super.visitVarInsn(Opcodes.ALOAD, 1);
                    super.visitMethodInsn(Opcodes.INVOKESTATIC, ENCHANTS, "attackDamage", "(IL" + player + ";L"
                            + entity + ";)I", false);
                }
            }
        };
    }

    /** Around the mob's own {@code takeDamage}, {@code EnchantEffects} knows the attacker. */
    private MethodVisitor attacked(MethodVisitor next) {
        return new MethodVisitor(Opcodes.ASM9, next) {
            @Override
            public void visitMethodInsn(int opcode, String owner, String n, String d, boolean itf) {
                boolean own = opcode == Opcodes.INVOKESPECIAL && n.equals(takeDamage) && owner.equals(mob);
                if (own) {
                    super.visitVarInsn(Opcodes.ALOAD, 1);
                    super.visitMethodInsn(Opcodes.INVOKESTATIC, ENCHANTS, "attacker", "(L" + entity + ";)V", false);
                }
                super.visitMethodInsn(opcode, owner, n, d, itf);
                if (own) {
                    super.visitInsn(Opcodes.ACONST_NULL);
                    super.visitMethodInsn(Opcodes.INVOKESTATIC, ENCHANTS, "attacker", "(L" + entity + ";)V", false);
                }
            }
        };
    }

    /** The damage the player's armor left goes through {@code EnchantEffects.protect} before the mob's own. */
    private MethodVisitor protecting(MethodVisitor next) {
        return new MethodVisitor(Opcodes.ASM9, next) {
            @Override
            public void visitMethodInsn(int opcode, String owner, String n, String d, boolean itf) {
                if (opcode == Opcodes.INVOKESPECIAL && n.equals(applyDamage) && d.equals("(I)V")) {
                    super.visitVarInsn(Opcodes.ALOAD, 0);
                    super.visitMethodInsn(Opcodes.INVOKESTATIC, ENCHANTS, "protect", "(IL" + player + ";)I", false);
                }
                super.visitMethodInsn(opcode, owner, n, d, itf);
            }
        };
    }

    /** Opens with {@code if (Enchants.spared(this, amount, entity)) return;}. */
    private MethodVisitor spared(MethodVisitor next, boolean frames) {
        return new MethodVisitor(Opcodes.ASM9, next) {
            @Override
            public void visitCode() {
                super.visitCode();
                Label wears = new Label();
                super.visitVarInsn(Opcodes.ALOAD, 0);
                super.visitVarInsn(Opcodes.ILOAD, 1);
                super.visitVarInsn(Opcodes.ALOAD, 2);
                super.visitMethodInsn(Opcodes.INVOKESTATIC, ENCHANTS, "spared", "(L" + stack + ";IL" + entity
                        + ";)Z", false);
                super.visitJumpInsn(Opcodes.IFEQ, wears);
                super.visitInsn(Opcodes.RETURN);
                super.visitLabel(wears);
                if (frames) {
                    super.visitFrame(Opcodes.F_SAME, 0, null, 0, null);
                }
            }
        };
    }
}
