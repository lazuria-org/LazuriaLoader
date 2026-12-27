package lazuria.tests;

import static lazuria.tests.SameModTests.check;
import static lazuria.tests.SameModTests.pack;
import static lazuria.tests.SameModTests.prefer;
import static lazuria.tests.SameModTests.zip;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.zip.GZIPOutputStream;
import lazuria.launch.Resolve;

/** The world decides which copy of a mod runs when it holds content of exactly one (resolver/README.md, "The same mod"). */
public final class SameModWorldTests {
    private SameModWorldTests() {
    }

    /** A StationAPI world holding one copy's names settles it; a choice of the other copy is refused, with its fix. */
    public static void testAStationWorldSettlesTheCopyItHolds() throws Exception {
        Path game = pack();
        zip(game.resolve("mods/aether-stapi.jar"), "fabric.mod.json", "{\"id\":\"aether\",\"depends\":{\"stationapi\":\"*\"}}");
        zip(game.resolve("aether.zip"), "mod_Aether.class", "");
        Files.write(game.resolve("jarmods.list"), "ic2.zip\naether.zip\n".getBytes(StandardCharsets.UTF_8));
        Path world = Files.createDirectories(game.resolve("saves/world"));
        String name = "aether:holystone";
        level(world, ("\u0008\u0000\u0002idstationapi:x\u0000" + (char) name.length() + name).getBytes(
                StandardCharsets.ISO_8859_1));
        prefer(game, "ic2 = \"classic\"");
        String report = Resolve.plan(game, false).report("f");
        check(report.contains("conflict mods.same-mod aether: one mod in stationapi and classic: the stationapi copy runs"
                + " -> kept mods/aether-stapi.jar; not loaded: aether.zip (settled by the world saves/world)"), report);
        check(report.contains("settled mods.same-mod aether: the stationapi copy, settled by the world saves/world:"
                + " saves/world: stationapi (name aether:holystone)") && report.endsWith("0 unresolved\n"), report);
        prefer(game, "ic2 = \"classic\"\naether = \"classic\"");
        report = Resolve.plan(game, false).report("f");
        check(report.contains("refused mods.same-mod-world aether: saves/world holds aether's stationapi copy's content"
                + " (name aether:holystone), which [mods.prefer] aether = \"classic\" does not load; keep that copy with"
                + " [mods.prefer] aether = \"stationapi\""), report);
        check(report.contains("fix mods.same-mod-world aether: [mods.prefer] aether = \"stationapi\""), report);
    }

    /**
     * A world StationAPI did not save: a classic copy's number (its mod class's ID Resolver line) and an entity id only
     * its classes spell settle it; a number the record gave the 1.2.5 copy too is content of both, refused naming both.
     */
    public static void testAClassicWorldSettlesByNumbersAndIds() throws Exception {
        Path game = pack();
        zip(game.resolve("ic2.zip"), "mod_IC2.class", classWith("Macerator"));
        Files.createDirectories(game.resolve("config"));
        Files.write(game.resolve("config/IDResolverknownIDs.properties"), "ItemID.ic2.ItemIC2|mod_IC2|30000=30000\n"
                .getBytes(StandardCharsets.ISO_8859_1));
        Path world = Files.createDirectories(game.resolve("saves/world"));
        level(world, "\u0001\u0000\u0004Size\u0001".getBytes(StandardCharsets.ISO_8859_1));
        Files.createDirectories(world.resolve("players"));
        gzip(world.resolve("players/a.dat"), ("\u0002\u0000\u0002id" + (char) (30000 >> 8) + (char) (30000 & 255)
                + "\u0008\u0000\u0002id\u0000\u0009Macerator\u0002\u0000\u0002id" + (char) (30001 >> 8)
                + (char) (30001 & 255)).getBytes(StandardCharsets.ISO_8859_1));
        String report = Resolve.plan(game, false).report("f");
        check(report.contains("settled mods.same-mod ic2: the classic copy, settled by the world saves/world:"
                + " saves/world: classic (id Macerator, item 30000 (claimed))") && report.endsWith("0 unresolved\n"),
                report);
        Files.write(game.resolve("resolver-ids.txt"), "item 30001 bridge-1.2.5:mod_IC2\n".getBytes(StandardCharsets.UTF_8));
        report = Resolve.plan(game, false).report("f");
        check(report.contains("refused mods.same-mod-world ic2: the saved worlds hold content of bridge-1.2.5 and"
                + " classic copies of ic2, and only one can run: saves/world: bridge-1.2.5 (item 30001 (1.2.5 record));"
                + " saves/world: classic (id Macerator, item 30000 (claimed))"), report);
    }

