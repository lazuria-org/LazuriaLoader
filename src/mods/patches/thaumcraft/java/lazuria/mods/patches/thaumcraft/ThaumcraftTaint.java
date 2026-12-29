package lazuria.mods.patches.thaumcraft;

import java.util.Arrays;
import java.util.Random;
import lazuria.api.AdapterContext;
import lazuria.api.ClassTransform;
import lazuria.api.Severity;
import lazuria.mods.patches.ModOptions;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * How much taint the world gets, as {@link ModOptions} says: what new land is born with, what pollution and spills add,
 * what flows from chunk to chunk, and whether it changes the land. What is inside machines and tubes is left alone, for the
 * mod's recipes need it. Where nothing is chosen nothing of the mod is changed.
 */
public final class ThaumcraftTaint {
    private static final String AURA = "thaumcraft/SIAuraChunk";
    private static final String EVENTS = "thaumcraft/ThaumCraftEvents";
    /** The classes that put taint into the air themselves; the others pollute, which {@code updateAura} turns into it. */
    private static final String[] SPILL = {"thaumcraft/BlockApparatusWood", "thaumcraft/machine/TileCrucible",
        "thaumcraft/machine/TileFilter", "thaumcraft/world/EntityTaintCreeper"};
    /** Not the world's: at the mod's own amounts its numbers must fall as they always did. */
    private static final Random CHANCE = new Random();
    static int natural = -1;
    static int pollution = 100;
    static int spread = 100;
    static boolean land = true;

    private ThaumcraftTaint() {
    }

    static void patch(AdapterContext context) {
        ModOptions options = ModOptions.of(context, "thaumcraft");
        natural = options.number("taint.natural", 0, 2, -1);
        pollution = options.number("taint.pollution", 0, 200, 100);
        spread = options.number("taint.spread", 0, 200, 100);
        land = options.choice("taint.land", true);
        options.done();
        if (natural >= 0 || pollution != 100 || !land) {
            edit(context, Thaumcraft.CORE, ThaumcraftTaint::core);
        }
        if (pollution != 100 || spread != 100) {
            edit(context, EVENTS, ThaumcraftTaint::events);
        }
        for (String type : pollution != 100 ? SPILL : new String[0]) {
            edit(context, type, ThaumcraftTaint::spills);
        }
    }

    private static void edit(AdapterContext context, String type, ThaumcraftCode.Edit edit) {
        context.transforms().register("thaumcraft-taint-" + type.substring(type.lastIndexOf('/') + 1),
                ClassTransform.Phase.PATCH, 1, ClassTransform.Scope.MOD, Arrays.asList(type, "era125/" + type),
                (name, bytes) -> {
                    int[] found = new int[1];
                    byte[] out = ThaumcraftCode.edit(bytes, edit, found);
                    context.diagnostics().log(found[0] > 0 ? Severity.INFO : Severity.WARNING, name + ": " + found[0]
                            + " places follow the taint options");
                    return out;
                });
    }

    /** What {@code before} becomes when the mod would make it {@code after}. */
    public static int polluted(int after, int before) {
        return after <= before ? after : before + part(after - before, pollution);
    }

    public static int flows(int amount) {
        return part(amount, spread);
    }

    public static int born(int own) {
        return natural < 0 ? own : natural;
    }

    public static boolean changes() {
        return land;
    }

    /** So many hundredths of an amount, the rest of a division by chance: a half of one is one every other time. */
    private static int part(int amount, int hundredths) {
        int all = amount * hundredths;
        return all / 100 + (all % 100 > 0 && CHANCE.nextInt(100) < all % 100 ? 1 : 0);
    }

