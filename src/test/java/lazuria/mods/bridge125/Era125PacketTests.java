package lazuria.mods.bridge125;

import java.io.IOException;
import java.util.Arrays;
import java.util.Collections;
import java.util.SortedMap;
import java.util.TreeMap;
import lazuria.mods.bridge125.translate.ModTranslation;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/** Packets of a 1.2.5 mod's own classes on the bridge's channel ({@code api/ModPackets}), of a mod nobody has seen. */
public final class Era125PacketTests {
    private Era125PacketTests() {
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    public static void testAClosedConnectionLosesItsChannels() throws Exception {
        ClassLoader game = Bridge125Tests.client(new TreeMap<>());
        String api = "lazuria.mods.bridge125.api.";
        Class<?> manager = game.loadClass(api + "forge.MessageManager");
        Object messages = manager.getMethod("getInstance").invoke(null);
        Class<?> handler = game.loadClass(api + "forge.IConnectionHandler");
        Class<?> connection = handler.getDeclaredMethods()[0].getParameterTypes()[0];
        java.lang.reflect.Field unsafe = Class.forName("sun.misc.Unsafe").getDeclaredField("theUnsafe");
        unsafe.setAccessible(true);
        java.lang.reflect.Method bare = unsafe.getType().getMethod("allocateInstance", Class.class);
        Object left = bare.invoke(unsafe.get(null), connection);
        Object stays = bare.invoke(unsafe.get(null), connection);
        java.lang.reflect.Method register = manager.getMethod("registerChannel", connection,
                game.loadClass(api + "forge.IPacketHandler"), String.class);
        java.lang.reflect.Method open = manager.getMethod("getRegisteredChannels", connection);
        java.lang.reflect.Method leave = game.loadClass(api + "Channels").getMethod("disconnected",
                Object.class, Object.class, String.class);
        register.invoke(messages, left, null, "work");
        register.invoke(messages, stays, null, "work");
        leave.invoke(null, left, null, "quit");
        check(((String[]) open.invoke(messages, left)).length == 0, "a client that left");
        check(((String[]) open.invoke(messages, stays)).length == 1, "the other guest stays");

        Object fails = java.lang.reflect.Proxy.newProxyInstance(game, new Class<?>[] {handler},
                (proxy, method, args) -> { throw new IllegalStateException("failed to close"); });
        game.loadClass(api + "forge.MinecraftForge").getMethod("registerConnectionHandler", handler).invoke(null, fails);
        try {
            leave.invoke(null, stays, new Object(), "kick");
            check(false, "the handler ran");
        } catch (java.lang.reflect.InvocationTargetException failure) {
            check(failure.getCause() instanceof IllegalStateException, "the handler's failure reached the caller");
        }
        check(((String[]) open.invoke(messages, stays)).length == 0, "a failed handler cannot hold its guest");
    }

    private static void end(MethodVisitor m, int returnOp) {
        m.visitInsn(returnOp);
        m.visitMaxs(0, 0);
        m.visitEnd();
    }

    private static MethodVisitor code(ClassWriter cw, int access, String name, String desc) {
        MethodVisitor m = cw.visitMethod(access, name, desc, null, null);
        m.visitCode();
        return m;
    }

    private static ClassWriter writer(String name, String parent) {
        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        cw.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, name, null, parent, null);
        MethodVisitor init = code(cw, Opcodes.ACC_PUBLIC, "<init>", "()V");
        init.visitVarInsn(Opcodes.ALOAD, 0);
        init.visitMethodInsn(Opcodes.INVOKESPECIAL, parent, "<init>", "()V", false);
        end(init, Opcodes.RETURN);
        return cw;
    }