    /** A number the record gave another 1.2.5 mod is no classic copy's, also after a start that stopped midway. */
    public static void testANumberOfAnother125ModIsNoEvidence() throws Exception {
        Path game = pack();
        Files.createDirectories(game.resolve("config"));
        Files.write(game.resolve("config/IDResolverknownIDs.properties"), "ItemID.ic2.ItemIC2|mod_IC2|30000=30000\n"
                .getBytes(StandardCharsets.ISO_8859_1));
        Path world = Files.createDirectories(game.resolve("saves/world"));
        level(world, "\u0001\u0000\u0004Size\u0001".getBytes(StandardCharsets.ISO_8859_1));
        Files.createDirectories(world.resolve("players"));
        gzip(world.resolve("players/a.dat"), ("\u0002\u0000\u0002id" + (char) (30000 >> 8) + (char) (30000 & 255))
                .getBytes(StandardCharsets.ISO_8859_1));
        prefer(game, "ic2 = \"1.2.5\"");
        check(Resolve.plan(game, false).report("f").contains("refused mods.same-mod-world ic2"), "no record: ic2's");
        for (String record : new String[] {"resolver-ids.txt", "resolver-ids.last.txt"}) {
            for (String kind : new String[] {"item", "block"}) { // a block in a chest is the item of its number
                Files.write(game.resolve(record), (kind + " 30000 bridge-1.2.5:mod_Railcraft\n").getBytes(StandardCharsets.UTF_8));
                String report = Resolve.plan(game, false).report("f");
                check(report.endsWith("0 unresolved\n"), record + ", " + kind + ": " + report);
                Files.delete(game.resolve(record));
            }
        }
    }

    /** A number another classic mod asks for too is no copy's evidence: ID Resolver gave it to one of them. */
    public static void testANumberSeveralModsAskForIsNoEvidence() throws Exception {
        Path game = pack();
        Files.createDirectories(game.resolve("config"));
        Path known = game.resolve("config/IDResolverknownIDs.properties");
        Files.write(known, "ItemID.ic2.ItemIC2|mod_IC2|30000=30000\n".getBytes(StandardCharsets.ISO_8859_1));
        Path world = Files.createDirectories(game.resolve("saves/world"));
        level(world, "\u0001\u0000\u0004Size\u0001".getBytes(StandardCharsets.ISO_8859_1));
        Files.createDirectories(world.resolve("players"));
        gzip(world.resolve("players/a.dat"), ("\u0002\u0000\u0002id" + (char) (30000 >> 8) + (char) (30000 & 255))
                .getBytes(StandardCharsets.ISO_8859_1));
        prefer(game, "ic2 = \"1.2.5\"");
        check(Resolve.plan(game, false).report("f").contains("refused mods.same-mod-world ic2"), "asked for by ic2 alone");
        Files.write(known, ("ItemID.ic2.ItemIC2|mod_IC2|30000=30000\nItemID.Glass|mod_Aether|29000=30000\n")
                .getBytes(StandardCharsets.ISO_8859_1));
        String report = Resolve.plan(game, false).report("f");
        check(!report.contains("refused mods.same-mod-world"), report);
    }

    /**
     * An id that a copy spells only as a name, or that another archive spells too, is no evidence of that copy: a
     * combined pack's world holds ids of many mods (MineColony's {@code Builder}, which StationAPI copies name as
     * an inner class and BuildCraft's spells as a literal).
     */
    public static void testAnIdOfAnotherModIsNoEvidence() throws Exception {
        Path game = pack();
        zip(game.resolve("ic2.zip"), "mod_IC2.class", classWith("Macerator"));
        Path world = Files.createDirectories(game.resolve("saves/world"));
        level(world, "\u0001\u0000\u0004Size\u0001".getBytes(StandardCharsets.ISO_8859_1));
        Files.createDirectories(world.resolve("players"));
        gzip(world.resolve("players/a.dat"), "\u0008\u0000\u0002id\u0000\u0009Macerator".getBytes(StandardCharsets.ISO_8859_1));
        zip(game.resolve("mods/machines.zip"), "mod_Machines.class", classWith("Macerator"));
        String report = Resolve.plan(game, false).report("f");
        check(!report.contains("id Macerator"), report);
        zip(game.resolve("mods/machines.zip"), "mod_Machines.class", classNaming("Macerator"));
        report = Resolve.plan(game, false).report("f");
        check(report.contains("saves/world: classic (id Macerator)"), report);
        zip(game.resolve("ic2.zip"), "mod_IC2.class", classNaming("Macerator"));
        report = Resolve.plan(game, false).report("f");
        check(!report.contains("id Macerator"), report);
    }

