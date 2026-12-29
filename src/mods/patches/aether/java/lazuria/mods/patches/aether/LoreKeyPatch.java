package lazuria.mods.patches.aether;

import java.lang.reflect.Method;
import java.util.Collections;
import lazuria.api.Adapter;
import lazuria.api.AdapterContext;
import lazuria.api.Archive;
import lazuria.api.Claim;
import lazuria.api.ClassTransform;
import lazuria.api.Environment;
import lazuria.core.Hooks;
import lazuria.mods.patches.GuestMessages;
import lazuria.mods.patches.HostedMod;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/** A lore key is an action. The mod chooses the book in the dimension of the player pressing it. */
public final class LoreKeyPatch implements Adapter {
    private static final String MOD = "mod_Aether";
    private static final String CHANNEL = "LazuriaLore";
    private static final String SELF = "lazuria/mods/patches/aether/LoreKeyPatch";
    static Runnable action;

    @Override
    public String id() {
        return "mod-patch.lore-key-guest";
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
        if (!GuestMessages.plays(context, "8a833ee21b6323b2df763a175c92d28a2e5295e1375dad2a51a94dc33711efb6")
                && !GuestMessages.plays(context, "e5262b6e8a8e06d9e97a6b93858ec239345308088b2daf6f2cd0310e196bb955")) {
            return;
        }
        context.transforms().register("lore-key", ClassTransform.Phase.PATCH, 0, ClassTransform.Scope.MOD,
                Collections.singletonList(MOD), (name, bytes) -> {
                    ClassNode node = new ClassNode();
                    new ClassReader(bytes).accept(node, 0);
                    if (!route(node)) {
                        return HostedMod.missed(context.diagnostics(), "lore-key", name);
                    }
                    ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
                    node.accept(writer);
                    return writer.toByteArray();
                });
        GuestMessages.on(context, CHANNEL, (player, in) -> {
            if (action != null && in.available() == 0) {
                action.run();
            }
        });
    }

    public static boolean told() {
        return Boolean.TRUE.equals(Hooks.fire("hosting.payload-send", CHANNEL, new byte[0]).result());
    }

    /** Only an actual key registration supplies an action. No item, position or dimension comes from the wire. */
    public static void bind(Object mod, Object binding) {
        action = () -> {
            try {
                Method event = mod.getClass().getMethod("KeyboardEvent", binding.getClass());
                event.invoke(mod, binding);
            } catch (ReflectiveOperationException error) {
                throw new IllegalStateException("lore key", error);
            }
        };
    }

    static boolean route(ClassNode node) {
        int bound = 0;
        int keys = 0;
        for (MethodNode m : node.methods) {
            for (AbstractInsnNode i : m.instructions.toArray()) {
                if (!(i instanceof FieldInsnNode) || i.getOpcode() != Opcodes.GETFIELD
                        || !((FieldInsnNode) i).name.equals("key_loreGain")) {
                    continue;
                }
                AbstractInsnNode next = i.getNext();
                InsnList add = new InsnList();
                if (m.name.equals("<init>") && next.getOpcode() == Opcodes.ICONST_0
                        && next.getNext() instanceof MethodInsnNode && ((MethodInsnNode) next.getNext()).name.equals("RegisterKey")) {
                    add.add(new InsnNode(Opcodes.DUP2));
                    add.add(new MethodInsnNode(Opcodes.INVOKESTATIC, SELF, "bind",
                            "(Ljava/lang/Object;Ljava/lang/Object;)V", false));
                    m.instructions.insert(i, add);
                    bound++;
                } else if (m.name.equals("KeyboardEvent") && next.getOpcode() == Opcodes.IF_ACMPNE) {
                    add.add(new MethodInsnNode(Opcodes.INVOKESTATIC, SELF, "told", "()Z", false));
                    add.add(new JumpInsnNode(Opcodes.IFNE, ((JumpInsnNode) next).label));
                    m.instructions.insert(next, add);
                    keys++;
                }
            }
        }
        return bound == 1 && keys == 1;
    }
}