    /** A packet of one number: read, written, and noted in {@code heard} when it is handled. */
    private static byte[] packet(String name) {
        ClassWriter cw = writer(name, "abs");
        cw.visitField(Opcodes.ACC_PUBLIC, "number", "I", null, null).visitEnd();
        cw.visitField(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "heard", "I", null, null).visitEnd();
        MethodVisitor read = code(cw, Opcodes.ACC_PUBLIC, "a", "(Ljava/io/DataInputStream;)V");
        read.visitVarInsn(Opcodes.ALOAD, 0);
        read.visitVarInsn(Opcodes.ALOAD, 1);
        read.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/io/DataInputStream", "readInt", "()I", false);
        read.visitFieldInsn(Opcodes.PUTFIELD, name, "number", "I");
        end(read, Opcodes.RETURN);
        MethodVisitor write = code(cw, Opcodes.ACC_PUBLIC, "a", "(Ljava/io/DataOutputStream;)V");
        write.visitVarInsn(Opcodes.ALOAD, 1);
        write.visitVarInsn(Opcodes.ALOAD, 0);
        write.visitFieldInsn(Opcodes.GETFIELD, name, "number", "I");
        write.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/io/DataOutputStream", "writeInt", "(I)V", false);
        end(write, Opcodes.RETURN);
        MethodVisitor handle = code(cw, Opcodes.ACC_PUBLIC, "a", "(Loe;)V");
        handle.visitVarInsn(Opcodes.ALOAD, 0);
        handle.visitFieldInsn(Opcodes.GETFIELD, name, "number", "I");
        handle.visitFieldInsn(Opcodes.PUTSTATIC, name, "heard", "I");
        end(handle, Opcodes.RETURN);
        MethodVisitor size = code(cw, Opcodes.ACC_PUBLIC, "a", "()I");
        size.visitInsn(Opcodes.ICONST_4);
        end(size, Opcodes.IRETURN);
        cw.visitEnd();
        return cw.toByteArray();
    }

    /** As the bridge does once it read one: the packet's own class acts on it. */
    private static void handle(Object packet) throws Exception {
        for (java.lang.reflect.Method m : packet.getClass().getDeclaredMethods()) {
            if (m.getParameterTypes().length == 1 && m.getReturnType() == void.class
                    && !m.getParameterTypes()[0].getName().startsWith("java.")) {
                m.invoke(packet, new Object[] {null});
            }
        }
    }

    /**
     * Two mods' packets, each under its own number, go over the channel and are handled by their own class; a block
     * entity described by one is described on that channel; a packet no mod numbered is left alone.
     */
    public static void testEachModsPacketsCrossTheChannel() throws Exception {
        SortedMap<String, byte[]> classes = new TreeMap<>();
        for (String name : Arrays.asList("PingPacket", "OtherPacket", "PlainPacket")) {
            classes.put(name + ".class", packet(name));
        }
        ClassWriter tile = writer("TalkTile", "kw");
        MethodVisitor describe = code(tile, Opcodes.ACC_PUBLIC, "getDescriptionPacket", "()Labs;");
        describe.visitTypeInsn(Opcodes.NEW, "OtherPacket");
        describe.visitInsn(Opcodes.DUP);
        describe.visitMethodInsn(Opcodes.INVOKESPECIAL, "OtherPacket", "<init>", "()V", false);
        describe.visitInsn(Opcodes.DUP);
        describe.visitIntInsn(Opcodes.BIPUSH, 77);
        describe.visitFieldInsn(Opcodes.PUTFIELD, "OtherPacket", "number", "I");
        end(describe, Opcodes.ARETURN);
        tile.visitEnd();
        classes.put("TalkTile.class", tile.toByteArray());
        ModTranslation.Result result = ModTranslation.translate(classes, Collections.<String>emptyList(),
                Bridge125Tests.tiny(), "clientOfficial", Bridge125Tests.mappings("clientOfficial"),
                Bridge125Tests.game("clientOfficial")::get, Bridge125Tests.api("clientOfficial")::get);
        check(result.problems.isEmpty(), "the packets translate: " + result.problems);
        ClassLoader game = Bridge125Tests.client(result.entries);
        Class<?> packets = game.loadClass("lazuria.mods.bridge125.api.ModPackets");
        Class<?> channels = game.loadClass("lazuria.mods.bridge125.api.Channels");
        Class<?> ping = game.loadClass("PingPacket");
        Class<?> other = game.loadClass("OtherPacket");
        packets.getMethod("numbered", int.class, Class.class).invoke(null, 180, ping);
        packets.getMethod("numbered", int.class, Class.class).invoke(null, 181, other);
        Object plain = game.loadClass("PlainPacket").getConstructor().newInstance();
        check(Boolean.FALSE.equals(packets.getMethod("owns", Object.class).invoke(null, plain)),
                "a packet no mod numbered is Beta's to send");
        Object sent = ping.getConstructor().newInstance();
        ping.getField("number").setInt(sent, 5);
        java.lang.reflect.Method payload = packets.getDeclaredMethod("payload", Object.class);
        payload.setAccessible(true);
        Object[] carried = (Object[]) payload.invoke(null, sent);
        check(carried[0].equals("Lazuria125Packet") && ((byte[]) carried[1])[0] == (byte) 180, "its number leads");
        java.lang.reflect.Method read = packets.getDeclaredMethod("read", byte[].class);
        read.setAccessible(true);
        handle(read.invoke(null, carried[1]));
        check(ping.getField("heard").getInt(null) == 5 && other.getField("heard").getInt(null) == 0,
                "the first mod's packet is handled by its class alone");
        Object[] described = (Object[]) channels.getMethod("description", Object.class).invoke(null,
                game.loadClass("TalkTile").getConstructor().newInstance());
        check(described[0].equals("Lazuria125Packet"), "on the same channel: " + described[0]);
        handle(read.invoke(null, described[1]));
        check(other.getField("heard").getInt(null) == 77, "a block entity's own packet describes it to a guest");
        java.lang.reflect.Method received = packets.getMethod("received", byte[].class, String.class);
        check(Boolean.FALSE.equals(received.invoke(null, carried[1], "OtherPacket"))
                && ping.getField("heard").getInt(null) == 5, "a guest's packet of another class than it may send is left");
        try {
            read.invoke(null, (Object) new byte[] {1, 2});
            check(false, "a number no mod has is an error");
        } catch (java.lang.reflect.InvocationTargetException unknown) {
            check(unknown.getCause() instanceof IOException, "named as such: " + unknown.getCause());
        }
    }

