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
        try {
            read.invoke(null, (Object) new byte[] {1, 2});
            check(false, "a number no mod has is an error");
        } catch (java.lang.reflect.InvocationTargetException unknown) {
            check(unknown.getCause() instanceof IOException, "named as such: " + unknown.getCause());
        }
    }
}
