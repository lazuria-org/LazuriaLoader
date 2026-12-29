package lazuria.multiplayer.modcode;

import java.util.HashMap;
import java.util.Map;
import lazuria.api.AdapterContext;
import lazuria.api.ClassTransform;
import lazuria.api.Mappings;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * StationAPI's and Glass Networking's mod messages on a host (rule {@code net.mod-messages}), carried as
 * StationAPI's own server carries them. The host runs their client side, where a message "to a player" or "to
 * the server" is handled on the spot (single player has one game). On the host, a message to a guest's player
 * goes on that guest's connection instead, and to an entity's watchers on each watching guest's; a guest's
 * message the host receives is handled as single player handles its own (no network handler), with the
 * guest as the game's player. Good Flags opens its paint screen through such a message.
 */
public final class ModMessages {
    /** The host's side: where a message goes, and a guest's message received. */
    public interface Route {
        /** Sends {@code message} to {@code player} when it is a guest's player; false leaves it to the caller. */
        boolean toPlayer(Object player, Object message);

        /** Sends {@code message} to each guest watching {@code entity}; false leaves it to the caller too. */
        boolean toWatchers(Object entity, Object message);

        /** Handles a guest's {@code message} read by the guest's {@code handler}; false when it is no guest's. */
        boolean received(Object message, Object handler);

        /** Whether the handler is a guest's connection on this host. */
        boolean guests(Object handler);
    }

    /** The running host's route; null while no host runs, when the libraries do as they always do. */
    public static volatile Route route;

    public static final String GLASS_HELPER = "net/glasslauncher/mods/networking/helpers/PacketHelperClientImpl";
    public static final String GLASS_PACKET = "net/glasslauncher/mods/networking/GlassPacket";
    static final String STATION_HELPER = "net/modificationstation/stationapi/impl/client/network/packet/PacketHelperClientImpl";
    static final String STATION_MESSAGE = "net/modificationstation/stationapi/api/network/packet/MessagePacket";
    private static final String SELF = "lazuria/multiplayer/modcode/ModMessages";
    private static final String TWO = "(Ljava/lang/Object;Ljava/lang/Object;)Z";

    private ModMessages() {
    }

    /** The rewritten head of a library's {@code sendTo(player, message)}: true when the host sent it. */
    public static boolean sendTo(Object player, Object message) {
        Route r = route;
        return r != null && modsOwn(message) && r.toPlayer(player, message);
    }

    /** The rewritten head of StationAPI's {@code sendToAllTracking(entity, message)}. */
    public static boolean sendToWatchers(Object entity, Object message) {
        Route r = route;
        return r != null && modsOwn(message) && r.toWatchers(entity, message);
    }

    /** The rewritten head of a message's {@code apply(handler)}: true when it was a guest's, handled. */
    public static boolean handled(Object message, Object handler) {
        Route r = route;
        if (r == null || handler == null || !r.guests(handler)) {
            return false;
        }
        // StationAPI's own are its server's to a client: one renumbers every block and item, one puts an entity in the
        // world (rule net.message-asks); and Glass Networking writes each kind it has no reader for into the log
        return !modsOwn(message) || !read(message) || r.received(message, handler);
    }

    /**
     * Whether the host carries {@code message}: a mod's own message (a Glass Networking packet, or StationAPI's
     * plain message outside StationAPI's own namespace). StationAPI's own messages (its menu opening, which on the
     * client side carries the inventory object and no window id) stay as single player has them: the host's menu
     * rules carry those menus.
     */
    static boolean modsOwn(Object message) {
        String type = message.getClass().getName().replace('.', '/');
        if (type.equals(GLASS_PACKET)) {
            return true;
        }
        if (!type.equals(STATION_MESSAGE)) {
            return false;
        }
        try {
            java.lang.reflect.Field id = message.getClass().getDeclaredField("identifier");
            id.setAccessible(true);
            return !String.valueOf(id.get(message)).startsWith("stationapi:");
        } catch (ReflectiveOperationException | RuntimeException unreadable) {
            return false;
        }
    }

    /** Whether a mod reads that kind of Glass Networking packet; any other message is asked of its library. */
    private static boolean read(Object message) {
        Class<?> type = message.getClass();
        if (!type.getName().replace('.', '/').equals(GLASS_PACKET)) {
            return true;
        }
        try {
            java.lang.reflect.Field readers = Class.forName(type.getName().replace("GlassPacket", "GlassNetworking"), true,
                    type.getClassLoader()).getDeclaredField("PACKET_HANDLERS");
            readers.setAccessible(true);
            return ((Map<?, ?>) readers.get(null)).containsKey(type.getMethod("getFullId").invoke(message));
        } catch (ReflectiveOperationException | RuntimeException unreadable) {
            return true;
        }
    }