    /** A guest's client that spoke as Forestry's server filled any chest it named: no reader of a mod's hears a guest. */
    public static void testAGuestIsNoModsServer() {
        java.util.List<String> lines = new java.util.ArrayList<>();
        GuestWords words = new GuestWords("", lines::add);
        check(!words.goesOn("FOR") && !words.goesOn("Railcraft") && !words.goesOn("Lazuria125Packet"), "a mod's reader");
        check(words.goesOn("Lazuria125Button") && words.goesOn("Lazuria125Use"), "the bridge's own say what they take");
        words.goesOn("FOR");
        check(lines.size() == 3 && lines.get(0).contains("FOR"), "each channel is named once: " + lines);
        for (int i = 0; i < 1000; i++) {
            words.goesOn("\n[host] made up " + i);
        }
        check(lines.size() == 32 && lines.stream().noneMatch(l -> l.contains("\n")), "made up ones end: " + lines.size());
        check(new GuestWords("Shop, Bank", lines::add).goesOn("Bank"), "one the owner opened");
    }

    /** A machine as IC2 makes one: it names what its players are told. */
    public static class Machine {
        public static int everybody = 1;
        public final int made = 2;
        public short facing;
        public boolean active;
        public String owner = "";
        public Object inside = "its own";

        public java.util.List<String> getNetworkedFields() {
            return Arrays.asList("facing", "made", "everybody", "inside");
        }
    }

    public static void testAHostSetsNoFieldButThoseNamed() throws Exception {
        Class<?> fields = Bridge125Tests.client(Collections.<String, byte[]>emptyMap()).loadClass(
                "lazuria.mods.bridge125.api.guests.NetworkFields");
        java.lang.reflect.Method named = fields.getDeclaredMethod("named", Object.class);
        java.lang.reflect.Method plain = fields.getDeclaredMethod("plain", java.lang.reflect.Field.class);
        named.setAccessible(true);
        plain.setAccessible(true);
        java.util.Set<?> names = (java.util.Set<?>) named.invoke(null, new Machine());
        check(names.contains("facing") && names.contains("active") && !names.contains("owner"), "what it names: " + names);
        java.util.List<String> set = new java.util.ArrayList<>();
        for (java.lang.reflect.Field field : Machine.class.getFields()) {
            if (names.contains(field.getName()) && Boolean.TRUE.equals(plain.invoke(null, field))) {
                set.add(field.getName());
            }
        }
        Collections.sort(set);
        check(set.equals(Arrays.asList("active", "facing")), "none that is everybody's, final or an object: " + set);
    }
}
