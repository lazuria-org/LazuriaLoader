package lazuli.loader.adapter.stationapi.compat;

import java.util.ArrayList;
import java.util.List;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** A guest's world takes StationAPI's chunks once the guest took its host's StationAPI numbering. */
public final class GuestWorldTests {
    private static final String ASKS = "net/modificationstation/stationapi/api/network/ModdedPacketHandler";

    private GuestWorldTests() {
    }

    /** The connection that brought the numbering answers as StationAPI's own server; another one does not. */
    public static void testOnlyAJoinedHostsWorldIsStationApis() {
        Object host = new Object();
        GuestWorlds.joined(host);
        check(GuestWorlds.modded(false, host), "a joined host's world is the game's");
        check(!GuestWorlds.modded(false, new Object()), "another connection's world is StationAPI's");
        GuestWorlds.joined(null);
        check(!GuestWorlds.modded(false, host) && !GuestWorlds.modded(false, null), "a left host's world stayed StationAPI's");
        check(GuestWorlds.modded(true, null), "StationAPI's own answer was lost");
    }

    /** StationAPI's question, where it decides the chunk and the event widths, goes through the loader. */
    public static void testStationApisQuestionIsAnsweredForAJoinedHost() {
        MethodNode own = method("stationAPI$isModded", "()Z", new InsnNode(Opcodes.ICONST_0), new InsnNode(Opcodes.IRETURN));
        check(calls(GuestWorlds.world(node(GuestWorlds.WORLD, own)), "stationAPI$isModded").equals(java.util.Arrays.asList("modded")),
                "the world answers StationAPI's question alone");
        MethodNode event = method("constant$mask", "(I)I", new VarInsnNode(Opcodes.ALOAD, 0), new MethodInsnNode(
                Opcodes.INVOKEINTERFACE, ASKS, "isModded", "()Z", true), new InsnNode(Opcodes.IRETURN));
        check(calls(GuestWorlds.renderer(node(GuestWorlds.RENDERER, event)), "constant$mask").equals(java.util.Arrays.asList("isModded",
                "modded")), "a broken block's event keeps the game's widths");
    }

    /** A chunk packet goes to StationAPI's chunk, and a block written by its low byte takes the full id. */
    public static void testAChunkPacketFillsStationApisChunk() {
        MethodNode unpack = method("m_75107034", "([BIIIIIII)I", new InsnNode(Opcodes.ICONST_0), new InsnNode(Opcodes.IRETURN));
        check(calls(GuestWorlds.chunk(node(GuestWorlds.CHUNK, unpack)), "m_75107034").equals(java.util.Arrays.asList("unpack")),
                "a chunk packet does not reach StationAPI's chunk");
        check(GuestChunks.unpack(new Object(), new byte[0], 0, 0, 0, 16, 128, 16, 0) == -1, "a chunk of the game was read");
        MethodNode set = method("m_09335939", "(IIIII)Z", new InsnNode(Opcodes.ICONST_1), new InsnNode(Opcodes.IRETURN));
        check(calls(GuestWorlds.flattened(node(GuestWorlds.FLATTENED, set)), "m_09335939").equals(java.util.Arrays.asList("arriving")),
                "StationAPI's chunk writes a low byte alone");
    }

    private static MethodNode method(String name, String desc, AbstractInsnNode... code) {
        MethodNode method = new MethodNode(Opcodes.ACC_PUBLIC, name, desc, null, null);
        for (AbstractInsnNode insn : code) {
            method.instructions.add(insn);
        }
        return method;
    }

    private static byte[] node(String name, MethodNode method) {
        ClassNode node = new ClassNode();
        node.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC, name, null, "java/lang/Object", null);
        node.methods.add(method);
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        node.accept(writer);
        return writer.toByteArray();
    }

    private static List<String> calls(byte[] bytes, String name) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        List<String> out = new ArrayList<>();
        for (MethodNode method : node.methods) {
            for (AbstractInsnNode insn : method.instructions.toArray()) {
                if (method.name.equals(name) && insn instanceof MethodInsnNode) {
                    out.add(((MethodInsnNode) insn).name);
                }
            }
        }
        return out;
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