    public static void register(AdapterContext context) {
        Mappings names = context.mappings();
        String apply = names.mapMethod("official", "ki", "a", "(Lti;)V");
        String applyDesc = "(L" + names.mapClass("official", "ti") + ";)V";
        Map<String, String[][]> guards = guards(apply, applyDesc);
        String read = names.mapMethod("official", "ki", "a", "(Ljava/io/DataInputStream;)V");
        MessageBounds.register(context, read);
        // the libraries are Fabric mods, which Knot defines: the REPLACE phase is the one that sees them
        context.transforms().register("mod-messages", ClassTransform.Phase.REPLACE, 0, ClassTransform.Scope.MOD,
                guards.keySet(), (type, bytes) -> {
                    byte[] out = guards.containsKey(type) ? rewrite(bytes, guards.get(type)) : null;
                    byte[] looked = out == null || !type.equals(GLASS_PACKET) && !type.equals(STATION_MESSAGE) ? null
                            : MessageBounds.bounded(type, out, read, context.diagnostics());
                    return looked == null ? out : looked;
                });
    }

    /** Per class, its methods {name, descriptor or null for any, the guard} that get a head guard. */
    public static Map<String, String[][]> guards(String apply, String applyDesc) {
        Map<String, String[][]> out = new HashMap<>();
        out.put(GLASS_HELPER, new String[][] {{"sendTo", null, "sendTo"}});
        out.put(STATION_HELPER, new String[][] {{"sendTo", null, "sendTo"}, {"sendToAllTracking", null, "sendToWatchers"}});
        out.put(GLASS_PACKET, new String[][] {{apply, applyDesc, "handled"}});
        out.put(STATION_MESSAGE, new String[][] {{apply, applyDesc, "handled"}});
        return out;
    }

    /**
     * Each named method of the class (two reference arguments, or the receiver and one, and no result) starts
     * {@code if (ModMessages.guard(a, b)) return;}: the method's own code runs when the guard says no.
     */
    public static byte[] rewrite(byte[] bytes, String[][] methods) {
        return rewrite(bytes, methods, SELF);
    }

    /** The same with the guards of another class. */
    static byte[] rewrite(byte[] bytes, String[][] methods, String guards) {
        ClassReader reader = new ClassReader(bytes);
        ClassWriter writer = new ClassWriter(reader, 0);
        boolean[] changed = {false};
        int version = reader.readShort(6);
        reader.accept(new ClassVisitor(Opcodes.ASM9, writer) {
            @Override
            public MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] exceptions) {
                MethodVisitor mv = super.visitMethod(access, name, desc, signature, exceptions);
                String guard = guard(methods, access, name, desc);
                if (guard == null) {
                    return mv;
                }
                changed[0] = true;
                boolean onSelf = desc.startsWith("(L") && desc.indexOf(';') == desc.length() - 3;
                return new MethodVisitor(Opcodes.ASM9, mv) {
                    @Override
                    public void visitCode() {
                        super.visitCode();
                        Label own = new Label();
                        super.visitVarInsn(Opcodes.ALOAD, onSelf ? 0 : 1);
                        super.visitVarInsn(Opcodes.ALOAD, onSelf ? 1 : 2);
                        super.visitMethodInsn(Opcodes.INVOKESTATIC, guards, guard, TWO, false);
                        super.visitJumpInsn(Opcodes.IFEQ, own);
                        super.visitInsn(Opcodes.RETURN);
                        super.visitLabel(own);
                        if (version >= Opcodes.V1_6) {
                            super.visitFrame(Opcodes.F_SAME, 0, null, 0, null);
                        }
                        super.visitInsn(Opcodes.NOP);
                    }

                    @Override
                    public void visitMaxs(int maxStack, int maxLocals) {
                        super.visitMaxs(Math.max(maxStack, 2), maxLocals);
                    }
                };
            }
        }, 0);
        return changed[0] ? writer.toByteArray() : null;
    }

    private static String guard(String[][] methods, int access, String name, String desc) {
        if ((access & (Opcodes.ACC_STATIC | Opcodes.ACC_ABSTRACT)) != 0 || !desc.endsWith(")V")) {
            return null;
        }
        for (String[] m : methods) {
            boolean shape = m[1] != null ? desc.equals(m[1]) : desc.matches("\\(L[^;]+;L[^;]+;\\)V");
            if (m[0].equals(name) && shape) {
                return m[2];
            }
        }
        return null;
    }
}
