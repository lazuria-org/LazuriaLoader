package lazuria.mods.patches.zeppelin;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import lazuria.api.Adapter;
import lazuria.api.AdapterContext;
import lazuria.api.Archive;
import lazuria.api.Claim;
import lazuria.api.ClassTransform;
import lazuria.api.Environment;
import lazuria.api.Mappings;
import lazuria.api.Severity;
import lazuria.api.Side;
import lazuria.core.Hooks;
import lazuria.mods.patches.GuestMessages;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * A guest steers the Zeppelin it stands on. The mod takes its eight keys, all on the number pad, in the player's own game,
 * and has each press do its work on every ship that game's player stands on: it knows no pilot. A guest's game knows no
 * ship to steer, for the host has them. A guest's press now goes to the host, where the mod's own code does its work as
 * that guest: whoever stands on deck steers, and one who stands beside does not.
 */
public final class GuestSteeringPatch implements Adapter {
    private static final String CHANNEL = "LazuriaZeppelin";
    private static final String MOD = "mod_Zeppelin";
    private static final String SELF = "lazuria/mods/patches/zeppelin/GuestSteeringPatch";
    /** The mod's keys by their fields, which bear the names of what its ships do. */
    private static final List<String> KEYS = Arrays.asList("increaseSpeed", "decreaseSpeed", "rotateLeft", "rotateRight",
            "ascend", "descend", "stop", "align");

    @Override
    public String id() {
        return "mod-patch.guest-steering";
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
        if (context.environment().side() != Side.CLIENT) {
            return; // a host is a client
        }
        Mappings names = context.mappings();
        String pressed = names.mapDescriptor("official", "(Lqb;)V");
        context.transforms().register("guest-steering", ClassTransform.Phase.PATCH, 0, ClassTransform.Scope.MOD,
                Collections.singletonList(MOD), (name, bytes) -> {
                    byte[] out = telling(bytes, pressed);
                    context.diagnostics().log(out == null ? Severity.WARNING : Severity.INFO, name + ": " + (out == null
                            ? "a ship's keys not found; guests steer none" : "a guest steers the ship it stands on"));
                    return out;
                });
        GuestMessages.on(context, CHANNEL, (player, in) -> {
            int key = in.readUnsignedByte();
            if (key < KEYS.size()) {
                steer(KEYS.get(key));
            }
        });
    }

    /** The class with {@code KeyboardEvent} telling the host first, and done when it did; null without it. */
    public static byte[] telling(byte[] bytes, String pressed) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        for (MethodNode method : node.methods) {
            if (method.name.equals("KeyboardEvent") && method.desc.equals(pressed)) {
                LabelNode own = new LabelNode();
                InsnList head = new InsnList();
                head.add(new VarInsnNode(Opcodes.ALOAD, 1));
                head.add(new MethodInsnNode(Opcodes.INVOKESTATIC, SELF, "told", "(Ljava/lang/Object;)Z", false));
                head.add(new JumpInsnNode(Opcodes.IFEQ, own));
                head.add(new InsnNode(Opcodes.RETURN));
                head.add(own);
                method.instructions.insert(head);
                method.maxStack = Math.max(method.maxStack, 1);
                ClassWriter writer = new ClassWriter(0); // its class files have no stack map frames
                node.accept(writer);
                return writer.toByteArray();
            }
        }
        return null;
    }

    /** On a guest: the key goes to the host, which has the ships. False where this client is no host's guest. */
    public static boolean told(Object binding) {
        try {
            for (int key = 0; key < KEYS.size(); key++) {
                if (GuestMessages.type(MOD).getField(KEYS.get(key)).get(null) == binding) {
                    return Boolean.TRUE.equals(Hooks.fire("hosting.payload-send", CHANNEL, new byte[] {(byte) key}).result());
                }
            }
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("Zeppelin's keys", error);
        }
        return false; // another mod's key
    }

    /** On the host, as the guest that pressed: the ships look for the game's player on their deck, who that guest is now. */
    private static void steer(String way) {
        try {
            Object ships = GuestMessages.type("Zeppelin.CraftManager").getMethod("getInstance").invoke(null);
            Method does = ships.getClass().getMethod(way);
            does.invoke(ships);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("Zeppelin's ships do not " + way, error);
        }
    }
}
