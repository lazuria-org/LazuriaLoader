package lazuria.multiplayer;

import lazuria.multiplayer.rules.GuestLines;
import lazuria.multiplayer.rules.LoginWait;
import lazuria.multiplayer.rules.MoveChecks;
import lazuria.multiplayer.rules.PlainText;
import lazuria.multiplayer.rules.RconLogin;
import lazuria.multiplayer.rules.TickShare;
import lazuria.multiplayer.rules.UseRange;

/** What a host takes from a guest whose client does not tell the truth, without a game. */
public final class GuestLimitTests {
    private GuestLimitTests() {
    }

    private static void check(boolean ok, String what) {
        if (!ok) {
            throw new AssertionError(what);
        }
    }

    /** The game takes whole turns off a look one by one: a look no turn can be taken off held the host's tick for good. */
    public static void testALookIsOneWholeTurnsCanBeTakenOff() {
        check(MoveChecks.looked(-725.5f) == -725.5f && MoveChecks.looked(36000.0f) == 36000.0f,
                "a player that turned round and round keeps its look to the bit");
        for (float wide : new float[] {1.0e30f, -1.0e30f, Float.MAX_VALUE, Float.NaN, Float.POSITIVE_INFINITY,
            Float.NEGATIVE_INFINITY}) {
            float look = MoveChecks.looked(wide);
            check(Math.abs(look) < 360.0f && look - 360.0f != look, "a look of " + wide + " is taken as " + look);
        }
    }

    public static void testARidersPushIsNoFurtherThanAMove() {
        check(MoveChecks.pushed(0.12) == 0.12 && MoveChecks.pushed(-9.5) == -9.5, "a rider steers as before");
        check(MoveChecks.pushed(1.0e300) == 0.0 && MoveChecks.pushed(Double.NaN) == 0.0
                && MoveChecks.pushed(Double.NEGATIVE_INFINITY) == 0.0, "a push no player has moves no vehicle");
    }

    public static void testChatAndSignsTakeTheFontsLettersAlone() {
        String font = " !?ABCabc\u00c7";
        check(PlainText.inFont("cab \u00c7!", font), "the font's own letters");
        for (String bad : new String[] {"a\u00a7cb", "a\nb", "a\u001b[2J", "a\u009b2J", "a\u4e00"}) {
            check(!PlainText.inFont(bad, font), "not the font's: " + PlainText.logged(bad));
        }
        check(!PlainText.inFont("a\u009b2J", "") && PlainText.inFont("abc", ""), "with no font to ask");
        String[] kept = PlainText.signLines(new String[] {"abc", "\u00a7cab", "", "a\nb"}, font);
        check(java.util.Arrays.equals(kept, new String[] {"abc", "!?", "", "!?"}), "a sign: " + String.join("|", kept));
        LoginWait wait = new LoginWait("/127.0.0.1:50123");
        wait.named("a\n[host] op eve");
        check(wait.id().equals("a?[host] op eve [/127.0.0.1:50123]"), "one line of the log: " + wait.id());
        check(PlainText.logged(new String(new char[60000]).replace('\0', 'x')).length() == 203, "and no page of it");
    }

    public static void testOneGuestsNonsenseLeavesTheOthersMessages() {
        java.util.List<String> lines = new java.util.ArrayList<>();
        lazuria.multiplayer.modcode.ModFaults faults = new lazuria.multiplayer.modcode.ModFaults(lines::add);
        int[] heard = {0};
        for (int i = 0; i < 50; i++) {
            faults.message("the payload handlers of channel ic2", () -> {
                throw new IllegalStateException("nonsense");
            });
            faults.message("the payload handlers of channel ic2", () -> heard[0]++);
        }
        check(heard[0] == 50, "another's messages on the channel are read: " + heard[0]);
        check(lines.size() == 1, "one cause, one line: " + lines);
    }

