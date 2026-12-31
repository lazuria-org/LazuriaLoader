package lazuria.multiplayer;

import java.util.Collections;
import lazuria.api.AdapterContext;
import lazuria.api.ClassTransform;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;

/** Keep the entered DNS name for hostname validation before the game resolves it to an IP address. */
final class JoinTransport {
    private JoinTransport() { }

    static void register(AdapterContext context) {
        String mode = lazuria.launch.network.GameSocket.checkMode(context.environment().property("host.join-tls", "auto"));
        String handler = context.mappings().mapClass("intermediary", "net/minecraft/unmapped/C_88014908");
        context.transforms().register("guest-transport", ClassTransform.Phase.PATCH, 0, ClassTransform.Scope.GAME,
                Collections.singleton(handler), (name, bytes) -> rewrite(bytes, mode));
    }

    static byte[] rewrite(byte[] bytes, String mode) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        for (MethodNode method : node.methods) {
            if (!method.name.equals("<init>")) continue;
            TypeInsnNode allocation = null;
            MethodInsnNode lookup = null;
            for (AbstractInsnNode insn : method.instructions.toArray()) {
                if (insn.getOpcode() == Opcodes.NEW && ((TypeInsnNode) insn).desc.equals("java/net/Socket")) {
                    allocation = (TypeInsnNode) insn;
                    lookup = null;
                } else if (allocation != null && insn instanceof MethodInsnNode) {
                    MethodInsnNode call = (MethodInsnNode) insn;
                    if (call.owner.equals("java/net/InetAddress") && call.name.equals("getByName")
                            && call.desc.equals("(Ljava/lang/String;)Ljava/net/InetAddress;")) lookup = call;
                    if (call.owner.equals("java/net/Socket") && call.name.equals("<init>")
                            && call.desc.equals("(Ljava/net/InetAddress;I)V") && lookup != null
                            && allocation.getNext().getOpcode() == Opcodes.DUP) {
                        method.instructions.remove(allocation.getNext());
                        method.instructions.remove(allocation);
                        method.instructions.remove(lookup);
                        method.instructions.insertBefore(call, new LdcInsnNode(mode));
                        method.instructions.set(call, new MethodInsnNode(Opcodes.INVOKESTATIC,
                                "lazuria/launch/network/GameSocket", "open",
                                "(Ljava/lang/String;ILjava/lang/String;)Ljava/net/Socket;", false));
                        ClassWriter writer = new ClassWriter(0);
                        node.accept(writer);
                        return writer.toByteArray();
                    }
                }
            }
        }
        throw new IllegalStateException("Cannot install secure Beta connections on this client");
    }
}