    /** The launch record settles a world saved after the launch that ran a copy; an older world it does not. */
    public static void testALaunchRecordSettlesTheWorldsSavedAfterIt() throws Exception {
        Path game = pack();
        Path world = Files.createDirectories(game.resolve("saves/world"));
        level(world, "\u0001\u0000\u0004Size\u0001".getBytes(StandardCharsets.ISO_8859_1));
        Files.write(game.resolve("resolver-same-mod.txt"), "launch 1000\nic2 bridge-1.2.5\n".getBytes(
                StandardCharsets.UTF_8));
        Files.setLastModifiedTime(world.resolve("level.dat"), FileTime.fromMillis(5000));
        String report = Resolve.plan(game, false).report("f");
        check(report.contains("the bridge-1.2.5 copy runs -> kept mods/ic2-125.zip; not loaded: ic2.zip (settled by the"
                + " world saves/world)") && report.contains("saved after the launch of 1970-01-01T00:00:01Z that ran"
                + " this copy (resolver-same-mod.txt)"), report);
        Files.setLastModifiedTime(world.resolve("level.dat"), FileTime.fromMillis(500));
        check(Resolve.plan(game, false).report("f").contains("refused mods.same-mod-unsettled ic2"), "an older world");
    }

    /** A joining client asks its host for its copies before launch, with the plan-query login, and keeps them. */
    public static void testAJoiningClientAsksItsHostBeforeLaunch() throws Exception {
        Path game = pack();
        Files.write(game.resolve("lazuria.toml"), "[host]\njoin = true\n".getBytes(StandardCharsets.UTF_8));
        try (java.net.ServerSocket server = new java.net.ServerSocket(0)) {
            Thread host = new Thread(() -> answer(server));
            host.start();
            String before = System.setProperty("lazuria.host.server", "127.0.0.1:" + server.getLocalPort());
            try {
                Resolve plan = Resolve.plan(game, false);
                check(plan.report("f").contains("settled mods.same-mod ic2: the bridge-1.2.5 copy, settled by the host")
                        && plan.report("f").endsWith("0 unresolved\n"), plan.report("f"));
            } finally {
                System.clearProperty("lazuria.host.server");
                if (before != null) {
                    System.setProperty("lazuria.host.server", before);
                }
            }
            host.join(5000);
        }
        check(new String(Files.readAllBytes(game.resolve("resolver-host-plan.txt")), StandardCharsets.UTF_8)
                .endsWith("ic2 bridge-1.2.5\n"), "the host's copies are not kept");
    }

    /** One plan query: the handshake back, the login's seed checked, the plan lines as the disconnect reason. */
    private static void answer(java.net.ServerSocket server) {
        try (java.net.Socket socket = server.accept()) {
            java.io.DataInputStream in = new java.io.DataInputStream(socket.getInputStream());
            java.io.DataOutputStream out = new java.io.DataOutputStream(socket.getOutputStream());
            check(in.readUnsignedByte() == 2, "handshake");
            in.skipBytes(in.readUnsignedShort() * 2);
            out.writeByte(2);
            out.writeShort(1);
            out.writeChars("-");
            check(in.readUnsignedByte() == 1 && in.readInt() == 14, "login");
            in.skipBytes(in.readUnsignedShort() * 2);
            long seed = in.readLong();
            check(lazuria.launch.LoginFeatures.asked(seed, lazuria.launch.LoginFeatures.PLAN_QUERY),
                    "the plan-query bit");
            String reason = "lazuria-plan\nplan conflict mods.same-mod ic2: one mod in bridge-1.2.5 and classic: the"
                    + " bridge-1.2.5 copy runs";
            out.writeByte(0xFF);
            out.writeShort(reason.length());
            out.writeChars(reason);
            out.flush();
        } catch (IOException error) {
            throw new IllegalStateException(error);
        }
    }

    /** A class file holding one string literal. */
    static byte[] classWith(String text) throws IOException {
        return pool(text, true);
    }

    /** A class file whose constant pool holds the text as a name only (an inner class's, a method's). */
    private static byte[] classNaming(String text) throws IOException {
        return pool(text, false);
    }

    private static byte[] pool(String text, boolean literal) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        java.io.DataOutputStream out = new java.io.DataOutputStream(bytes);
        out.writeInt(0xCAFEBABE);
        out.writeInt(50);
        out.writeShort(literal ? 3 : 2);
        out.writeByte(1);
        out.writeUTF(text);
        if (literal) {
            out.writeByte(8);
            out.writeShort(1);
        }
        return bytes.toByteArray();
    }

    static void level(Path world, byte[] nbt) throws IOException {
        gzip(world.resolve("level.dat"), nbt);
    }

    static void gzip(Path file, byte[] nbt) throws IOException {
        try (OutputStream out = new GZIPOutputStream(Files.newOutputStream(file))) {
            out.write(nbt);
        }
    }
}
