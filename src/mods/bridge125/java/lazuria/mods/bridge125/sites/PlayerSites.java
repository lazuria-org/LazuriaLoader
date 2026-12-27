package lazuria.mods.bridge125.sites;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import lazuria.api.ClassTransform;
import lazuria.api.Mappings;
import lazuria.mods.bridge125.translate.Api125;
import lazuria.mods.bridge125.translate.Era125Members;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * Where Forge 1.2.5's patched player asks the mods, Beta's player asks the bridge, as a {@code PATCH}
 * registered only while 1.2.5 mods are installed:
 *
 * <ul>
 *   <li>{@code PlayerEntity.attack(entity)} and {@code interact(entity)} first ask Forge's entity
 *       interaction handlers ({@code ForgeHooks.onEntityInteract}) and return when one says no;
 *   <li>{@code PlayerEntity.applyDamage(amount)} first asks {@code api/era/Armors.applied}: for a player
 *       wearing a Forge special armor piece, the damage Forge's armor leaves goes to the mob's own
 *       {@code applyDamage}, and Beta's armor is skipped;
 *   <li>{@code PlayerInventory.getArmorProtection()} first asks {@code Armors.display}: the armor points
 *       Forge shows for such a player;
 *   <li>{@code PlayerRenderer.bindTexture} reads the armor texture names from {@code Armors.variants},
 *       Beta's five and those ModLoader's {@code addArmor} added, and binds the file {@code Armors.texture}
 *       answers: a Forge {@code IArmorTextureProvider} piece's own.
 * </ul>
 */
final class PlayerSites implements ClassTransform {
    private static final String U = "net/minecraft/unmapped/";
    private final String player;
    private final String mob;
    private final String inventory;
    private final String entity;
    private final String attack;
    private final String interact;
    private final String damage;
    private final String protection;
    private final String renderer;
    private final String bindTexture;
    private final String variants;

    PlayerSites(Mappings mappings) {
        player = mappings.mapClass("intermediary", U + "C_40996800");
        mob = mappings.mapClass("intermediary", U + "C_74425583");
        inventory = mappings.mapClass("intermediary", U + "C_87542771");
        entity = mappings.mapClass("intermediary", U + "C_42232651");
        String one = "(L" + U + "C_42232651;)V";
        attack = mappings.mapMethod("intermediary", U + "C_40996800", "m_09197368", one) + "(L" + entity + ";)V";
        interact = mappings.mapMethod("intermediary", U + "C_40996800", "m_30359932", one) + "(L" + entity + ";)V";
        damage = mappings.mapMethod("intermediary", U + "C_74425583", "m_38176589", "(I)V") + "(I)V";
        protection = mappings.mapMethod("intermediary", U + "C_87542771", "m_11629594", "()I") + "()I";
        renderer = mappings.mapClass("intermediary", U + "C_34859172");
        String bindDesc = "(L" + U + "C_40996800;IF)Z";
        bindTexture = mappings.mapMethod("intermediary", U + "C_34859172", "m_21812092", bindDesc)
                + mappings.mapDescriptor("intermediary", bindDesc);
        variants = mappings.mapField("intermediary", U + "C_34859172", "f_09637111", "[Ljava/lang/String;");
    }

    /** The runtime names of the patched classes. */
    Set<String> targets() {
        return new HashSet<>(Arrays.asList(player, inventory, renderer));
    }

    @Override
    public byte[] transform(String name, byte[] bytes) {
        ClassReader reader = new ClassReader(bytes);
        boolean frames = (reader.readInt(4) & 0xFFFF) >= Opcodes.V1_6;
        ClassWriter writer = new ClassWriter(0);
        reader.accept(new ClassVisitor(Opcodes.ASM9, writer) {
            @Override
            public MethodVisitor visitMethod(int access, String n, String d, String sig, String[] ex) {
                MethodVisitor next = super.visitMethod(access, n, d, sig, ex);
                String method = n + d;
                if (name.equals(player) && (method.equals(attack) || method.equals(interact))) {
                    return interactFirst(next, method.equals(attack), frames);
                } else if (name.equals(player) && method.equals(damage)) {
                    return first(next, "applied", "(L" + player + ";I)I", frames, true);
                } else if (name.equals(inventory) && method.equals(protection)) {
                    return first(next, "display", "(L" + inventory + ";)I", frames, false);
                } else if (name.equals(renderer) && method.equals(bindTexture)) {
                    return armorVariants(next);
                }
                return next;
            }
        }, 0);
        return writer.toByteArray();
    }

