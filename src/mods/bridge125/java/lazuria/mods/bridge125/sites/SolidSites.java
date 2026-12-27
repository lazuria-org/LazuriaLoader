package lazuria.mods.bridge125.sites;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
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
 * Where Forge 1.2.5 asks whether a neighbour is solid on the side facing a block
 * ({@code World.isBlockSolidOnSide}) instead of whether it is a solid block: the placement, survival
 * and update methods of doors, rails, redstone wire, levers, fire, ladders, buttons, trapdoors,
 * torches, repeaters, chests and pressure plates. In the same Beta methods a {@code PATCH}, registered
 * only while 1.2.5 mods are installed, sends {@code World.isSolidBlock(x, y, z)} to
 * {@code api/era/Blocks.solidFacing} with the method's own place, so a 1.2.5 block that answers
 * {@code isBlockSolidOnSide} decides for the side it shows; any other block answers as on Beta.
 * {@code RedstoneWireBlock.shouldConnectTo} first asks {@code Blocks.connects}, so a Forge
 * {@code IConnectRedstone} block decides whether wire turns to it.
 */
public final class SolidSites implements ClassTransform {
    private static final String U = "net/minecraft/unmapped/";
    private static final String PLACE = "(L" + U + "C_64041439;III)Z";
    private static final String NEIGHBOR = "(L" + U + "C_64041439;IIII)V";
    private static final String SIDE = "(L" + U + "C_64041439;IIII)Z";
    private static final String UPDATE = "(L" + U + "C_64041439;IIII)V";
    /** {Beta class, then its methods as name and descriptor}, intermediary. */
    private static final String[][] PATCHED = {
        {"C_23969718", "m_29306917" + PLACE, "m_91032811" + NEIGHBOR}, // door
        {"C_02333628", "m_29306917" + PLACE, "m_91032811" + NEIGHBOR}, // rail
        {"C_51265047", "m_29306917" + PLACE}, // redstone wire
        {"C_03839261", "m_71180744" + SIDE, "m_29306917" + PLACE, "m_91032811" + NEIGHBOR, "m_05287994" + UPDATE},
        {"C_32290952", "m_29306917" + PLACE, "m_91032811" + NEIGHBOR, "m_56075420(L" + U + "C_64041439;IIILjava/util/Random;)V",
            "m_69334720(L" + U + "C_64041439;III)V", "m_41538657(L" + U + "C_64041439;IIILjava/util/Random;)V"}, // fire
        {"C_22534799", "m_29306917" + PLACE, "m_91032811" + NEIGHBOR, "m_05287994" + UPDATE}, // ladder
        {"C_66522575", "m_49129406(L" + U + "C_64041439;III)I", "m_71180744" + SIDE, "m_29306917" + PLACE,
            "m_91032811" + NEIGHBOR, "m_05287994" + UPDATE}, // button
        {"C_69835601", "m_71180744" + SIDE, "m_91032811" + NEIGHBOR}, // trapdoor
        {"C_94218005", "m_58585302" + PLACE, "m_29306917" + PLACE, "m_91032811" + NEIGHBOR,
            "m_69334720(L" + U + "C_64041439;III)V", "m_05287994" + UPDATE}, // torch
        {"C_73034413", "m_29306917" + PLACE, "m_60665526" + PLACE}, // repeater
        {"C_57247398", "m_39069644(L" + U + "C_64041439;IIIL" + U + "C_40996800;)Z"}, // chest
        {"C_92949082", "m_29306917" + PLACE, "m_91032811" + NEIGHBOR}}; // pressure plate
    private final Map<String, Set<String>> methods = new HashMap<>();
    private final String world;
    private final String solid;
    private final String wire;
    private final String connect;
    private final String view;

