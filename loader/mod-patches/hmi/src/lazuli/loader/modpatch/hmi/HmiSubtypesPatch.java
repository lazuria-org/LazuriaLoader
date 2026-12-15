package lazuli.loader.modpatch.hmi;

import java.util.Collections;
import lazuli.loader.spi.Adapter;
import lazuli.loader.spi.AdapterContext;
import lazuli.loader.spi.Archive;
import lazuli.loader.spi.Claim;
import lazuli.loader.spi.ClassTransform;
import lazuli.loader.spi.Environment;
import lazuli.loader.spi.Severity;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.IincInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * MangoPack's How Many Items (HowManyItems PRE c27, matched by its archive's SHA-256) builds its item list the first
 * time a screen opens ({@code hmi.Utils.itemList}): for each item it counts damage values up from 0 and keeps a stack
 * of each until one repeats the name and icon of an earlier one. An item whose icon moves with its damage forever
 * never repeats: IC2 1.2.5's upgrade module (its icon is its base plus its damage, its name null past its few
 * kinds), which a combo holds with the same-mod rule choosing IC2 1.2.5, filled a guest's heap with millions of
 * stacks and stopped it as its first furnace screen opened. With several ecosystems this patch ends an item's count
 * past 32767, the highest damage a stack keeps in a save or a packet. Alone the mod is unchanged.
 */
public final class HmiSubtypesPatch implements Adapter {
    private static final String JAR_SHA256 = "a3a361ca73f5908229f20dd31ac02dc339019a27d04bd778245944761676c1c0";
    private static final String UTILS = "hmi/Utils";
    private static final int HIGHEST_DAMAGE = 32767;

    @Override
    public String id() {
        return "mod-patch.hmi-subtypes";
    }

    @Override
    public int priority() {
        return 900;
    }

    @Override
    public Claim classify(Archive archive, Environment environment) {
        return Claim.none();
    }

    @Override
    public void configure(AdapterContext context) {
        if (System.getProperty("lazuli.loader.resolve.ids") == null
                || context.archives().stream().noneMatch(a -> a.sha256().equals(JAR_SHA256))) {
            return;
        }
        context.transforms().register("hmi-subtypes", ClassTransform.Phase.PATCH, 0, ClassTransform.Scope.MOD,
                Collections.singletonList(UTILS), (name, bytes) -> {
                    byte[] out = patch(bytes);
                    context.diagnostics().log(out == null ? Severity.WARNING : Severity.INFO, name + ": "
                            + (out == null ? "How Many Items' damage count not found; left as it is"
                            : "How Many Items counts an item's damage values up to " + HIGHEST_DAMAGE));
                    return out;
                });
    }

    /**
     * The class with {@code itemList}'s inner count ({@code iinc damage 1}, then back) leaving for the next item
     * (the label before the outer {@code iinc item 1}) once the damage passes {@value #HIGHEST_DAMAGE}; else null.
     */
    public static byte[] patch(byte[] bytes) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        for (MethodNode method : node.methods) {
            if (!method.name.equals("itemList")) {
                continue;
            }
            IincInsnNode inner = null;
            LabelNode nextItem = null;
            for (AbstractInsnNode insn : method.instructions) {
                if (insn instanceof IincInsnNode && ((IincInsnNode) insn).incr == 1) {
                    AbstractInsnNode before = insn.getPrevious();
                    while (before != null && before.getOpcode() < 0 && !(before instanceof LabelNode)) {
                        before = before.getPrevious();
                    }
                    if (inner != null && nextItem == null && before instanceof LabelNode
                            && ((IincInsnNode) insn).var != inner.var) {
                        nextItem = (LabelNode) before;
                    } else if (inner == null) {
                        inner = (IincInsnNode) insn;
                    }
                }
            }
            if (inner == null || nextItem == null) {
                return null;
            }
            InsnList bound = new InsnList();
            bound.add(new VarInsnNode(Opcodes.ILOAD, inner.var));
            bound.add(new IntInsnNode(Opcodes.SIPUSH, HIGHEST_DAMAGE));
            bound.add(new JumpInsnNode(Opcodes.IF_ICMPGT, nextItem));
            method.instructions.insert(inner, bound);
            ClassWriter writer = new ClassWriter(0);
            node.accept(writer);
            return writer.toByteArray();
        }
        return null;
    }
}