    /** Opens with {@code if (!ForgeHooks.onEntityInteract(this, entity, attack)) return;}. */
    private MethodVisitor interactFirst(MethodVisitor next, boolean isAttack, boolean frames) {
        return new MethodVisitor(Opcodes.ASM9, next) {
            @Override
            public void visitCode() {
                super.visitCode();
                Label beta = new Label();
                super.visitVarInsn(Opcodes.ALOAD, 0);
                super.visitVarInsn(Opcodes.ALOAD, 1);
                super.visitInsn(isAttack ? Opcodes.ICONST_1 : Opcodes.ICONST_0);
                super.visitMethodInsn(Opcodes.INVOKESTATIC, Api125.ROOT + "forge/ForgeHooks", "onEntityInteract",
                        "(L" + player + ";L" + entity + ";Z)Z", false);
                super.visitJumpInsn(Opcodes.IFNE, beta);
                super.visitInsn(Opcodes.RETURN);
                super.visitLabel(beta);
                if (frames) {
                    super.visitFrame(Opcodes.F_SAME, 0, null, 0, null);
                }
            }

            @Override
            public void visitMaxs(int stackSize, int locals) {
                super.visitMaxs(Math.max(stackSize, 3), locals);
            }
        };
    }

    /**
     * Opens with {@code int own = Armors.<helper>(this[, amount]); if (own >= 0) ...}: the damage goes to the
     * mob's own {@code applyDamage(own)} and the method returns ({@code damage}), or {@code own} is returned.
     */
    private MethodVisitor first(MethodVisitor next, String helper, String desc, boolean frames, boolean damages) {
        return new MethodVisitor(Opcodes.ASM9, next) {
            @Override
            public void visitCode() {
                super.visitCode();
                Label beta = new Label();
                super.visitVarInsn(Opcodes.ALOAD, 0);
                if (damages) {
                    super.visitVarInsn(Opcodes.ILOAD, 1);
                }
                super.visitMethodInsn(Opcodes.INVOKESTATIC, Era125Members.HELPERS + "Armors", helper, desc, false);
                super.visitInsn(Opcodes.DUP);
                super.visitJumpInsn(Opcodes.IFLT, beta);
                if (damages) {
                    super.visitVarInsn(Opcodes.ALOAD, 0);
                    super.visitInsn(Opcodes.SWAP);
                    super.visitMethodInsn(Opcodes.INVOKESPECIAL, mob, damage.substring(0, damage.indexOf('(')),
                            "(I)V", false);
                    super.visitInsn(Opcodes.RETURN);
                } else {
                    super.visitInsn(Opcodes.IRETURN);
                }
                super.visitLabel(beta);
                if (frames) {
                    super.visitFrame(Opcodes.F_SAME1, 0, null, 1, new Object[] {Opcodes.INTEGER});
                }
                super.visitInsn(Opcodes.POP);
            }

            @Override
            public void visitMaxs(int stackSize, int locals) {
                super.visitMaxs(Math.max(stackSize, 3) + 1, locals);
            }
        };
    }

    /**
     * Each read of {@code PlayerRenderer.ARMOR_VARIANTS} becomes {@code Armors.variants()}, and the armor texture
     * bound goes through {@code Armors.texture(path, player, slot)} (a Forge {@code IArmorTextureProvider}'s file).
     */
    private MethodVisitor armorVariants(MethodVisitor next) {
        return new MethodVisitor(Opcodes.ASM9, next) {
            @Override
            public void visitMethodInsn(int opcode, String owner, String n, String d, boolean itf) {
                if (opcode == Opcodes.INVOKEVIRTUAL && d.equals("(Ljava/lang/String;)V")) { // its one bind
                    super.visitVarInsn(Opcodes.ALOAD, 1);
                    super.visitVarInsn(Opcodes.ILOAD, 2);
                    super.visitMethodInsn(Opcodes.INVOKESTATIC, Era125Members.HELPERS + "Armors", "texture",
                            "(Ljava/lang/String;L" + player + ";I)Ljava/lang/String;", false);
                }
                super.visitMethodInsn(opcode, owner, n, d, itf);
            }

            @Override
            public void visitMaxs(int stackSize, int locals) {
                super.visitMaxs(stackSize + 2, locals);
            }

            @Override
            public void visitFieldInsn(int opcode, String owner, String n, String d) {
                if (opcode == Opcodes.GETSTATIC && owner.equals(renderer) && n.equals(variants)) {
                    super.visitMethodInsn(Opcodes.INVOKESTATIC, Era125Members.HELPERS + "Armors", "variants",
                            "()[Ljava/lang/String;", false);
                } else {
                    super.visitFieldInsn(opcode, owner, n, d);
                }
            }
        };
    }
}
