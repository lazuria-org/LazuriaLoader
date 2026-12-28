package lazuria.mods.patches.zeppelin;

import java.util.Collections;
import lazuria.api.Adapter;
import lazuria.api.AdapterContext;
import lazuria.api.Archive;
import lazuria.api.Claim;
import lazuria.api.ClassTransform;
import lazuria.api.Environment;
import lazuria.api.Mappings;
import lazuria.api.Severity;
import lazuria.hooks.b173.Access;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Wireless Redstone's clocker switches at its place, and no longer whatever stands there. A thread of the mod's holds a
 * list of the clockers and sets the lowest bit of each one's block, its lamp, without a look at the block. A clocker that
 * is broken takes two off that list at most, and one that a Zeppelin carried and put down is on it three times: from then
 * on every block set at that place lost its damage's lowest bit. A block of several kinds so became another one than its
 * block entity was made for, and its mod threw as it was drawn, clicked or broken.
 */
public final class ClockerPlacePatch implements Adapter {
    private static final String CLOCKER = "BlockRedstoneWirelessClocker";
    private static final String SELF = "lazuria/mods/patches/zeppelin/ClockerPlacePatch";

    @Override
    public String id() {
        return "mod-patch.clocker-place";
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
        Mappings names = context.mappings();
        String set = names.mapDescriptor("official", "(Lfd;IIIZ)V");
        String get = names.mapDescriptor("official", "(Lfd;III)Z");
        context.transforms().register("clocker-place", ClassTransform.Phase.PATCH, 0, ClassTransform.Scope.MOD,
                Collections.singletonList(CLOCKER), (name, bytes) -> {
                    byte[] out = guarded(bytes, set, get);
                    context.diagnostics().log(out == null ? Severity.WARNING : Severity.INFO, name + ": " + (out == null
                            ? "the clocker's switch not found; left as it is" : "a clocker switches where one stands alone"));
                    return out;
                });
    }

    /** Whether the block stands there; a question without a world is left to the mod. */
    public static boolean stands(Object block, Object world, int x, int y, int z) {
        if (world == null) {
            return true;
        }
        Object[] blocks = (Object[]) Access.block_table(null);
        int id = (Integer) Access.world_block(world, x, y, z);
        return id > 0 && id < blocks.length && blocks[id] == block;
    }

    /** The class with its lamp's {@code setState} and {@code getState} asking {@link #stands} first; null without them. */
    public static byte[] guarded(byte[] bytes, String set, String get) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        int found = 0;
        for (MethodNode method : node.methods) {
            boolean sets = method.name.equals("setState") && method.desc.equals(set);
            if (!sets && !(method.name.equals("getState") && method.desc.equals(get))) {
                continue;
            }
            found++;
            LabelNode there = new LabelNode();
            InsnList head = new InsnList();
            head.add(new VarInsnNode(Opcodes.ALOAD, 0));
            head.add(new VarInsnNode(Opcodes.ALOAD, 1));
            for (int local = 2; local <= 4; local++) {
                head.add(new VarInsnNode(Opcodes.ILOAD, local));
            }
            head.add(new MethodInsnNode(Opcodes.INVOKESTATIC, SELF, "stands", "(Ljava/lang/Object;Ljava/lang/Object;III)Z", false));
            head.add(new JumpInsnNode(Opcodes.IFNE, there));
            if (Type.getReturnType(method.desc) == Type.BOOLEAN_TYPE) {
                head.add(new InsnNode(Opcodes.ICONST_0));
                head.add(new InsnNode(Opcodes.IRETURN));
            } else {
                head.add(new InsnNode(Opcodes.RETURN));
            }
            head.add(there);
            method.instructions.insert(head);
            method.maxStack = Math.max(method.maxStack, 5);
        }
        if (found != 2) {
            return null;
        }
        ClassWriter writer = new ClassWriter(0); // its class files have no stack map frames
        node.accept(writer);
        return writer.toByteArray();
    }
}
