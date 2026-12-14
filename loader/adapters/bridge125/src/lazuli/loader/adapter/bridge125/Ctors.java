package lazuli.loader.adapter.bridge125;

import java.util.HashMap;
import java.util.Map;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * 1.2.5 constructors of a game class both versions share whose Beta form takes other arguments. The
 * call builds the Beta object with Beta's constructor: before it, a bridge helper takes the argument
 * Beta has no place for and checks that leaving it out keeps 1.2.5's meaning, or stops the game
 * naming it. Keys are in the 1.2.5 client's names, as {@link Era125Members}.
 *
 * <ul>
 *   <li>{@code ItemFood(id, heal, saturation, wolfFood)}: Beta's {@code (id, heal, wolfFood)}; Beta
 *       has no hunger, so no saturation ({@code Items.saturation});
 *   <li>{@code ItemSeeds(id, crop, soil)}: Beta's {@code (id, crop)}, whose seeds go on farmland only;
 *       another soil stops the game ({@code Items.seedSoil}).
 * </ul>
 */
final class Ctors {
    /** 1.2.5 owner and descriptor to {Beta descriptor, helper, how the argument is reached}. */
    private static final Map<String, String[]> SHAPES = new HashMap<>();

    static {
        SHAPES.put("amm(IIFZ)V", new String[] {"(IIZ)V", "Items.saturation(F)V", "under"});
        SHAPES.put("mt(III)V", new String[] {"(II)V", "Items.seedSoil(I)V", "top"});
    }

    private Ctors() {
    }

    /** Whether the bridge builds this 1.2.5 constructor call with Beta's constructor. */
    static boolean shaped(String owner, String desc) {
        return SHAPES.containsKey(owner + desc);
    }

    /**
     * Writes the helper call that takes the argument Beta lacks, right before the constructor call,
     * and answers Beta's descriptor for it. The argument is on top of the stack, or just under the
     * top ({@code under}, both one slot wide).
     */
    static String emit(MethodVisitor out, String owner, String desc) {
        if (SHAPES.get(owner + desc)[2].equals("under")) {
            out.visitInsn(Opcodes.SWAP);
        }
        String[] helper = helper(owner, desc);
        out.visitMethodInsn(Opcodes.INVOKESTATIC, helper[0], helper[1], helper[2], false);
        return helper[3];
    }

    /** The helper class and method a shaped constructor calls, for the reference check. */
    static String[] helper(String owner, String desc) {
        String[] shape = SHAPES.get(owner + desc);
        int paren = shape[1].indexOf('(');
        int dot = shape[1].indexOf('.');
        return new String[] {Era125Members.HELPERS + shape[1].substring(0, dot), shape[1].substring(dot + 1, paren),
            shape[1].substring(paren), shape[0]};
    }
}
