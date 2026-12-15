package lazuli.loader.host.ornithe;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import lazuli.loader.spi.Environment;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;
import org.spongepowered.asm.mixin.transformer.ext.ITargetClassContext;

/**
 * Rule {@code packets.side-split} (loader/docs/HOST_CONTRACT.md): on the host wire both ends run the client's
 * handlers of a packet. A host runs the client game, so Fabric keeps a mod's handlers limited to the client
 * ({@code @Environment}) there and leaves out those limited to the server, as on a guest. A packet mixin whose client
 * handlers on the packet's stream are symmetric (they write and read) speak the same format at both ends. One whose
 * client handlers only read the stream or only write it pairs with the server's half (Hardcore Mod reads a login flag
 * only the server writes; Frame Animation marks the client's login for a server check): host and guest would both
 * read a field nobody writes, or both write a mark meant for a server. On a host and on a client that joins hosts,
 * those one-sided handlers are left out of the packet class, named, so both ends speak the original format; the
 * mod's other handlers apply. A launch that neither hosts nor joins is unchanged.
 */
final class PacketSides {
    /** The game's packet class (Feather {@code Packet}); its subclasses are the packets. */
    private static final String PACKET = "net/minecraft/unmapped/C_03562565";
    private static final String SIDE = "Lnet/fabricmc/api/Environment;";
    private static final String READS = "Ljava/io/DataInputStream;";
    private static final String WRITES = "Ljava/io/DataOutputStream;";
    /** Per class being transformed: each handler's annotations before its injector was taken out. */
    private static final Map<String, List<Runnable>> OPEN = new ConcurrentHashMap<>();

    private PacketSides() {
    }

    /** Before Mixin applies a packet class's mixins on a host or a joining client: one-sided handlers leave. */
    static void before(ITargetClassContext context) {
        String target = context.getClassNode().name;
        if (!speaksHostWire() || !context.getClassInfo().hasSuperClass(PACKET)) {
            return;
        }
        List<Runnable> left = new ArrayList<>();
        try {
            for (Object each : MixinNodes.mixins(context)) {
                IMixinInfo mixin = (IMixinInfo) each;
                List<MethodNode> reads = sided(MixinNodes.stateNode(mixin), READS);
                List<MethodNode> writes = sided(MixinNodes.stateNode(mixin), WRITES);
                if (reads.isEmpty() == writes.isEmpty()) {
                    continue;
                }
                for (MethodNode handler : reads.isEmpty() ? writes : reads) {
                    left.add(MixinNodes.takeOut(handler, injector(handler)));
                    System.err.println("lazuli-loader: packets.side-split: " + target + ": " + mixin.getClassName()
                            + "." + handler.name + " (" + mixin.getConfig().getName() + ") " + (reads.isEmpty()
                            ? "writes" : "reads") + " the packet for one side only; left out on the host wire");
                }
            }
        } catch (ReflectiveOperationException | RuntimeException error) {
            left.forEach(Runnable::run);
            throw new IllegalStateException("packets.side-split: " + target + ": mixins unreadable: " + error, error);
        }
        if (!left.isEmpty()) {
            OPEN.put(target, left);
        }
    }

    /** Once the class is done: the handlers' annotations as they were. */
    static void after(ClassNode target) {
        List<Runnable> left = OPEN.remove(target.name);
        if (left != null) {
            left.forEach(Runnable::run);
        }
    }

    /** Whether this launch hosts a world or joins hosts: its packets are the host wire's. */
    private static boolean speaksHostWire() {
        Environment env = lazuli.loader.core.config.ConfiguredEnvironment.active();
        String mode = env != null ? env.property("host.mode", "off")
                : System.getProperty("lazuli.loader.host.mode", "off");
        String join = env != null ? env.property("host.join", "off")
                : System.getProperty("lazuli.loader.host.join", "off");
        return !mode.equals("off") || join.equals("on");
    }

    /** The mixin's injector handlers limited to one environment that take the packet's given stream. */
    private static List<MethodNode> sided(ClassNode mixin, String stream) {
        List<MethodNode> found = new ArrayList<>();
        for (MethodNode method : mixin.methods) {
            if (!method.desc.contains(stream) || method.invisibleAnnotations == null || injector(method) == null) {
                continue;
            }
            for (AnnotationNode annotation : method.invisibleAnnotations) {
                if (SIDE.equals(annotation.desc)) {
                    found.add(method);
                    break;
                }
            }
        }
        return found;
    }

    private static AnnotationNode injector(MethodNode method) {
        for (AnnotationNode annotation : method.visibleAnnotations == null ? new ArrayList<AnnotationNode>()
                : method.visibleAnnotations) {
            AnnotationNode injector = MixinNodes.injector(annotation);
            if (injector != null) {
                return injector;
            }
        }
        return null;
    }
}
