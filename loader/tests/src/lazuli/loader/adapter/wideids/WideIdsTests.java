package lazuli.loader.adapter.wideids;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.Map;
import java.util.zip.InflaterInputStream;
import java.util.zip.ZipFile;
import lazuli.loader.core.archive.Jars;
import lazuli.loader.core.mapping.RuntimeMappings;
import lazuli.loader.hooks.b173.Access;
import lazuli.loader.tests.RunTests;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.analysis.Analyzer;
import org.objectweb.asm.tree.analysis.BasicValue;
import org.objectweb.asm.tree.analysis.BasicVerifier;

/** Wide block ids on the official server JAR, in official names: tables, chunk methods, the packet, the payload. */
public final class WideIdsTests {
    private WideIdsTests() {
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    private static RuntimeMappings serverOfficial() throws Exception {
        RuntimeMappings mappings = new RuntimeMappings("serverOfficial", "serverOfficial", n -> null,
                Files.createTempDirectory("lazuli-wide"));
        try (ZipFile calamus = new ZipFile(RunTests.inputs[4]);
                InputStream tiny = calamus.getInputStream(calamus.getEntry("mappings/mappings.tiny"))) {
            mappings.addTiny(tiny, "intermediary", "serverOfficial");
        }
        return mappings;
    }

    private static Map<String, byte[]> serverJar() throws Exception {
        return Jars.read(Paths.get(RunTests.inputs[5]));
    }

    private static String[] runtime(RuntimeMappings m, String[] ref) {
        return new String[] {m.mapMethod("intermediary", ref[0], ref[1], ref[2]), m.mapDescriptor("intermediary", ref[2])};
    }

    public static void testWidensTheBlockAndStatTables() throws Exception {
        RuntimeMappings m = serverOfficial();
        Map<String, byte[]> jar = serverJar();
        for (String[] ref : new String[][] {Access.block_table_ref, Access.stats_blocks_mined_ref}) {
            String owner = m.mapClass("intermediary", ref[0]);
            byte[] widened = WideTransforms.widen(jar.get(owner + ".class"));
            check(widened != null, owner + " has 256-entry tables");
            check(tables(widened, 256) == 0 && tables(widened, WideStorage.CAPACITY) > 0, owner + " is widened");
            check(WideTransforms.widen(widened) == null, "a wide table is left alone");
        }
    }

    public static void testChunkKeepsTheGameNamesAndVerifies() throws Exception {
        RuntimeMappings m = serverOfficial();
        String chunk = m.mapClass("intermediary", Access.chunk_get_ref[0]);
        String[] get = runtime(m, Access.chunk_get_ref);
        String[] table = {m.mapClass("intermediary", Access.block_table_ref[0]), m.mapField("intermediary",
            Access.block_table_ref[0], Access.block_table_ref[1], Access.block_table_ref[2]),
            m.mapDescriptor("intermediary", Access.block_table_ref[2])};
        byte[] out = WideTransforms.chunk(serverJar().get(chunk + ".class"), get, runtime(m, Access.chunk_set_ref),
                runtime(m, Access.chunk_set_plain_ref), runtime(m, Access.chunk_fill_ref), table);
        ClassNode node = new ClassNode();
        new ClassReader(out).accept(node, 0);
        check(node.interfaces.contains(WideTransforms.CHUNK_API), "implements WideChunk");
        int found = 0;
        for (MethodNode method : node.methods) {
            found += Arrays.asList("lazuli$low", "lazuli$set", "lazuli$setPlain", "lazuli$fill").contains(method.name) ? 1 : 0;
            found += method.name.equals(get[0]) && method.desc.equals(get[1]) ? 1 : 0;
            new Analyzer<BasicValue>(new BasicVerifier()).analyze(node.name, method);
        }
        check(found == 5, "renamed methods and the new getter: " + found);
        check(WideTransforms.chunk(out, get, runtime(m, Access.chunk_set_ref), runtime(m, Access.chunk_set_plain_ref),
                runtime(m, Access.chunk_fill_ref), table) == null, "applies once");
    }

    public static void testPacketClassSubclassesTheGamePacket() throws Exception {
        RuntimeMappings m = serverOfficial();
        byte[] bytes = WideTransforms.packet(m.mapClass("intermediary", Access.packet_read_ref[0]),
                runtime(m, Access.packet_read_ref), runtime(m, Access.packet_write_ref),
                runtime(m, Access.packet_handle_ref), runtime(m, Access.packet_size_ref));
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        check(node.superName.equals(m.mapClass("intermediary", Access.packet_read_ref[0])), "extends the game packet");
        check(node.methods.size() == 6, "init, create, read, write, handle, size");
        for (MethodNode method : node.methods) {
            new Analyzer<BasicValue>(new BasicVerifier()).analyze(node.name, method);
        }
    }

    public static void testPayloadCarriesEveryEntry() throws Exception {
        byte[] payload = WideWire.encode(1, Arrays.asList(new int[] {-5, 64, 300000, 31968, 7}, new int[] {1, 127, 2, 300, 0}));
        try (DataInputStream in = new DataInputStream(new InflaterInputStream(new ByteArrayInputStream(payload)))) {
            check(in.readByte() == 1 && in.readInt() == 2, "kind and count");
            check(in.readInt() == -5 && in.readUnsignedByte() == 64 && in.readInt() == 300000
                    && in.readUnsignedShort() == 31968 && in.readUnsignedByte() == 7, "first entry");
            check(in.readInt() == 1 && in.readUnsignedByte() == 127 && in.readInt() == 2
                    && in.readUnsignedShort() == 300 && in.readUnsignedByte() == 0, "second entry");
        }
    }

    private static int tables(byte[] bytes, int size) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        int count = 0;
        for (MethodNode method : node.methods) {
            for (AbstractInsnNode insn = method.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                AbstractInsnNode next = insn.getNext();
                boolean array = next != null && (next.getOpcode() == Opcodes.NEWARRAY || next.getOpcode() == Opcodes.ANEWARRAY);
                count += insn.getOpcode() == Opcodes.SIPUSH && ((IntInsnNode) insn).operand == size && array ? 1 : 0;
            }
        }
        return count;
    }
}
