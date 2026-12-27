package lazuria.mods.bridge125.sites;

import java.util.HashMap;
import java.util.Map;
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
 * The cause 1.2.5 gives with each hit, at the places Beta's own code hurts an entity with no cause ({@code
 * takeDamage(attacker, amount)}), as a {@code PATCH} registered only while 1.2.5 mods are installed: a fall, fire,
 * lava, drowning, a block around the head, the void, a cactus, an explosion, an arrow or another missile, and a mob's
 * or a player's strike go through {@code api/era/damage/Causes}, which names 1.2.5's {@code DamageSource} for the hit.
 */
public final class DamageSites implements ClassTransform {
    private static final String U = "net/minecraft/unmapped/";
    private static final String ENTITY = U + "C_42232651";
    private static final String MOB = U + "C_74425583";
    /**
     * {class, class declaring the method, method, descriptor, helper of {@code Causes}, 1.2.5 source of each hit in
     * order (a field of {@code DamageSource}, or its maker of a missile's hit)}.
     */
    private static final String[][] ROWS = {
        {U + "C_80821451", U + "C_81592558", "m_36335635", "(L" + U + "C_64041439;IIIL" + ENTITY + ";)V", "hit",
            "f_82842745"},
        {MOB, ENTITY, "m_13230383", "()V", "hit", "f_36788470", "f_77870955"},
        {MOB, ENTITY, "m_43538800", "(F)V", "hit", "f_04318827"},
        {MOB, ENTITY, "m_71461017", "()V", "hit", "f_30131824"},
        {ENTITY, ENTITY, "m_13230383", "()V", "hit", "f_46772771"},
        {ENTITY, ENTITY, "m_89866815", "()V", "hit", "f_61981779"},
        {ENTITY, ENTITY, "m_29258630", "(I)V", "hit", "f_32961262"},
        {U + "C_84651702", U + "C_84651702", "m_81137402", "()V", "hit", "f_94578277"},
        {U + "C_29057998", ENTITY, "m_24884718", "()V", "shot", "m_59753064"},
        {U + "C_34253829", ENTITY, "m_24884718", "()V", "shot", "m_64105248"},
        {U + "C_31247841", ENTITY, "m_24884718", "()V", "shot", "m_33816050"},
        {U + "C_90250117", ENTITY, "m_24884718", "()V", "shot", "m_33816050"},
        {U + "C_71021207", ENTITY, "m_24884718", "()V", "shot", "m_33816050"},
        {U + "C_12192847", U + "C_45915938", "m_35940307", "(L" + ENTITY + ";F)V", "struck", ""},
        {U + "C_08321986", U + "C_45915938", "m_35940307", "(L" + ENTITY + ";F)V", "struck", ""},
        {U + "C_22077616", ENTITY, "m_37734789", "(L" + U + "C_40996800;)V", "struck", ""},
        {U + "C_40996800", U + "C_40996800", "m_09197368", "(L" + ENTITY + ";)V", "struck", ""}};

    /** {@code <class>.<method><desc>}, in the runtime names, to its row. */
    private final Map<String, String[]> rows = new HashMap<>();
    private final Set<String> targets = new java.util.HashSet<>();
    private final String entity;
    private final String hurt;
    private final String hurtDesc;

    public DamageSites(Mappings m) {
        for (String[] row : ROWS) {
            String type = m.mapClass("intermediary", row[0]);
            targets.add(type);
            rows.put(type + "." + m.mapMethod("intermediary", row[1], row[2], row[3]) + m.mapDescriptor("intermediary",
                    row[3]), row);
        }
        entity = m.mapClass("intermediary", ENTITY);
        String desc = "(L" + ENTITY + ";I)Z";
        hurt = m.mapMethod("intermediary", ENTITY, "m_40469716", desc);
        hurtDesc = m.mapDescriptor("intermediary", desc);
    }

    public Set<String> targets() {
        return targets;
    }

    @Override
    public byte[] transform(String name, byte[] bytes) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9, writer) {
            @Override
            public MethodVisitor visitMethod(int access, String n, String d, String sig, String[] ex) {
                MethodVisitor next = super.visitMethod(access, n, d, sig, ex);
                String[] row = rows.get(name + "." + n + d);
                return row == null ? next : named(next, row);
            }
        }, 0);
        return writer.toByteArray();
    }

    private MethodVisitor named(MethodVisitor next, String[] row) {
        return new MethodVisitor(Opcodes.ASM9, next) {
            private int hit = 5;

            @Override
            public void visitMethodInsn(int opcode, String owner, String n, String d, boolean itf) {
                if (opcode != Opcodes.INVOKEVIRTUAL || !n.equals(hurt) || !d.equals(hurtDesc) || hit >= row.length) {
                    super.visitMethodInsn(opcode, owner, n, d, itf);
                    return;
                }
                String desc = "(L" + entity + ";L" + entity + ";I";
                if (row[4].equals("shot")) {
                    super.visitVarInsn(Opcodes.ALOAD, 0);
                    desc += "L" + entity + ";";
                }
                super.visitLdcInsn(row[hit++]);
                super.visitMethodInsn(Opcodes.INVOKESTATIC, Era125Members.HELPERS + "damage/Causes", row[4],
                        desc + "Ljava/lang/String;)Z", false);
            }
        };
    }
}
