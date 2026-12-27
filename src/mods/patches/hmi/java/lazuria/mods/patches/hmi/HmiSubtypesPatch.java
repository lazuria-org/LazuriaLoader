package lazuria.mods.patches.hmi;

import java.util.Collections;
import lazuria.api.Adapter;
import lazuria.api.AdapterContext;
import lazuria.api.Archive;
import lazuria.api.Claim;
import lazuria.api.ClassTransform;
import lazuria.api.Environment;
import lazuria.api.Severity;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.IincInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * How Many Items (HowManyItems PRE c27, matched by the code it changes) builds its item list the first
 * time a screen opens ({@code hmi.Utils.itemList}): for each item it counts damage values up from 0 and keeps a stack
 * of each until one repeats the name and icon of an earlier one. An item whose icon moves with its damage forever
 * never repeats: IC2 1.2.5's upgrade module (its icon is its base plus its damage, its name null past its few
 * kinds), which a mixed game holds with the same-mod rule choosing IC2 1.2.5, filled a guest's heap with millions of
 * stacks and stopped it as its first furnace screen opened. With several ecosystems this patch ends an item's count
 * at its last kind: where {@code HiddenStacks.last} finds its name the same, or none, for {@code HiddenStacks.SAME}
 * damages on end, and past 32767, the highest damage a stack keeps in a save or a packet, at the latest.
 *
 * <p>For each of those stacks the mod also walks its whole list of hidden stacks. With three packs that held a guest's
 * first screen for over half a minute, and its host dropped it for its silence. The patch hands each walk only the hidden
 * stacks of the same item and damage ({@code HiddenStacks}), in their order: the mod's own comparison still decides,
 * and could match no other. What the loader keeps out of the game ({@code KeptOut}: blocks and items of 1.2.5's own
 * that Beta does not have) is not listed at all. Alone the mod is unchanged.
 */
public final class HmiSubtypesPatch implements Adapter {
    private static final String UTILS = "hmi/Utils";
    private static final String HIDDEN_STACKS = "lazuria/mods/patches/hmi/HiddenStacks";
    private static final String STACK = "net/minecraft/unmapped/C_88708284";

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
        if (System.getProperty("lazuria.resolve.ids") == null) {
            return;
        }
        HiddenStacks.stack = context.mappings().mapClass("intermediary", STACK).replace('/', '.');
        HiddenStacks.name = context.mappings().mapMethod("intermediary", STACK, "m_27822537", "()Ljava/lang/String;");
        context.transforms().register("hmi-subtypes", ClassTransform.Phase.PATCH, 0, ClassTransform.Scope.MOD,
                Collections.singletonList(UTILS), (name, bytes) -> {
                    byte[] out = patch(bytes);
                    context.diagnostics().log(out == null ? Severity.WARNING : Severity.INFO, name + ": "
                            + (out == null ? "How Many Items' damage count not found; left as it is"
                            : "How Many Items counts an item's damage values up to its last kind"));
                    return out;
                });
    }

    /**
     * The class with {@code itemList}'s inner count ({@code iinc damage 1}, then back) leaving for the next item
     * (the label before the outer {@code iinc item 1}) once the damage passes the item's last kind; else null.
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
            AbstractInsnNode outer = nextItem;
            while (!(outer instanceof IincInsnNode)) {
                outer = outer.getNext();
            }
            bound.add(new VarInsnNode(Opcodes.ILOAD, ((IincInsnNode) outer).var));
            bound.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HIDDEN_STACKS, "last", "(I)I", false));
            bound.add(new JumpInsnNode(Opcodes.IF_ICMPGT, nextItem));
            method.instructions.insert(inner, bound);
            narrowHiddenWalks(method);
            for (AbstractInsnNode insn : method.instructions.toArray()) {
                if (insn.getOpcode() == Opcodes.ARETURN) {
                    method.instructions.insertBefore(insn, new MethodInsnNode(Opcodes.INVOKESTATIC, HIDDEN_STACKS, "listed",
                            "(Ljava/util/ArrayList;)Ljava/util/ArrayList;", false));
                }
            }
            ClassWriter writer = new ClassWriter(0);
            node.accept(writer);
            return writer.toByteArray();
        }
        return null;
    }

    /** Each {@code stack = ...; GuiOverlay.hiddenItems.iterator()} walks the hidden stacks like {@code stack} only. */
    private static void narrowHiddenWalks(MethodNode method) {
        for (AbstractInsnNode insn : method.instructions.toArray()) {
            if (!(insn instanceof FieldInsnNode) || !((FieldInsnNode) insn).name.equals("hiddenItems")) {
                continue;
            }
            AbstractInsnNode stored = insn.getPrevious();
            while (stored != null && stored.getOpcode() < 0) {
                stored = stored.getPrevious();
            }
            if (stored == null || stored.getOpcode() != Opcodes.ASTORE) {
                continue;
            }
            InsnList narrow = new InsnList();
            narrow.add(new VarInsnNode(Opcodes.ALOAD, ((VarInsnNode) stored).var));
            narrow.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HIDDEN_STACKS, "like",
                    "(Ljava/util/ArrayList;Ljava/lang/Object;)Ljava/util/ArrayList;", false));
            method.instructions.insert(insn, narrow);
        }
    }
}
