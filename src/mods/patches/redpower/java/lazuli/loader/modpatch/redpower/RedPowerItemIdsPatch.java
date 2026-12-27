package lazuli.loader.modpatch.redpower;

import java.util.Arrays;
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
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * RedPower Core 2.0pr5b2 for Minecraft 1.2.5 ({@code RedPowerCore-2.0pr5b2.zip}, matched by its SHA-256). When an
 * item's configured number is held, its {@code Config.getItemID} searches the item table from 1024 for a free
 * index, saves the index less 256 in its file and returns the index itself, which the item's constructor raises by
 * 256 again: the index found stays free, so each later item finds and saves the same one (768), and the next launch,
 * or a guest given the file, stops on "ItemID 768 exists". With several ecosystems sharing the game, where
 * another ecosystem's items hold RedPower's defaults, this patch returns the number it saves (the index less 256),
 * tells the 1.2.5 bridge it is taken, and lets the search read the bridge's item view ({@code Ids.searchItems}: a
 * number another 1.2.5 mod's file or the bridge holds reads as taken). Alone the mod is unchanged.
 */
public final class RedPowerItemIdsPatch implements Adapter {
    private static final String CORE_SHA256 = "e9873e96bd970ebe7e3e430a1d0bcc21d06fd7d4e1c8906b41d83c7d367bb07d";
    private static final String CONFIG = "eloraam/core/Config";
    private static final String IDS = "lazuli/loader/adapter/bridge125/api/Ids";
    private static final int ITEM_BASE = 256;

    @Override
    public String id() {
        return "mod-patch.redpower-item-ids";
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
        Archive core = context.archives().stream().filter(a -> a.sha256().equals(CORE_SHA256)).findFirst()
                .orElse(null);
        if (System.getProperty("lazuli.loader.resolve.ids") == null || core == null) {
            return;
        }
        // an archive sharing a class name with it (MangoPack's Beta RedPower) keeps the names; the 1.2.5 one moves
        boolean moved = context.archives().stream().anyMatch(a -> !a.sha256().equals(CORE_SHA256)
                && a.origin() != Archive.Origin.DERIVED && a.entries().stream()
                .anyMatch(e -> e.endsWith(".class") && core.has(e)));
        context.transforms().register("redpower-item-ids", ClassTransform.Phase.PATCH, 0, ClassTransform.Scope.MOD,
                Arrays.asList(moved ? "era125/" + CONFIG : CONFIG), (name, bytes) -> {
                    byte[] out = patch(bytes);
                    context.diagnostics().log(out == null ? Severity.WARNING : Severity.INFO, name + ": "
                            + (out == null ? "RedPower's item search not found; left as it is"
                            : "RedPower's item search returns the number it saves"));
                    return out;
                });
    }

    /** The patched class, or null when {@code getItemID} does not have the searched shape. */
    public static byte[] patch(byte[] bytes) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        for (MethodNode method : node.methods) {
            if (method.name.equals("getItemID") && method.desc.equals("(Ljava/lang/String;)I") && rewrite(method)) {
                ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
                node.accept(writer);
                return writer.toByteArray();
            }
        }
        return null;
    }

    /**
     * In the search ({@code index; 256; isub; <save>; index; ireturn}): the return gets the saved number and tells
     * the bridge, and each read of the item table indexed by the search's index reads the bridge's view.
     */
    private static boolean rewrite(MethodNode method) {
        int index = -1;
        AbstractInsnNode back = null;
        for (AbstractInsnNode insn : method.instructions) {
            if (insn.getOpcode() == Opcodes.ILOAD && isBase(next(insn)) && op(next(next(insn))) == Opcodes.ISUB) {
                AbstractInsnNode save = next(next(next(insn)));
                AbstractInsnNode load = next(save);
                if (save instanceof MethodInsnNode && op(load) == Opcodes.ILOAD
                        && ((VarInsnNode) load).var == ((VarInsnNode) insn).var && op(next(load)) == Opcodes.IRETURN) {
                    index = ((VarInsnNode) insn).var;
                    back = load;
                }
            }
        }
        if (back == null) {
            return false;
        }
        InsnList saved = new InsnList();
        saved.add(new IntInsnNode(Opcodes.SIPUSH, ITEM_BASE));
        saved.add(new InsnNode(Opcodes.ISUB));
        saved.add(new InsnNode(Opcodes.DUP));
        saved.add(new MethodInsnNode(Opcodes.INVOKESTATIC, IDS, "configuredItem", "(I)V", false));
        method.instructions.insert(back, saved);
        for (AbstractInsnNode insn : method.instructions.toArray()) {
            if (insn.getOpcode() == Opcodes.GETSTATIC && ((FieldInsnNode) insn).desc.startsWith("[L")
                    && op(next(insn)) == Opcodes.ILOAD && ((VarInsnNode) next(insn)).var == index) {
                method.instructions.set(insn, new MethodInsnNode(Opcodes.INVOKESTATIC, IDS, "searchItems",
                        "()" + ((FieldInsnNode) insn).desc, false));
            }
        }
        return true;
    }

    private static boolean isBase(AbstractInsnNode insn) {
        return insn != null && insn.getOpcode() == Opcodes.SIPUSH && ((IntInsnNode) insn).operand == ITEM_BASE;
    }

    private static int op(AbstractInsnNode insn) {
        return insn == null ? -1 : insn.getOpcode();
    }

    /** The next instruction that is not a label, line number or frame. */
    private static AbstractInsnNode next(AbstractInsnNode insn) {
        AbstractInsnNode n = insn == null ? null : insn.getNext();
        while (n != null && n.getOpcode() < 0) {
            n = n.getNext();
        }
        return n;
    }
}
