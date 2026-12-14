package lazuli.loader.modpatch.mangotweaks;

import java.lang.reflect.Field;
import java.util.Collections;
import java.util.Map;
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
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * MangoPack's Mango Tweaks jar-mod ({@code PlayerBaseMangoTweak}, matched by its archive's SHA-256) keeps the
 * player's 2x2 crafting grid in the world's {@code mangotweaks.dat}: it writes a slot's stack under
 * {@code stack<slot>} only when the slot holds one, and on each player load reads all four keys, a missing one as
 * an empty compound, which the game reads as an empty stack and the mod drops. With StationAPI sharing the game
 * each such read is a stack without StationAPI's item name, and StationAPI logs "Attempted to load an item stack
 * without Station Flattening ID", four times per player load. With several ecosystems, this patch reads a slot
 * only when its key is saved; the mod keeps the same grid. Alone the mod is unchanged.
 */
public final class MangoTweaksGridPatch implements Adapter {
    private static final String JAR_SHA256 = "40b694628d72ac8fc8563757be79b95357e016d4d9adcf4f059af1707e6db5ca";
    private static final String PLAYER_BASE = "meefy/mangotweak/PlayerBaseMangoTweak";
    private static final String READ = "readCustomData";
    private static final String KEY = "stack";
    private static final String SELF = MangoTweaksGridPatch.class.getName().replace('.', '/');

    @Override
    public String id() {
        return "mod-patch.mangotweaks-grid";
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
        context.transforms().register("mangotweaks-grid", ClassTransform.Phase.PATCH, 0, ClassTransform.Scope.MOD,
                Collections.singletonList(PLAYER_BASE), (name, bytes) -> {
                    byte[] out = patch(bytes);
                    context.diagnostics().log(out == null ? Severity.WARNING : Severity.INFO, name + ": "
                            + (out == null ? "Mango Tweaks' grid read not found; left as it is"
                            : "Mango Tweaks reads a crafting grid slot only when it is saved"));
                    return out;
                });
    }

    /** The patched class, or null when {@code readCustomData} does not have the read shape. */
    public static byte[] patch(byte[] bytes) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        for (MethodNode method : node.methods) {
            if (method.name.equals(READ) && method.desc.equals("()V") && rewrite(method)) {
                ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
                node.accept(writer);
                return writer.toByteArray();
            }
        }
        return null;
    }

    /**
     * In the loop ({@code new <stack>; dup; <tag>; "stack" + <slot>; getCompound; <init>(tag); ...; ifeq next}):
     * before the {@code new}, {@code if (!held(tag, slot)) goto next}, where {@code next} is the slot's end the
     * mod jumps to for an empty stack.
     */
    private static boolean rewrite(MethodNode method) {
        for (AbstractInsnNode insn : method.instructions) {
            if (insn.getOpcode() != Opcodes.NEW || op(next(insn)) != Opcodes.DUP
                    || op(next(next(insn))) != Opcodes.ALOAD) {
                continue;
            }
            String stack = ((TypeInsnNode) insn).desc;
            int tag = ((VarInsnNode) next(next(insn))).var;
            int slot = -1;
            MethodInsnNode init = null;
            for (AbstractInsnNode n = next(insn); n != null && init == null; n = next(n)) {
                if (n instanceof MethodInsnNode && ((MethodInsnNode) n).name.equals("append")
                        && ((MethodInsnNode) n).desc.startsWith("(I)") && op(previous(n)) == Opcodes.ILOAD) {
                    slot = ((VarInsnNode) previous(n)).var;
                } else if (n.getOpcode() == Opcodes.INVOKESPECIAL && ((MethodInsnNode) n).owner.equals(stack)) {
                    init = (MethodInsnNode) n;
                }
            }
            LabelNode end = null;
            for (AbstractInsnNode n = init; n != null && end == null; n = next(n)) {
                if (n.getOpcode() == Opcodes.IFEQ) {
                    end = ((JumpInsnNode) n).label;
                }
            }
            if (slot < 0 || init == null || end == null || !init.desc.startsWith("(L") || !init.desc.endsWith(";)V")) {
                continue;
            }
            InsnList held = new InsnList();
            held.add(new VarInsnNode(Opcodes.ALOAD, tag));
            held.add(new VarInsnNode(Opcodes.ILOAD, slot));
            held.add(new MethodInsnNode(Opcodes.INVOKESTATIC, SELF, "held", "(Ljava/lang/Object;I)Z", false));
            held.add(new JumpInsnNode(Opcodes.IFEQ, end));
            method.instructions.insertBefore(insn, held);
            return true;
        }
        return false;
    }

    /** Whether the grid's compound holds {@code stack<slot>}: the compound's one map of tags has the key. */
    public static boolean held(Object tag, int slot) {
        for (Class<?> type = tag.getClass(); type != null; type = type.getSuperclass()) {
            for (Field field : type.getDeclaredFields()) {
                if (Map.class.isAssignableFrom(field.getType())
                        && !java.lang.reflect.Modifier.isStatic(field.getModifiers())) {
                    try {
                        field.setAccessible(true);
                        return ((Map<?, ?>) field.get(tag)).containsKey(KEY + slot);
                    } catch (IllegalAccessException error) {
                        throw new IllegalStateException("mangotweaks-grid: a compound's tags unreadable", error);
                    }
                }
            }
        }
        throw new IllegalStateException("mangotweaks-grid: a compound without a tag map: " + tag.getClass());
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

    private static AbstractInsnNode previous(AbstractInsnNode insn) {
        AbstractInsnNode n = insn == null ? null : insn.getPrevious();
        while (n != null && n.getOpcode() < 0) {
            n = n.getPrevious();
        }
        return n;
    }
}
