package lazuria.mods.bridge125.jar125;

import java.util.Arrays;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Each 1.2.5 biome's temperature and rainfall, read out of the player's 1.2.5 JAR: 1.2.5 keeps them per biome
 * ({@code BiomeGenBase.temperature}, {@code rainfall}), set once as its static start builds the biomes, where Beta
 * computes them per place. Read from the biome class's own code: the setter is the method of two floats that stores
 * them in the two fields, the defaults are what the constructor stores there, and a biome's number is the one its
 * constructor is handed. Biomes 1.2.5 has and Beta also has (plains, desert, forest, ...) then answer what Forestry
 * and Thaumcraft read in 1.2.5 ({@code api/era/Biomes.climates}).
 */
public final class Climates125 {
    /** The biome class's 1.2.5 name and its temperature and rainfall fields. */
    static final String BIOME = "abn";
    static final String TEMPERATURE = "F";
    static final String RAINFALL = "G";

    private Climates125() {
    }

    /** {@code 2 * id} the temperature, {@code 2 * id + 1} the rainfall, NaN for a number no biome has. */
    public static float[] read(Game125 game125) {
        float[] out = new float[512];
        Arrays.fill(out, Float.NaN);
        byte[] bytes = game125.classBytes(BIOME);
        if (bytes == null) {
            return out;
        }
        org.objectweb.asm.tree.ClassNode node = new org.objectweb.asm.tree.ClassNode();
        new ClassReader(bytes).accept(node, 0);
        float[] defaults = {Float.NaN, Float.NaN};
        String setter = null;
        for (MethodNode m : node.methods) {
            float[] stored = stores(m);
            if (m.name.equals("<init>") && !Float.isNaN(stored[0])) {
                defaults = stored;
            } else if (m.desc.equals("(FF)L" + BIOME + ";") && stored[2] == 1f) {
                setter = m.name;
            }
        }
        for (MethodNode m : node.methods) {
            if (m.name.equals("<clinit>")) {
                walk(m, setter, defaults, out);
            }
        }
        return out;
    }

    /** What a method stores in the two fields: constants ({@code [0]}, {@code [1]}), or its arguments ({@code [2]} 1). */
    private static float[] stores(MethodNode m) {
        float[] out = {Float.NaN, Float.NaN, 0f};
        boolean args = false;
        for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
            if (insn.getOpcode() == Opcodes.PUTFIELD && ((FieldInsnNode) insn).owner.equals(BIOME)) {
                String field = ((FieldInsnNode) insn).name;
                int at = field.equals(TEMPERATURE) ? 0 : field.equals(RAINFALL) ? 1 : -1;
                Float constant = constant(insn.getPrevious());
                if (at >= 0 && constant != null) {
                    out[at] = constant;
                }
                args |= at >= 0 && insn.getPrevious().getOpcode() == Opcodes.FLOAD;
            }
        }
        out[2] = args ? 1f : 0f;
        return out;
    }

    private static void walk(MethodNode clinit, String setter, float[] defaults, float[] out) {
        int id = -1;
        for (AbstractInsnNode insn = clinit.instructions.getFirst(); insn != null; insn = insn.getNext()) {
            if (insn instanceof MethodInsnNode) {
                MethodInsnNode call = (MethodInsnNode) insn;
                if (call.name.equals("<init>") && call.desc.equals("(I)V")) {
                    id = integer(insn.getPrevious());
                    if (id >= 0 && id < 256) {
                        out[2 * id] = defaults[0];
                        out[2 * id + 1] = defaults[1];
                    }
                } else if (call.name.equals(setter) && call.desc.equals("(FF)L" + BIOME + ";") && id >= 0 && id < 256) {
                    Float rain = constant(insn.getPrevious());
                    Float temperature = constant(insn.getPrevious().getPrevious());
                    if (rain != null && temperature != null) {
                        out[2 * id] = temperature;
                        out[2 * id + 1] = rain;
                    }
                }
            }
        }
    }

    private static Float constant(AbstractInsnNode insn) {
        if (insn instanceof LdcInsnNode && ((LdcInsnNode) insn).cst instanceof Float) {
            return (Float) ((LdcInsnNode) insn).cst;
        }
        int op = insn instanceof InsnNode ? insn.getOpcode() : -1;
        return op >= Opcodes.FCONST_0 && op <= Opcodes.FCONST_2 ? (float) (op - Opcodes.FCONST_0) : null;
    }

    private static int integer(AbstractInsnNode insn) {
        int op = insn.getOpcode();
        if (op >= Opcodes.ICONST_0 && op <= Opcodes.ICONST_5) {
            return op - Opcodes.ICONST_0;
        }
        return insn instanceof IntInsnNode ? ((IntInsnNode) insn).operand : -1;
    }
}