    /** New land's taint, a spill's, and the one method that turns a block into a tainted one. */
    static int core(ClassNode node) {
        int found = 0;
        for (MethodNode method : node.methods) {
            for (AbstractInsnNode insn : method.instructions.toArray()) {
                if (insn.getOpcode() == Opcodes.GETSTATIC && ((FieldInsnNode) insn).name.equals("taintSpawn")) {
                    method.instructions.insert(insn, call("born", "(I)I"));
                    found++;
                }
            }
            if (method.name.equals("spillTaint")) {
                found += spills(method);
            } else if (method.name.equals("increaseTaintedPlants")) {
                LabelNode own = new LabelNode();
                InsnList asks = new InsnList();
                asks.add(call("changes", "()Z"));
                asks.add(new JumpInsnNode(Opcodes.IFNE, own));
                asks.add(new InsnNode(Opcodes.ICONST_0));
                asks.add(new InsnNode(Opcodes.IRETURN));
                asks.add(own);
                if ((node.version & 0xFFFF) >= Opcodes.V1_6) {
                    asks.add(new org.objectweb.asm.tree.FrameNode(Opcodes.F_SAME, 0, null, 0, null));
                }
                method.instructions.insert(asks);
                found++;
            }
        }
        return found;
    }

    /** The aura's turn: pollution adds one to a chunk's taint, and an amount goes from a neighbour to it. */
    static int events(ClassNode node) {
        int found = 0;
        for (MethodNode method : node.methods) {
            for (AbstractInsnNode insn : method.name.equals("updateAura") ? method.instructions.toArray()
                    : new AbstractInsnNode[0]) {
                AbstractInsnNode sum = taints(insn) ? before(before(insn)) : null;
                if (sum == null || sum.getOpcode() != Opcodes.IADD) {
                    continue;
                }
                AbstractInsnNode added = before(sum);
                if (added.getOpcode() == Opcodes.ICONST_1) {
                    gate(method, insn);
                    found++;
                } else if (added.getOpcode() == Opcodes.ILOAD) {
                    AbstractInsnNode kept = added;
                    while (kept.getOpcode() != Opcodes.ISTORE || ((VarInsnNode) kept).var != ((VarInsnNode) added).var) {
                        kept = kept.getPrevious();
                    }
                    method.instructions.insertBefore(kept, call("flows", "(I)I"));
                    found++;
                }
            }
        }
        return found;
    }

    static int spills(ClassNode node) {
        int found = 0;
        for (MethodNode method : node.methods) {
            found += spills(method);
        }
        return found;
    }

    private static int spills(MethodNode method) {
        int found = 0;
        for (AbstractInsnNode insn : method.instructions.toArray()) {
            if (taints(insn)) {
                gate(method, insn);
                found++;
            }
        }
        return found;
    }

    private static boolean taints(AbstractInsnNode insn) {
        return insn.getOpcode() == Opcodes.PUTFIELD && ((FieldInsnNode) insn).name.equals("taint")
                && ((FieldInsnNode) insn).owner.endsWith(AURA);
    }

    /** Asks for the number that is to be written, with the one that is there. */
    private static void gate(MethodNode method, AbstractInsnNode insn) {
        InsnList asks = new InsnList();
        asks.add(new InsnNode(Opcodes.DUP2));
        asks.add(new InsnNode(Opcodes.SWAP));
        asks.add(new FieldInsnNode(Opcodes.GETFIELD, ((FieldInsnNode) insn).owner, "taint", ((FieldInsnNode) insn).desc));
        asks.add(call("polluted", "(II)I"));
        asks.add(new InsnNode(Opcodes.SWAP));
        asks.add(new InsnNode(Opcodes.POP));
        asks.add(new InsnNode(Opcodes.I2S));
        method.instructions.insertBefore(insn, asks);
    }

    /** The instruction before, past labels and line numbers. */
    private static AbstractInsnNode before(AbstractInsnNode insn) {
        AbstractInsnNode out = insn.getPrevious();
        while (out != null && out.getOpcode() < 0) {
            out = out.getPrevious();
        }
        return out;
    }

    private static MethodInsnNode call(String name, String desc) {
        return new MethodInsnNode(Opcodes.INVOKESTATIC, "lazuria/mods/patches/thaumcraft/ThaumcraftTaint", name, desc, false);
    }
}
