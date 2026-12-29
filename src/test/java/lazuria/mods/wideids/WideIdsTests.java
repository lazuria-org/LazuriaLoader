package lazuria.mods.wideids;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.InputStream;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.Collections;
import java.util.Map;
import java.util.zip.InflaterInputStream;
import java.util.zip.ZipFile;
import lazuria.core.archive.Jars;
import lazuria.core.mapping.RuntimeMappings;
import lazuria.hooks.b173.Access;
import lazuria.api.Diagnostics;
import lazuria.tests.RunTests;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;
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
                Files.createTempDirectory("lazuria-wide"));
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

    /** A game class with its tables wide, for the tests of what uses them. */
    public static byte[] widened(byte[] game) {
        return WideTransforms.widen(game);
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

    public static void testABrokenBlocksNumberKeepsAWideId() {
        for (int[] block : new int[][] {{1, 0}, {35, 14}, {255, 15}, {256, 3}, {4095, 15}, {31995, 9}}) {
            int number = WideNumbers.broken(block[0], block[1]);
            check(WideNumbers.brokenBlock(number) == block[0] && WideNumbers.brokenMetadata(number) == block[1],
                    block[0] + ":" + block[1] + " reads back");
        }
        check(WideNumbers.broken(35, 14) == 35 + 14 * 256, "a game block keeps the game's number");
        check(WideNumbers.onMap(3) == 3, "a map counts a game block as itself");
    }

    public static void testTheClientCountsAndShowsWideIds() throws Exception {
        Map<String, byte[]> jar = Jars.read(Paths.get(RunTests.inputs[1])); // the client in intermediary names
        byte[] fire = WideTransforms.widen(jar.get(Access.fire_flammable_ref[0] + ".class"));
        check(tables(fire, 256) == 0 && tables(fire, WideStorage.CAPACITY) == 2, "fire's two tables are wide");
        rewritten(NumberTransforms.breaks(jar.get(Access.mining_finish_ref[0] + ".class")), 1);
        rewritten(NumberTransforms.broken(jar.get(Access.world_renderer_textures_ref[0] + ".class")), 3);
        rewritten(NumberTransforms.map(jar.get(Access.map_update_ref[0] + ".class")), 1);
        int[] calls = {4, 2, 2, 1, 1};
        for (int i = 0; i < calls.length; i++) { // drawn as a block, or burnt as one
            rewritten(NumberTransforms.items(jar.get(WideIdsAdapter.ITEMS_AS_BLOCKS.get(i) + ".class")), calls[i]);
        }
    }

    /** A pack whose own classes keep 16 bits of id in a break event: its sender and its reader speak the loader's form. */
    public static void testAPacksOwnWideBreakEventReadsBack() throws Exception {
        Map<String, byte[]> jar = Jars.read(Paths.get(RunTests.inputs[1]));
        rewritten(NumberTransforms.breaks(packs(jar.get(Access.mining_finish_ref[0] + ".class"), false)), 1);
        byte[] shown = NumberTransforms.broken(packs(jar.get(Access.world_renderer_textures_ref[0] + ".class"), true));
        rewritten(shown, 3);
        called(shown, "PackEffects", 0);
    }

    /** The class as such a pack has it: 65536 for 256, 65535 for the id's 255, a shift of 16, a call on the number. */
    private static byte[] packs(byte[] game, boolean reader) {
        ClassNode node = new ClassNode();
        new ClassReader(game).accept(node, 0);
        for (MethodNode method : node.methods) {
            boolean called = !reader || !method.desc.endsWith(";IIIII)V");
            for (AbstractInsnNode insn : called && reader ? new AbstractInsnNode[0] : method.instructions.toArray()) {
                int value = insn instanceof IntInsnNode
                        ? ((IntInsnNode) insn).operand : -1;
                boolean high = insn.getPrevious() != null && insn.getPrevious().getOpcode() == Opcodes.ISHR;
                if (value == 256 && !reader || value == 255 && reader && !high) {
                    if (!called) { // before the first read of the number: number = own(null, number)
                        int number = ((VarInsnNode) insn.getPrevious()).var;
                        InsnList own = new InsnList();
                        own.add(new InsnNode(Opcodes.ACONST_NULL));
                        own.add(new VarInsnNode(Opcodes.ILOAD, number));
                        own.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "PackEffects", "own",
                                "(Ljava/lang/Object;I)I", false));
                        own.add(new VarInsnNode(Opcodes.ISTORE, number));
                        method.instructions.insertBefore(insn.getPrevious(), own);
                        called = true;
                    }
                    method.instructions.set(insn, new LdcInsnNode(value == 256 ? 65536 : 65535));
                } else if (value == 8 && reader && insn.getNext().getOpcode() == Opcodes.ISHR) {
                    ((IntInsnNode) insn).operand = 16;
                }
            }
        }
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        node.accept(writer);
        return writer.toByteArray();
    }

    /** Rule {@code wide-ids.raw-reads}: a machine whose low byte is a leaves block's is not ticked as leaves. */
    public static void testTheGamesOwnReadsOfAChunkTakeTheHighByte() throws Exception {
        Map<String, byte[]> jar = Jars.read(Paths.get(RunTests.inputs[1]));
        int[] reads = {4, 1}; // by owner's name: the chunk, the world
        int i = 0;
        for (Map.Entry<String, String[][]> owner : WideIdsAdapter.RAW_READS.entrySet()) {
            java.util.Set<String> methods = new java.util.HashSet<>();
            for (String[] method : owner.getValue()) {
                methods.add(method[0] + method[1]);
            }
            byte[] out = NumberTransforms.reads(jar.get(owner.getKey() + ".class"), Access.chunk_blocks_ref[0],
                    Access.chunk_blocks_ref[1], methods);
            called(out, WideTransforms.STORAGE, reads[i++]);
        }
        byte[] low = new byte[4];
        low[2] = (byte) 248;
        check(WideStorage.at(low, 2, new Object()) == 248, "a chunk with no high bytes reads as the game does");
    }

    private static void rewritten(byte[] out, int calls) throws Exception {
        called(out, "lazuria/mods/wideids/WideNumbers", calls);
    }

    private static void called(byte[] out, String owner, int calls) throws Exception {
        ClassNode node = new ClassNode();
        new ClassReader(out).accept(node, 0);
        int found = 0;
        for (MethodNode method : node.methods) {
            for (AbstractInsnNode insn : method.instructions) {
                found += insn instanceof MethodInsnNode && ((MethodInsnNode) insn)
                        .owner.equals(owner) ? 1 : 0;
            }
            new Analyzer<BasicValue>(new BasicVerifier()).analyze(node.name, method);
        }
        check(found == calls, node.name + " calls " + owner + " " + found + " times, not " + calls);
    }

    public static void testChunkKeepsTheGameNamesAndVerifies() throws Exception {
        RuntimeMappings m = serverOfficial();
        String chunk = m.mapClass("intermediary", Access.chunk_get_ref[0]);
        String[] get = runtime(m, Access.chunk_get_ref);
        String[] table = {m.mapClass("intermediary", Access.block_table_ref[0]), m.mapField("intermediary",
            Access.block_table_ref[0], Access.block_table_ref[1], Access.block_table_ref[2]),
            m.mapDescriptor("intermediary", Access.block_table_ref[2])};
        String[] light = {runtime(m, Access.chunk_get_metadata_ref)[0], runtime(m, Access.chunk_get_metadata_ref)[1],
            runtime(m, Access.chunk_light_ref)[0], runtime(m, Access.chunk_light_ref)[1], m.mapClass("intermediary", Access.light_type_default_ref[0]), m.mapField("intermediary",
            Access.light_type_default_ref[0], Access.light_type_default_ref[1], Access.light_type_default_ref[2])};
        byte[] out = WideTransforms.chunk(serverJar().get(chunk + ".class"), get, runtime(m, Access.chunk_set_ref),
                runtime(m, Access.chunk_set_plain_ref), runtime(m, Access.chunk_fill_ref), light, table);
        ClassNode node = new ClassNode();
        new ClassReader(out).accept(node, 0);
        check(node.interfaces.contains(WideTransforms.CHUNK_API), "implements WideChunk");
        int found = 0;
        for (MethodNode method : node.methods) {
            found += Arrays.asList("lazuria$low", "lazuria$set", "lazuria$setPlain", "lazuria$fill").contains(method.name) ? 1 : 0;
            found += method.name.equals(get[0]) && method.desc.equals(get[1]) ? 1 : 0;
            boolean getter = method.name.equals("lazuria$low") || method.name.equals(get[0]) && method.desc.equals(get[1]);
            boolean meta = method.name.equals(light[0]) && method.desc.equals(light[1]);
            boolean lights = method.name.equals(light[2]) && method.desc.equals(light[3]);
            if (getter || meta || lights) {
                AbstractInsnNode first = method.instructions.getFirst();
                while (first.getOpcode() < 0) {
                    first = first.getNext();
                }
                check(first.getOpcode() == Opcodes.ILOAD && ((VarInsnNode) first).var == (lights ? 3 : 2)
                        && first.getNext().getOpcode() == Opcodes.IFLT, method.name + " guards a height outside");
            }
            new Analyzer<BasicValue>(new BasicVerifier()).analyze(node.name, method);
        }
        check(found == 5, "renamed methods and the new getter: " + found);
        check(WideTransforms.chunk(out, get, runtime(m, Access.chunk_set_ref), runtime(m, Access.chunk_set_plain_ref),
                runtime(m, Access.chunk_fill_ref), light, table) == null, "applies once");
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

    /** Entries written by the server read back through {@code wide-ids.format}, and the format's bytes through the client. */
    @SuppressWarnings("unchecked")
    public static void testWideIdsMatchTheirFormat() throws Exception {
        lazuria.tests.Formats.Format f = lazuria.tests.Formats.parse(
                lazuria.tests.Formats.DIR.resolve("wide-ids.format"));
        lazuria.tests.Formats.Message m = f.message("entries");
        java.util.Map<String, Object> values = lazuria.tests.Formats.sample(m, i -> null);
        java.util.List<int[]> entries = new java.util.ArrayList<>();
        for (Object o : (java.util.List<Object>) values.get("each")) {
            java.util.Map<String, Object> e = (java.util.Map<String, Object>) o;
            entries.add(new int[] {(Integer) e.get("x"), (Integer) e.get("y"), (Integer) e.get("z"), (Integer) e.get("id"),
                (Integer) e.get("metadata")});
        }
        try (DataInputStream in = lazuria.core.net.SideFrame.inflate(WideWire.encode(m.kind, entries))) {
            check(in.readByte() == m.kind, "entries kind");
            check(lazuria.tests.Formats.same(values, lazuria.tests.Formats.decode(m, in, i -> null)),
                    "the encoder writes the format");
            lazuria.tests.Formats.drained(in, "wide-ids entries");
        }
        byte[] payload = lazuria.core.net.SideFrame.deflate(m.kind,
                out -> lazuria.tests.Formats.encode(m, values, out, i -> null));
        java.util.List<int[]> read = WideWire.decode(payload);
        check(read.size() == entries.size(), "the decoder reads every entry");
        for (int i = 0; i < read.size(); i++) {
            check(Arrays.equals(read.get(i), entries.get(i)), "entry " + i);
        }
        lazuria.tests.Formats.Message hello = f.message("hello");
        check(hello.kind == 0 && WideWire.decode(WideWire.encode(0, Collections.<int[]>emptyList())) == null,
                "a hello decodes as the hello");
    }

    /**
     * The guest crash on the Beekeeping comb presser (870): the host's echo of a clicked block carries
     * the low byte 102, which no block has, and the setter called its add callback. The entry that came
     * ahead of the packet now gives the setter the full id.
     */
    public static void testABlockPacketsLowByteTakesItsWaitingFullId() throws Exception {
        hello();
        WideWire.handle(null, WideWire.encode(1, Arrays.asList(new int[] {144, 64, -91, 870, 2})));
        check(WideWire.waiting(), "entries wait for their packet");
        check(WideWire.arrived(144, 64, -91, 102) == 870, "the entry there gives the full id");
        check(WideWire.arrived(144, 64, -91, 101) == 101, "another low byte: not that entry's block");
        WideWire.applyPending(null);
        check(!WideWire.waiting() && WideWire.arrived(144, 64, -91, 102) == 102, "its packet handled, it is gone");
    }

    public static void testAnEntryForAnotherBlockLeavesTheLowByteAlone() throws Exception {
        hello();
        WideWire.handle(null, WideWire.encode(1, Arrays.asList(new int[] {1, 2, 3, 870, 0})));
        check(WideWire.arrived(1, 2, 4, 102) == 102, "another position");
        check(WideWire.arrived(1, 2, 3, 76) == 76 && WideWire.waiting(), "another low byte: a newer block there");
        hello();
        check(!WideWire.waiting() && WideWire.arrived(1, 2, 3, 102) == 102, "a new connection drops old entries");
    }

    /**
     * (on a mixed host, Slime Biome's ooze coating as block 1024, which a guest kept after the host removed
     * it): an id whose low byte is 0 reads as air in the low byte a packet carries, so an entry kept past
     * its own packet would answer a later removal there (block 0, no entry) with the old block.
     */
    public static void testAnEntryAnswersOnlyThePacketItCameAheadOf() throws Exception {
        hello();
        WideWire.handle(null, WideWire.encode(1, Arrays.asList(new int[] {-11, 64, 2, 1024, 0})));
        check(WideWire.arrived(-11, 64, 2, 0) == 1024, "the placement's own packet takes 1024");
        WideWire.applyPending(null);
        check(WideWire.arrived(-11, 64, 2, 0) == 0, "the removal after it stays air");
        WideWire.handle(null, WideWire.encode(1, Arrays.asList(new int[] {-11, 64, 2, 1024, 0})));
        WideWire.handle(null, WideWire.encode(1, Arrays.asList(new int[] {-10, 64, 2, 1090, 0})));
        check(WideWire.arrived(-11, 64, 2, 0) == 0 && WideWire.arrived(-10, 64, 2, 66) == 1090,
                "a newer packet's entries replace the older packet's");
    }

    /** A chunk as a jar-mod that widened ids itself leaves it: its own high bytes beside the game's arrays. */
    @SuppressWarnings("unused")
    static final class ModChunk {
        byte[] b = new byte[WideStorage.VOLUME];
        byte[] h = new byte[256];
        byte[] skyLight = new byte[WideStorage.VOLUME];
        byte[] upperBlocks = new byte[WideStorage.VOLUME];

        boolean set(int x, int y, int z, int id, int metadata) {
            throw new AssertionError("the setter runs block callbacks inside a chunk packet");
        }
    }

    /** The loader's own chunk: the game's low bytes, and the high bytes beside them. */
    static final class OwnChunk implements WideChunk {
        final byte[] low = new byte[32768];
        byte[] high;

        @Override
        public byte[] lazuria$wide() {
            return high;
        }

        @Override
        public void lazuria$wide(byte[] bytes) {
            high = bytes;
        }

        @Override
        public int lazuria$low(int x, int y, int z) {
            return low[WideStorage.index(x, y, z)] & 0xff;
        }

        @Override
        public boolean lazuria$set(int x, int y, int z, int id, int metadata) {
            throw new AssertionError("a chunk packet writes its bytes alone");
        }

        @Override
        public boolean lazuria$setPlain(int x, int y, int z, int id) {
            throw new AssertionError("a chunk packet writes its bytes alone");
        }

        @Override
        public void lazuria$fill() {
        }
    }

    /**
     * A chunk packet leaves the low bytes 254 and 255 of the wide blocks 4094 and 4095, which have no block of their
     * own: a guest is shown air there, and each still waits for its full id, which it then shows. A cell whose low byte
     * is another's, or whose wide block already stands, waits for nothing.
     */
    public static void testAWideBlockWhoseLowByteHasNoBlockIsLaidAfterItsChunk() {
        Object[] blocks = new Object[4096];
        blocks[1] = blocks[4094] = blocks[4095] = "a block";
        boolean own = WideStorage.own;
        WideStorage.own = true;
        try {
            for (int id : new int[] {4094, 4095}) {
                OwnChunk chunk = new OwnChunk();
                int[] entry = {-63, 100, 1, id, 0};
                int at = WideStorage.index(entry[0] & 15, entry[1], entry[2] & 15);
                chunk.low[at] = (byte) id;
                int shown = WideStorage.get(chunk, entry[0] & 15, entry[1], entry[2] & 15, id & 255, blocks);
                check(shown == 0 && WideWire.waits(chunk, entry, shown), id + " waits, shown as " + shown);
                chunk.high = new byte[32768];
                chunk.high[at] = (byte) (id >> 8);
                shown = WideStorage.get(chunk, entry[0] & 15, entry[1], entry[2] & 15, id & 255, blocks);
                check(shown == id && !WideWire.waits(chunk, entry, shown), id + " stands, shown as " + shown);
                chunk.high = null;
                chunk.low[at] = 1;
                shown = WideStorage.get(chunk, entry[0] & 15, entry[1], entry[2] & 15, 1, blocks);
                check(shown == 1 && !WideWire.waits(chunk, entry, shown), "another block there waits for nothing");
                Object sections = WideWire.keeper(chunk, null); // StationAPI's chunk has no array of low bytes
                check(WideWire.waits(sections, entry, id & 255) && !WideWire.waits(sections, entry, id)
                        && !WideWire.waits(sections, entry, 1), "there what the game's getter shows decides");
            }
        } finally {
            WideStorage.own = own;
        }
    }

    /**
     * A guest's crash: after a chunk packet, a stale jar-mod high byte was cleared through the
     * game's setter, whose add callback read an unloaded neighbour. The clear is raw now, in the jar-mod's
     * own array (picked by the byte it holds, not the decoy beside it), and the low byte stays.
     */
    public static void testAStaleForeignHighByteClearsRawWithNoCallbacks() {
        ModChunk chunk = new ModChunk();
        int index = WideStorage.index(3, 64, 9);
        chunk.b[index] = 4;
        chunk.upperBlocks[index] = 3;
        chunk.skyLight[index] = 15;
        check(ForeignHigh.clear(chunk, chunk.b, index, 3 << 8 | 4) == 3, "the high byte it held");
        check(chunk.upperBlocks[index] == 0 && chunk.b[index] == 4 && chunk.skyLight[index] == 15,
                "only the high byte changes");
        int other = WideStorage.index(0, 1, 0);
        chunk.b[other] = 1;
        chunk.upperBlocks[other] = 2;
        check(ForeignHigh.clear(chunk, chunk.b, other, 2 << 8 | 1) == 2 && chunk.upperBlocks[other] == 0,
                "the array found stays found");
        check(ForeignHigh.clear(chunk, chunk.b, other, 5 << 8 | 1) == -1, "a high byte no array holds: nothing written");
        ForeignHigh.restore(chunk, index, 3);
        check(chunk.upperBlocks[index] == 3, "restore puts the byte back");
    }

    private static void hello() {
        WideWire.diagnostics = (Diagnostics) Proxy.newProxyInstance(WideIdsTests.class.getClassLoader(),
                new Class<?>[] {Diagnostics.class}, (proxy, method, args) -> null);
        WideWire.handle(null, WideWire.encode(0, Collections.<int[]>emptyList()));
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