    public static void testAGuestWritesNoLogOfItsOwn() {
        GuestLines lines = new GuestLines();
        java.util.List<String> log = new java.util.ArrayList<>();
        for (int tick = 0; tick < 1200; tick++) {
            for (int i = 0; i < 100; i++) {
                String line = lines.next("eve", "eve clicked", tick);
                if (line != null) {
                    log.add(line);
                }
            }
        }
        check(log.size() == 20 && log.get(19).contains("left out"), "twenty lines in a minute: " + log.size());
        check("bob clicked".equals(lines.next("bob", "bob clicked", 1200)), "and again in the next");
    }

    public static void testAReaderRestsWhileTooMuchWaits() throws Exception {
        java.util.concurrent.atomic.AtomicInteger waits = new java.util.concurrent.atomic.AtomicInteger(HeldSocket.PACKETS);
        java.util.concurrent.atomic.AtomicInteger read = new java.util.concurrent.atomic.AtomicInteger();
        try (java.net.ServerSocket server = HeldSocket.server()) {
            server.bind(new java.net.InetSocketAddress(java.net.InetAddress.getLoopbackAddress(), 0));
            try (java.net.Socket client = new java.net.Socket(server.getInetAddress(), server.getLocalPort())) {
                java.net.Socket socket = server.accept();
                client.getOutputStream().write(new byte[] {1, 2, 3});
                java.io.InputStream in = socket.getInputStream();
                HeldSocket.markBuilt(socket, waits::get);
                Thread reader = new Thread(() -> {
                    try {
                        while (in.read() >= 0) {
                            read.incrementAndGet();
                        }
                    } catch (java.io.IOException closed) {
                        read.addAndGet(100);
                    }
                });
                reader.start();
                Thread.sleep(200);
                check(read.get() == 0, "it reads with a full queue: " + read.get());
                waits.set(0);
                for (int i = 0; i < 500 && read.get() < 3; i++) {
                    Thread.sleep(10);
                }
                check(read.get() == 3, "nothing is lost once the tick caught up: " + read.get());
                waits.set(HeldSocket.PACKETS);
                socket.close();
                reader.join(5000);
                check(!reader.isAlive(), "a closed connection's reader ends, whatever waits");
            }
        }
    }

    public static void testAGuestsFrameIsSmall() throws Exception {
        byte[] noise = new byte[Short.MAX_VALUE];
        new java.util.Random(1).nextBytes(noise);
        int whole = HostWire.payload("SixteenLetters16", noise).length;
        check(whole <= HeldSocket.FRAME, "the largest payload fits: " + whole);
        java.io.DataInputStream in = new java.io.DataInputStream(new java.io.ByteArrayInputStream(new byte[] {0, 31, -1, -1}));
        try {
            lazuria.core.net.SideFrame.readBytes(in, "frame", HeldSocket.FRAME);
            check(false, "a frame of 2 MiB from a guest");
        } catch (java.io.IOException refused) {
            check(!(refused instanceof java.io.EOFException), "refused by its length, before room is made for it");
        }
    }

    private static byte[] saved(int... bytes) {
        byte[] out = new byte[bytes.length];
        for (int i = 0; i < bytes.length; i++) {
            out[i] = (byte) bytes[i];
        }
        java.io.DataInputStream in = new java.io.DataInputStream(new java.io.ByteArrayInputStream(out));
        try {
            java.io.DataInputStream copy = lazuria.multiplayer.modcode.MessageBounds.saved(in);
            byte[] read = new byte[copy.available()];
            copy.readFully(read);
            return read;
        } catch (java.io.IOException error) {
            throw new AssertionError(error);
        }
    }

    private static boolean refused(Runnable read) {
        try {
            read.run();
            return false;
        } catch (IllegalStateException ends) {
            return true; // the connection's reader ends it
        }
    }