    public SolidSites(Mappings mappings) {
        world = mappings.mapClass("intermediary", U + "C_64041439");
        solid = mappings.mapMethod("intermediary", U + "C_64041439", "m_95839246", "(III)Z");
        wire = mappings.mapClass("intermediary", U + "C_51265047");
        String connects = "(L" + U + "C_46108969;IIII)Z";
        connect = mappings.mapMethod("intermediary", U + "C_51265047", "m_39812739", connects)
                + mappings.mapDescriptor("intermediary", connects);
        view = mappings.mapClass("intermediary", U + "C_46108969");
        for (String[] row : PATCHED) {
            Set<String> own = new HashSet<>();
            for (int i = 1; i < row.length; i++) {
                int paren = row[i].indexOf('(');
                String desc = row[i].substring(paren);
                own.add(mappings.mapMethod("intermediary", U + row[0], row[i].substring(0, paren), desc)
                        + mappings.mapDescriptor("intermediary", desc));
            }
            methods.put(mappings.mapClass("intermediary", U + row[0]), own);
        }
    }

    /** The runtime names of the patched classes. */
    public Set<String> targets() {
        return methods.keySet();
    }

    @Override
    public byte[] transform(String name, byte[] bytes) {
        Set<String> own = methods.get(name);
        if (own == null) {
            return bytes;
        }
        ClassReader reader = new ClassReader(bytes);
        int version = reader.readInt(4) & 0xFFFF;
        ClassWriter writer = new ClassWriter(0);
        reader.accept(new ClassVisitor(Opcodes.ASM9, writer) {
            @Override
            public MethodVisitor visitMethod(int access, String n, String d, String sig, String[] ex) {
                MethodVisitor next = super.visitMethod(access, n, d, sig, ex);
                if (name.equals(wire) && (n + d).equals(connect)) {
                    return connectsFirst(next, version);
                }
                return own.contains(n + d) ? facing(next) : next;
            }
        }, 0);
        return writer.toByteArray();
    }

    /** {@code world.isSolidBlock(qx, qy, qz)} becomes {@code Blocks.solidFacing(world, qx, qy, qz, x, y, z)}. */
    private MethodVisitor facing(MethodVisitor next) {
        return new MethodVisitor(Opcodes.ASM9, next) {
            @Override
            public void visitMethodInsn(int opcode, String owner, String member, String desc, boolean itf) {
                if (opcode == Opcodes.INVOKEVIRTUAL && owner.equals(world) && member.equals(solid)
                        && desc.equals("(III)Z")) {
                    for (int local = 2; local <= 4; local++) {
                        super.visitVarInsn(Opcodes.ILOAD, local);
                    }
                    super.visitMethodInsn(Opcodes.INVOKESTATIC, Era125Members.HELPERS + "Blocks", "solidFacing",
                            "(L" + world + ";IIIIII)Z", false);
                } else {
                    super.visitMethodInsn(opcode, owner, member, desc, itf);
                }
            }

            @Override
            public void visitMaxs(int stackSize, int locals) {
                super.visitMaxs(stackSize + 3, locals);
            }
        };
    }

    /** Opens with {@code int answer = Blocks.connects(view, x, y, z, side); if (answer >= 0) return answer != 0;}. */
    private MethodVisitor connectsFirst(MethodVisitor next, int version) {
        return new MethodVisitor(Opcodes.ASM9, next) {
            @Override
            public void visitCode() {
                super.visitCode();
                Label beta = new Label();
                super.visitVarInsn(Opcodes.ALOAD, 0);
                for (int local = 1; local <= 4; local++) {
                    super.visitVarInsn(Opcodes.ILOAD, local);
                }
                super.visitMethodInsn(Opcodes.INVOKESTATIC, Era125Members.HELPERS + "Blocks", "connects",
                        "(L" + view + ";IIII)I", false);
                super.visitInsn(Opcodes.DUP);
                super.visitJumpInsn(Opcodes.IFLT, beta);
                super.visitInsn(Opcodes.IRETURN);
                super.visitLabel(beta);
                if (version >= Opcodes.V1_6) {
                    super.visitFrame(Opcodes.F_SAME1, 0, null, 1, new Object[] {Opcodes.INTEGER});
                }
                super.visitInsn(Opcodes.POP);
            }

            @Override
            public void visitMaxs(int stackSize, int locals) {
                super.visitMaxs(Math.max(stackSize, 5), locals);
            }
        };
    }
}
