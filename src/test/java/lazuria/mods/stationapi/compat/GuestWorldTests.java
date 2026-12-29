package lazuria.mods.stationapi.compat;

import java.util.ArrayList;
import java.util.List;
import lazuria.mods.stationapi.compat.blocks.StationBlocks;
import lazuria.mods.stationapi.compat.guests.GuestChunks;
import lazuria.mods.stationapi.compat.guests.GuestWorlds;
import lazuria.mods.stationapi.compat.guests.StationSync;
import lazuria.mods.stationapi.compat.shape.ClassShape;
import lazuria.mods.stationapi.compat.start.MissingSounds;
import lazuria.mods.stationapi.compat.worlds.ClassicAnimals;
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

    /**
     * Release Tweaks asks for the server's mods at each right click on a block: StationAPI answered null for a host
     * that does not greet it and the guest's game ended there.
     */
    public static void testAJoinedHostsModsReadAsNone() throws java.io.IOException {
        Object host = new Object();
        check(GuestWorlds.hostMods(null, host) == null, "a server without StationAPI got a mod list");
        GuestWorlds.joined(host);
        check(java.util.Collections.emptyMap().equals(GuestWorlds.hostMods(null, host)), "a joined host's mods are null");
        java.util.Map<String, String> own = java.util.Collections.singletonMap("extra", "0.1.1");
        check(GuestWorlds.hostMods(own, host) == own, "a greeting server's mods were lost");
        GuestWorlds.joined(null);
        try (java.util.zip.ZipFile game = new java.util.zip.ZipFile(lazuria.tests.RunTests.inputs[1]);
                java.io.InputStream client = game.getInputStream(game.getEntry("net/minecraft/unmapped/C_88014908.class"))) {
            check(new ClassReader(client).getSuperName().equals(GuestWorlds.PACKETS), "not the client handler's parent");
        }
        MethodNode asked = method("getMods", "()Ljava/util/Map;", new InsnNode(Opcodes.ACONST_NULL), new InsnNode(Opcodes.ARETURN));
        check(calls(GuestWorlds.handler(node(GuestWorlds.PACKETS, asked)), "getMods").equals(java.util.Arrays.asList("hostMods")),
                "StationAPI answers alone");
    }

    /** A classic mod's trunk that opens at a click, and one that leaves it to the animal. */
    public static class Trunk {
        public boolean m_18370723(Object player) {
            return true;
        }
    }

    public static class RoomyTrunk extends Trunk {
    }

    public static class Calf {
    }

    /** Better Than Modern's feeding took each click on an animal and Thaumcraft's trunk never opened. */
    public static void testAClassicAnimalAnswersAPlayersClick() {
        StationBlocks.classic(new java.util.HashSet<>(java.util.Arrays.asList(Trunk.class.getName(),
                RoomyTrunk.class.getName(), Calf.class.getName())));
        check(!ClassicAnimals.fed(new RoomyTrunk(), true), "the trunk's own answer was not asked");
        check(ClassicAnimals.fed(new Calf(), true), "an animal with no answer of its own is fed");
        check(ClassicAnimals.fed(new Object(), true) && !ClassicAnimals.fed(new Object(), false), "the game's are fed");
        StationBlocks.classic(java.util.Collections.emptySet());
        MethodNode click = method("redirect$zen000$redirectInteract", "(Ljava/lang/Object;)Z",
                new VarInsnNode(Opcodes.ALOAD, 1),
                new org.objectweb.asm.tree.TypeInsnNode(Opcodes.INSTANCEOF, "net/minecraft/unmapped/C_28253310"),
                new InsnNode(Opcodes.POP), new VarInsnNode(Opcodes.ALOAD, 1), new InsnNode(Opcodes.ACONST_NULL),
                new MethodInsnNode(Opcodes.INVOKEINTERFACE, "me/meta4245/betterthanmodern/IBreeding", "btm$interact",
                        "(Lnet/minecraft/unmapped/C_40996800;)Z", true), new InsnNode(Opcodes.IRETURN));
        check(calls(ClassicAnimals.click(node(ClassicAnimals.PLAYER, click)), click.name).equals(
                java.util.Arrays.asList("fed", "btm$interact")), "the feeding asks no one");
    }

    /** A guest without one of its host's mods waited at "Downloading terrain" for good; the screen names the mod. */
    public static void testARefusedGuestIsToldTheModsItLacks() {
        java.util.Set<String> own = new java.util.HashSet<>(java.util.Arrays.asList("station r:blocks a:stone 1", "block 4 Wall"));
        String host = "block 4 Wall\nblock 5 Plank\nstation r:blocks a:stone 9\nstation r:blocks planks:red 7\n"
                + "station r:items planks:blue 8\nstation r:items camp:fire 9\n";
        check(StationSync.mods(own, host).equals("camp, planks"), "not the mods the guest lacks: " + StationSync.mods(own, host));
        check(StationSync.mods(own, "station r:blocks a:stone 9\n").isEmpty(), "another number is no missing mod");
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

    public static void testBranchesAfterTheGameShapeHasBeenRestored() {
        for (int version : new int[] {Opcodes.V1_5, Opcodes.V1_8}) {
            ClassNode game = new ClassNode();
            game.version = version;
            ClassNode copy = new ClassNode();
            copy.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC, GuestWorlds.CHUNK, null, "java/lang/Object", null);
            copy.methods.add(method("m_75107034", "([BIIIIIII)I", new InsnNode(Opcodes.ICONST_0),
                    new InsnNode(Opcodes.IRETURN)));
            copy.methods.add(method("m_12345678", "(Ljava/lang/String;Ljava/io/File;)V", new InsnNode(Opcodes.RETURN)));
            ClassShape.reshape(copy, game);
            ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
            copy.accept(writer);
            ClassNode out = new ClassNode();
            new ClassReader(MissingSounds.patch(GuestWorlds.chunk(writer.toByteArray()))).accept(out, 0);
            for (MethodNode m : out.methods) {
                int frames = 0;
                int calls = 0;
                for (AbstractInsnNode i : m.instructions) {
                    frames += i.getType() == AbstractInsnNode.FRAME ? 1 : 0;
                    calls += i instanceof MethodInsnNode ? 1 : 0;
                }
                check(calls == 1 && frames == (version == Opcodes.V1_5 ? 0 : 1), "frames for " + version);
            }
        }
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

    /** A host's states are redrawn as one box, and its numbers fill a list: neither is as long as the host says. */
    public static void testAHostsStatesAndNumbersAreOfASize() throws Exception {
        byte[] far = lazuria.mods.stationapi.compat.guests.GuestStates.encode(java.util.Arrays.asList(new int[] {17, 60, 33, 300, 1},
                new int[] {31, 61, 47, 300, 2}, new int[] {1 << 27, 60, 1 << 27, 300, 1}));
        java.util.List<int[]> read = lazuria.mods.stationapi.compat.guests.GuestStates.ofOneChunk(
                lazuria.mods.stationapi.compat.guests.GuestStates.decode(new java.io.DataInputStream(
                        new java.io.ByteArrayInputStream(far))));
        if (read.size() != 2 || read.get(1)[0] != 31) {
            throw new AssertionError("the states of one chunk: " + read.size());
        }
        String[] lines = {"0", "4095", "1048576", "1048577", "2147483647", "-7", "99999999999", "x"};
        int[] numbers = {0, 4095, 1048576, -1, -1, -1, -1, -1};
        for (int n = 0; n < lines.length; n++) {
            if (lazuria.mods.stationapi.compat.guests.StationSync.number("stationapi:blocks", lines[n]) != numbers[n]) {
                throw new AssertionError("the number " + lines[n]);
            }
        }
        if (lazuria.mods.stationapi.compat.guests.StationSync.number("stationapi:stats", "17039374") != 17039374
                || lazuria.mods.stationapi.compat.guests.StationSync.number("stationapi:stats", "2147483647") != -1) {
            throw new AssertionError("a statistic's number, as the game gives it");
        }
    }
}