    public static void testAModMessageMakesNoRoomForWhatItOnlyNames() {
        int[] whole = {3, 0, 1, 'n', 0, 0, 0, 5, 9, 0, 1, 'l', 1, 0, 0, 0, 2, 7, 8, 10, 0, 1, 'c', 8, 0, 1, 's', 0, 1, 'x', 0,
            7, 0, 1, 'b', 0, 0, 0, 1, 4, 9, 0, 1, 'e', 0, 0, 0, 0, 0, 0};
        byte[] read = saved(whole);
        check(read.length == whole.length && read[7] == 5 && read[whole.length - 2] == 0, "save data goes on as it came");
        check(refused(() -> saved(9, 0, 1, 'l', 0, 127, -1, -1, -1, 0)), "a list of nothing without an end");
        check(refused(() -> saved(7, 0, 1, 'b', 127, -1, -1, -1)), "an array of two thousand million bytes");
        int[] deep = new int[4 * 100];
        for (int i = 0; i < deep.length; i += 4) {
            deep[i] = 10;
            deep[i + 2] = 1;
            deep[i + 3] = 'c';
        }
        check(refused(() -> saved(deep)), "save data in save data");
        check(lazuria.multiplayer.modcode.MessageBounds.length(4096) == 4096, "an array a message holds");
        check(refused(() -> lazuria.multiplayer.modcode.MessageBounds.length(Integer.MAX_VALUE))
                && refused(() -> lazuria.multiplayer.modcode.MessageBounds.length(-1)), "one it only names");
    }

    public static void testTheLongestWaitingLoginsGo() {
        java.util.List<Integer> waiting = new java.util.ArrayList<>();
        for (int i = 0; i < 32; i++) {
            waiting.add(i);
        }
        check(LoginWait.tooMany(waiting).isEmpty(), "a crowd of players at once comes in");
        waiting.add(32);
        waiting.add(33);
        check(LoginWait.tooMany(waiting).equals(java.util.Arrays.asList(0, 1)), "past it the oldest go, not the newest");
    }

    public static void testAMenuIsUsedFromNearItsBlock() {
        check(UseRange.usable(0.5, 64.0, 0.5, 0, 65, 7) && UseRange.usable(8.4, 64.5, 0.5, 0, 64, 0), "a use within 8 blocks");
        check(!UseRange.usable(8.5, 64.5, 0.5, 0, 64, 0) && !UseRange.usable(1000.0, 64.0, 0.5, 0, 64, 0), "one past them");
        check(!UseRange.usable(Double.NaN, 64.0, 0.5, 0, 64, 0), "a place that is no number is near nothing");
        check(UseRange.screen(427, 240) && UseRange.screen(3840, 2160), "a client's window");
        check(!UseRange.screen(0, 240) && !UseRange.screen(427, -1) && !UseRange.screen(427, Integer.MAX_VALUE), "none");
    }

    public static void testTheRemoteConsoleIsNotGuessedFast() {
        check(RconLogin.admitted("secret", "secret") && !RconLogin.admitted("secre", "secret") && !RconLogin.admitted("", ""),
                "the password alone opens it, and no password opens nothing");
        RconLogin login = new RconLogin();
        int in = 0;
        while (in < 100 && login.enters()) {
            in++;
        }
        check(in == 8, "so many at a time: " + in);
        login.leaves();
        check(login.enters() && !login.enters(), "a place given back is one");
    }

    /** A Fabric mod's archive says so, and its packets answer both sides; a Beta mod's has a build for each. */
    public static void testAModOfOneBuildIsKnownByItsArchive() throws Exception {
        for (boolean one : new boolean[] {true, false}) {
            java.nio.file.Path archive = java.nio.file.Files.createTempFile("mod", ".jar");
            org.objectweb.asm.ClassWriter w = new org.objectweb.asm.ClassWriter(0);
            w.visit(org.objectweb.asm.Opcodes.V1_5, 1, "TalkPacket", null, "java/lang/Object", null);
            w.visitEnd();
            try (java.util.zip.ZipOutputStream out = new java.util.zip.ZipOutputStream(
                    java.nio.file.Files.newOutputStream(archive))) {
                out.putNextEntry(new java.util.zip.ZipEntry("TalkPacket.class"));
                out.write(w.toByteArray());
                if (one) {
                    out.putNextEntry(new java.util.zip.ZipEntry("fabric.mod.json"));
                }
            }
            try (java.net.URLClassLoader mods = new java.net.URLClassLoader(new java.net.URL[] {archive.toUri().toURL()},
                    null)) {
                check(lazuria.multiplayer.modcode.ModBuilds.one(mods.loadClass("TalkPacket")) == one, "one build: " + one);
            } finally {
                java.nio.file.Files.delete(archive);
            }
        }
        check(!lazuria.multiplayer.modcode.ModBuilds.one(String.class), "a class of no archive says nothing");
    }

    public static void testAScreenIsDrawnForSoManyInputsATick() {
        TickShare share = new TickShare();
        int drawn = 0;
        for (int i = 0; i < 100; i++) {
            drawn += share.one(7) ? 1 : 0;
        }
        check(drawn == 20, "of a hundred inputs in a tick: " + drawn);
        check(share.one(8), "and the next tick's again");
    }

    public static void testAnOwnerIsToldThatNamesAreNotChecked() {
        java.util.List<String> none = lazuria.multiplayer.rules.NameCheck.unchecked(0);
        check(none.size() == 2 && none.get(0).equals("**** SERVER IS RUNNING IN OFFLINE/INSECURE MODE!")
                && none.get(1).equals("The server will make no attempt to authenticate usernames. Beware."), "" + none);
        java.util.List<String> two = lazuria.multiplayer.rules.NameCheck.unchecked(2);
        check(two.size() == 3 && two.get(2).contains("(2 now)"), "what an operator's name gives away: " + two);
    }

    /** StationAPI's own messages renumber every block of a client's game: from a guest they reach no reader on a host. */
    public static void testAGuestSpeaksNotAsStationApisServer() throws Exception {
        String type = "net/modificationstation/stationapi/api/network/packet/MessagePacket";
        org.objectweb.asm.ClassWriter w = new org.objectweb.asm.ClassWriter(org.objectweb.asm.ClassWriter.COMPUTE_MAXS);
        w.visit(org.objectweb.asm.Opcodes.V1_8, 1, type, null, "java/lang/Object", null);
        w.visitField(1, "identifier", "Ljava/lang/String;", null, null).visitEnd();
        org.objectweb.asm.MethodVisitor init = w.visitMethod(1, "<init>", "()V", null, null);
        init.visitCode();
        init.visitVarInsn(org.objectweb.asm.Opcodes.ALOAD, 0);
        init.visitMethodInsn(org.objectweb.asm.Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        init.visitInsn(org.objectweb.asm.Opcodes.RETURN);
        init.visitMaxs(0, 0);
        init.visitEnd();
        w.visitEnd();
        Object message = new ClassLoader(null) {
            Class<?> made() {
                return defineClass(type.replace('/', '.'), w.toByteArray(), 0, w.toByteArray().length);
            }
        }.made().getConstructor().newInstance();
        java.util.List<Object> acted = new java.util.ArrayList<>();
        lazuria.multiplayer.modcode.ModMessages.route = new lazuria.multiplayer.modcode.ModMessages.Route() {
            @Override
            public boolean toPlayer(Object player, Object sent) {
                return false;
            }

            @Override
            public boolean toWatchers(Object entity, Object sent) {
                return false;
            }

            @Override
            public boolean guests(Object handler) {
                return "guest".equals(handler);
            }

            @Override
            public boolean received(Object sent, Object handler) {
                return acted.add(sent);
            }
        };
        try {
            java.lang.reflect.Field name = message.getClass().getField("identifier");
            name.set(message, "stationapi:server_registry_sync");
            check(lazuria.multiplayer.modcode.ModMessages.handled(message, "guest") && acted.isEmpty(), "left, and done with");
            check(!lazuria.multiplayer.modcode.ModMessages.handled(message, "a joined client"), "a server's is the library's");
            name.set(message, "flags:paint");
            check(lazuria.multiplayer.modcode.ModMessages.handled(message, "guest") && acted.size() == 1, "a mod's acts");
        } finally {
            lazuria.multiplayer.modcode.ModMessages.route = null;
        }
    }

    /** A reader of a stack's save data, as StationAPI's click has it, gets it looked at first; an array its length. */
    public static void testAStacksSaveDataIsLookedAtFirst() throws Exception {
        java.io.DataInput whole = lazuria.multiplayer.modcode.MessageBounds.headed(new java.io.DataInputStream(
                new java.io.ByteArrayInputStream(new byte[] {10, 0, 0, 1, 0, 1, 'n', 7, 0})));
        byte[] read = new byte[9];
        whole.readFully(read);
        check(read[0] == 10 && read[7] == 7 && read[8] == 0, "a stack's data goes on as it came");
        check(refused(() -> lazuria.multiplayer.modcode.MessageBounds.headed(new java.io.DataInputStream(
                new java.io.ByteArrayInputStream(new byte[] {10, 0, 0, 9, 0, 1, 'l', 0, 127, -1, -1, -1, 0})))),
                "a list of nothing in a stack");
    }

    public static void testAModsPacketAsksTheHostFirst() throws Exception {
        for (int version : new int[] {org.objectweb.asm.Opcodes.V1_5, org.objectweb.asm.Opcodes.V1_8}) {
            org.objectweb.asm.ClassWriter w = new org.objectweb.asm.ClassWriter(org.objectweb.asm.ClassWriter.COMPUTE_MAXS);
            w.visit(version, 1, "TalkPacket", null, "java/util/ArrayList", null);
            org.objectweb.asm.MethodVisitor init = w.visitMethod(1, "<init>", "()V", null, null);
            init.visitCode();
            init.visitVarInsn(org.objectweb.asm.Opcodes.ALOAD, 0);
            init.visitMethodInsn(org.objectweb.asm.Opcodes.INVOKESPECIAL, "java/util/ArrayList", "<init>", "()V", false);
            init.visitInsn(org.objectweb.asm.Opcodes.RETURN);
            init.visitMaxs(0, 0);
            init.visitEnd();
            org.objectweb.asm.MethodVisitor handle = w.visitMethod(1, "handle", "(Ljava/lang/String;)V", null, null);
            handle.visitCode();
            handle.visitVarInsn(org.objectweb.asm.Opcodes.ALOAD, 0);
            handle.visitVarInsn(org.objectweb.asm.Opcodes.ALOAD, 1);
            handle.visitMethodInsn(org.objectweb.asm.Opcodes.INVOKEVIRTUAL, "java/util/ArrayList", "add",
                    "(Ljava/lang/Object;)Z", false);
            handle.visitInsn(org.objectweb.asm.Opcodes.POP);
            handle.visitInsn(org.objectweb.asm.Opcodes.RETURN);
            handle.visitMaxs(0, 0);
            handle.visitEnd();
            w.visitEnd();
            byte[] asking = lazuria.multiplayer.modcode.ModPacketsProbe.asking(w.toByteArray());
            Class<?> type = new ClassLoader(GuestLimitTests.class.getClassLoader()) {
                Class<?> made() {
                    return defineClass("TalkPacket", asking, 0, asking.length);
                }
            }.made();
            java.util.List<?> packet = (java.util.List<?>) type.getConstructor().newInstance();
            java.lang.reflect.Method handled = type.getMethod("handle", String.class);
            handled.invoke(packet, "no host");
            try {
                lazuria.multiplayer.modcode.ModPackets.host = (each, handler) -> handler.equals("a guest");
                handled.invoke(packet, "a guest");
                handled.invoke(packet, "a server");
            } finally {
                lazuria.multiplayer.modcode.ModPackets.host = null;
            }
            check(packet.equals(java.util.Arrays.asList("no host", "a server")), "a guest's is left alone: " + packet);
        }
    }
}
