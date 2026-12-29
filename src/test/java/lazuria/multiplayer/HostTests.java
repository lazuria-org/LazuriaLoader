package lazuria.multiplayer;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import lazuria.multiplayer.console.LineEditor;
import lazuria.multiplayer.modcode.ModFaults;
import lazuria.multiplayer.modcode.ModLocalPlayer;
import lazuria.multiplayer.modcode.ModMessages;
import lazuria.multiplayer.modcode.ModPlayerY;
import lazuria.multiplayer.modcode.NetworkWorldTest;
import lazuria.multiplayer.modcode.PlayerOwnFiles;
import lazuria.multiplayer.modcode.PlayerTicks;
import lazuria.multiplayer.modcode.RandomTickEdge;
import lazuria.multiplayer.modcode.UnchangedSave;
import lazuria.multiplayer.rules.ChunkPacing;
import lazuria.multiplayer.rules.ClickRange;
import lazuria.multiplayer.rules.SlotsInFlight;
import lazuria.multiplayer.rules.DeathFaults;
import lazuria.multiplayer.rules.KeptBlockEntity;
import lazuria.multiplayer.rules.HeldKeys;
import lazuria.multiplayer.rules.HeldLines;
import lazuria.multiplayer.rules.ScreenActs;
import lazuria.multiplayer.rules.ListSnapshot;
import lazuria.multiplayer.rules.LoginWait;
import lazuria.multiplayer.rules.LoginWorld;
import lazuria.multiplayer.rules.MoveChecks;
import lazuria.multiplayer.rules.MovedFields;
import lazuria.multiplayer.rules.NameCheck;
import lazuria.multiplayer.rules.OwnDeath;
import lazuria.multiplayer.rules.OwnLoads;
import lazuria.multiplayer.rules.RemadePart;
import lazuria.multiplayer.rules.Placement;
import lazuria.multiplayer.rules.PlayerHealth;
import lazuria.multiplayer.rules.QuitLine;
import lazuria.multiplayer.rules.SaveTurns;
import lazuria.multiplayer.rules.SendQueues;
import lazuria.multiplayer.rules.SpawnProtection;
import lazuria.multiplayer.rules.TimeSync;
import lazuria.multiplayer.rules.WholeFile;

/** The host's chunk pacing, placement confirmation and console line editing, without a game. */
public final class HostTests {
    private HostTests() {
    }

    /** A connection whose chunk queue holds {@code waiting} packets. */
    private static final class FakeLink implements ChunkPacing.Link {
        int waiting;

        @Override
        public int waiting() {
            return waiting;
        }
    }

    /**
     * A BuildCraft engine whose save code threw on every sync failed the hosting tick for every guest
     * (progression bots, round 7). Its save is isolated now: it alone is left out, logged once, tried again
     * after the back-off; another block entity in the same tick still syncs.
     */
    public static void testAThrowingBlockEntitySaveFailsOnlyItsOwnCall() {
        List<String> lines = new ArrayList<>();
        ModFaults faults = new ModFaults(lines::add);
        int[] calls = {0};
        java.util.function.Supplier<byte[]> engine = () -> {
            calls[0]++;
            throw new NullPointerException("engine");
        };
        for (long tick = 0; tick < ModFaults.BACKOFF; tick++) {
            check(faults.call("engine at 1 64 1", "the engine's save", tick, engine) == null, "a failing save gives nothing");
            check(faults.call("chest at 2 64 1", "the chest's save", tick, () -> new byte[] {1}) != null,
                    "another block entity syncs in the same tick");
        }
        check(calls[0] == 2, "tried at the next tick, then once within the back-off: " + calls[0]);
        check(lines.size() == 1 && lines.get(0).contains("the engine's save"), "logged once: " + lines);
        faults.call("engine at 1 64 1", "the engine's save", ModFaults.BACKOFF + 1, engine);
        check(calls[0] == 3 && lines.size() == 1, "tried again after the back-off, not logged again");
        check(faults.call("engine at 1 64 1", "the engine's save", 2 * ModFaults.BACKOFF + 2, () -> new byte[] {2}) != null,
                "a save that works again syncs again");
    }

    /**
     * BuildCraft's steam and combustion engine menus never opened on a mixed guest: the host saved a placed
     * engine in the tick it was placed, before its first tick made its engine; the save threw and waited the whole
     * back-off, so the guest's engine had no kind when the guest clicked it. A first failure is tried at the next
     * tick, unlogged.
     */
    public static void testASaveBeforeTheFirstTickIsTriedAtTheNextTick() {
        List<String> lines = new ArrayList<>();
        ModFaults faults = new ModFaults(lines::add);
        boolean[] ticked = {false};
        java.util.function.Supplier<byte[]> engine = () -> {
            if (!ticked[0]) {
                throw new NullPointerException("engine");
            }
            return new byte[] {3};
        };
        check(faults.call("engine", "the engine's save", 10, engine) == null, "placed and saved before its first tick");
        check(faults.retriesNext("engine", 10), "tried again at the next tick");
        ticked[0] = true;
        check(faults.call("engine", "the engine's save", 11, engine) != null, "after its first tick it saves");
        check(lines.isEmpty(), "not a fault worth a line: " + lines);
    }

    /**
     * Entity Culling's CullThread read a block while the tick loaded a guest's square: the one static loading
     * flag let it through, and chunks loaded off the game thread. The host's loads are per thread now: another
     * thread reading during a load still gets the empty chunk.
     */
    public static void testAnotherThreadsReadDuringTheHostsLoadDoesNotLoad() throws InterruptedException {
        OwnLoads loads = new OwnLoads();
        loads.begin(42L);
        boolean[] seen = new boolean[2];
        Thread cull = new Thread(() -> {
            seen[0] = loads.loading();
            seen[1] = loads.loadingChunk(42L);
        }, "CullThread");
        cull.start();
        cull.join();
        check(loads.loading() && loads.loadingChunk(42L), "the loading thread loads its chunk");
        check(!seen[0] && !seen[1], "another thread does not load during the host's load");
        loads.beginKeeping();
        check(loads.loadingChunk(42L), "a trip inside a load keeps its chunk");
        loads.end();
        loads.end();
        check(!loads.loading() && !loads.loadingChunk(42L), "after the load nothing loads");
        loads.beginKeeping();
        check(loads.loading() && !loads.loadingChunk(OwnLoads.NONE), "a trip loads, for no square");
        loads.end();
    }

    /** A mod entity whose save code reads its fuse from the tag it writes, as Thaumcraft's singularity does. */
    static final class Singularity {
        int fuse = 60;
        double motionX = -0.75;

        boolean save(java.util.Map<String, Integer> tag) {
            fuse = tag.getOrDefault("Fuse", 0);
            return true;
        }
    }

    /**
     * Thaumcraft's singularity burst at the guest that threw it: the host saved it for the guest's spawn data and
     * its swapped save read a fuse of 0 from the empty tag. The host's save leaves the entity's fields as they were.
     */
    public static void testTheHostsSaveForASpawnLeavesTheEntityAsItWas() {
        Singularity s = new Singularity();
        boolean saved = UnchangedSave.call(s, c -> c == Singularity.class, () -> s.save(new java.util.HashMap<>()));
        check(saved, "the save's own result");
        check(s.fuse == 60 && s.motionX == -0.75, "the fuse is as before the save: " + s.fuse);
    }

    /** Thaumcraft's flames burn what they touch from their own tick; a spark that only drifts shows and no more. */
    public static void testAnEffectThatTouchesEntitiesActs() throws Exception {
        String[] kinds = {"(LEntity;LBox;)Ljava/util/List;", "(IIII)Z", "(III)Z", "(LEntity;)Z"};
        for (int i = 0; i < kinds.length; i++) {
            org.objectweb.asm.ClassWriter w = new org.objectweb.asm.ClassWriter(0);
            w.visit(org.objectweb.asm.Opcodes.V1_6, org.objectweb.asm.Opcodes.ACC_PUBLIC, "Effect" + i, null,
                    "java/lang/Object", null);
            org.objectweb.asm.MethodVisitor tick = w.visitMethod(org.objectweb.asm.Opcodes.ACC_PUBLIC, "tick", "()V", null, null);
            tick.visitCode();
            tick.visitMethodInsn(org.objectweb.asm.Opcodes.INVOKEVIRTUAL, "World", "asked", kinds[i], false);
            tick.visitMaxs(0, 0);
            tick.visitEnd();
            w.visitEnd();
            byte[] code = w.toByteArray();
            Class<?> effect = new ClassLoader(HostTests.class.getClassLoader()) {
                @Override
                public java.io.InputStream getResourceAsStream(String name) {
                    return new java.io.ByteArrayInputStream(code);
                }

                Class<?> made() {
                    org.objectweb.asm.ClassWriter empty = new org.objectweb.asm.ClassWriter(0);
                    empty.visit(org.objectweb.asm.Opcodes.V1_6, org.objectweb.asm.Opcodes.ACC_PUBLIC, "Effect", null,
                            "java/lang/Object", null);
                    empty.visitEnd();
                    return defineClass("Effect", empty.toByteArray(), 0, empty.toByteArray().length);
                }
            }.made();
            check(lazuria.multiplayer.modcode.EffectSurvey.acts(effect, type -> type != Object.class, "World") == i < 2,
                    "an effect that calls " + kinds[i]);
            check(!lazuria.multiplayer.modcode.EffectSurvey.acts(effect, type -> false, "World"), "the game's own shows");
        }
    }

    /** Thaumcraft's lightning strikes from a class of its own that keeps the bolt's branches: the effect only calls it. */
    public static void testAnEffectActsThroughTheModsOtherClasses() throws Exception {
        java.util.Map<String, byte[]> code = new java.util.HashMap<>();
        for (String[] type : new String[][] {{"Bolt", "Branches", "strike", "()V"}, {"Spark", "Branches", "count", "()V"}}) {
            code.put(type[0], calling(type[0], new String[][] {{"tick", type[1], type[2], type[3]}}));
        }
        code.put("Branches", calling("Branches", new String[][] {{"strike", "World", "near", "(LBox;)Ljava/util/List;"},
            {"count", "World", "light", "(III)I"}}));
        ClassLoader mod = new ClassLoader(HostTests.class.getClassLoader()) {
            @Override
            protected Class<?> findClass(String name) throws ClassNotFoundException {
                if (!code.containsKey(name)) {
                    throw new ClassNotFoundException(name);
                }
                org.objectweb.asm.ClassWriter empty = new org.objectweb.asm.ClassWriter(0);
                empty.visit(org.objectweb.asm.Opcodes.V1_6, org.objectweb.asm.Opcodes.ACC_PUBLIC, name, null, "java/lang/Object", null);
                empty.visitEnd();
                return defineClass(name, empty.toByteArray(), 0, empty.toByteArray().length);
            }

            @Override
            public java.io.InputStream getResourceAsStream(String name) {
                byte[] bytes = code.get(name.replace(".class", ""));
                return bytes == null ? null : new java.io.ByteArrayInputStream(bytes);
            }
        };
        for (String effect : new String[] {"Bolt", "Spark"}) {
            check(lazuria.multiplayer.modcode.EffectSurvey.acts(mod.loadClass(effect), type -> type != Object.class, "World")
                    == effect.equals("Bolt"), effect + " is told by the method it calls");
        }
    }

    /** Rule {@code blocks.display-work}: a teleporter counts in its display tick, a dynamo sets what its machine keeps. */
    public static void testABlockWorksInItsDisplayTick() throws Exception {
        for (Class<?> block : new Class<?>[] {Shows.class, Counts.class, Powers.class, Builds.class, Counts.Heir.class}) {
            check(lazuria.multiplayer.modcode.EffectSurvey.works(block, "display", "(LWorldOfTest;I)V".replace("LWorldOfTest;",
                    "L" + Ground.class.getName().replace('.', '/') + ";"), type -> type != Object.class && type != Ground.class,
                    Smoke.class::isAssignableFrom, Ground.class.getName().replace('.', '/')) == (block != Shows.class),
                    block.getSimpleName() + " in its display tick");
        }
    }

    static class Ground {
        void set(int x, int y, int z, int id) {
        }

        int light(int x, int y, int z, int id) {
            return id;
        }
    }

    static class Smoke {
        int colour;
    }

    static class Shows {
        void display(Ground ground, int x) {
            Smoke smoke = new Smoke();
            smoke.colour = ground.light(x, x, x, 1);
        }
    }

    static class Counts {
        static int count;

        void display(Ground ground, int x) {
            count++;
        }

        static class Heir extends Counts {
        }
    }

    static class Powers {
        private final Smoke[] none = {};
        private boolean on;

        void display(Ground ground, int x) {
            if (none.length < x) {
                power();
            }
        }

        private void power() {
            on = !on;
        }
    }

    static class Builds {
        void display(Ground ground, int x) {
            ground.set(x, x, x, 1);
        }
    }

    /** A class whose methods, each named first, make one call: of what, by which name and with what. */
    private static byte[] calling(String type, String[][] methods) {
        org.objectweb.asm.ClassWriter w = new org.objectweb.asm.ClassWriter(0);
        w.visit(org.objectweb.asm.Opcodes.V1_6, org.objectweb.asm.Opcodes.ACC_PUBLIC, type, null, "java/lang/Object", null);
        for (String[] method : methods) {
            org.objectweb.asm.MethodVisitor m = w.visitMethod(org.objectweb.asm.Opcodes.ACC_PUBLIC, method[0], "()V", null, null);
            m.visitCode();
            m.visitMethodInsn(org.objectweb.asm.Opcodes.INVOKEVIRTUAL, method[1], method[2], method[3], false);
            m.visitMaxs(0, 0);
            m.visitEnd();
        }
        w.visitEnd();
        return w.toByteArray();
    }

    /**
     * Good Flags' paint screen never opened on a guest: Glass Networking's client side, which the host runs, handled
     * a message "to the guest" on the host itself. A library's {@code sendTo} now asks the host's route first, and
     * runs its own code only when the route does not take the message.
     */
    public static void testAModMessageToAGuestGoesToTheHostsRoute() throws Exception {
        org.objectweb.asm.ClassWriter w = new org.objectweb.asm.ClassWriter(org.objectweb.asm.ClassWriter.COMPUTE_MAXS);
        String helper = ModMessages.GLASS_HELPER;
        w.visit(org.objectweb.asm.Opcodes.V1_8, org.objectweb.asm.Opcodes.ACC_PUBLIC, helper, null, "java/lang/Object", null);
        org.objectweb.asm.MethodVisitor init = w.visitMethod(org.objectweb.asm.Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        init.visitCode();
        init.visitVarInsn(org.objectweb.asm.Opcodes.ALOAD, 0);
        init.visitMethodInsn(org.objectweb.asm.Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        init.visitInsn(org.objectweb.asm.Opcodes.RETURN);
        init.visitMaxs(0, 0);
        init.visitEnd();
        // single player's sendTo: the message is handled here (it adds itself to the list it is)
        org.objectweb.asm.MethodVisitor send = w.visitMethod(org.objectweb.asm.Opcodes.ACC_PUBLIC, "sendTo",
                "(Ljava/lang/Object;Ljava/util/List;)V", null, null);
        send.visitCode();
        send.visitVarInsn(org.objectweb.asm.Opcodes.ALOAD, 2);
        send.visitLdcInsn("handled here");
        send.visitMethodInsn(org.objectweb.asm.Opcodes.INVOKEINTERFACE, "java/util/List", "add", "(Ljava/lang/Object;)Z", true);
        send.visitInsn(org.objectweb.asm.Opcodes.POP);
        send.visitInsn(org.objectweb.asm.Opcodes.RETURN);
        send.visitMaxs(0, 0);
        send.visitEnd();
        w.visitEnd();
        byte[] rewritten = ModMessages.rewrite(w.toByteArray(), ModMessages.guards("a", "(Lx;)V").get(helper));
        check(rewritten != null, "the library's sendTo is rewritten");
        // the library's message type, a list here so the single-player path can mark it
        org.objectweb.asm.ClassWriter m = new org.objectweb.asm.ClassWriter(org.objectweb.asm.ClassWriter.COMPUTE_MAXS);
        m.visit(org.objectweb.asm.Opcodes.V1_8, org.objectweb.asm.Opcodes.ACC_PUBLIC, ModMessages.GLASS_PACKET, null,
                "java/util/ArrayList", null);
        org.objectweb.asm.MethodVisitor mi = m.visitMethod(org.objectweb.asm.Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        mi.visitCode();
        mi.visitVarInsn(org.objectweb.asm.Opcodes.ALOAD, 0);
        mi.visitMethodInsn(org.objectweb.asm.Opcodes.INVOKESPECIAL, "java/util/ArrayList", "<init>", "()V", false);
        mi.visitInsn(org.objectweb.asm.Opcodes.RETURN);
        mi.visitMaxs(0, 0);
        mi.visitEnd();
        m.visitEnd();
        byte[] message = m.toByteArray();
        ClassLoader loader = new ClassLoader(HostTests.class.getClassLoader()) {
            @Override
            protected Class<?> findClass(String name) throws ClassNotFoundException {
                byte[] b = name.equals(helper.replace('/', '.')) ? rewritten
                        : name.equals(ModMessages.GLASS_PACKET.replace('/', '.')) ? message : null;
                if (b == null) {
                    throw new ClassNotFoundException(name);
                }
                return defineClass(name, b, 0, b.length);
            }
        };
        Class<?> type = loader.loadClass(helper.replace('/', '.'));
        Class<?> packet = loader.loadClass(ModMessages.GLASS_PACKET.replace('/', '.'));
        Object lib = type.getConstructor().newInstance();
        java.lang.reflect.Method sendTo = type.getMethod("sendTo", Object.class, List.class);
        List<String> sent = new ArrayList<>();
        try {
            ModMessages.route = new ModMessages.Route() {
                @Override
                public boolean toPlayer(Object player, Object message) {
                    sent.add("to " + player);
                    return "guest".equals(player);
                }

                @Override
                public boolean toWatchers(Object entity, Object message) {
                    return false;
                }

                @Override
                public boolean guests(Object handler) {
                    return false;
                }

                @Override
                public boolean received(Object message, Object handler) {
                    return false;
                }
            };
            @SuppressWarnings("unchecked")
            List<String> guestMessage = (List<String>) packet.getConstructor().newInstance();
            sendTo.invoke(lib, "guest", guestMessage);
            check(guestMessage.isEmpty() && sent.contains("to guest"), "a guest's message goes to the route only");
            @SuppressWarnings("unchecked")
            List<String> ownMessage = (List<String>) packet.getConstructor().newInstance();
            sendTo.invoke(lib, "host", ownMessage);
            check(ownMessage.contains("handled here"), "the host's own player's message is handled as in single player");
            List<String> notAMessage = new ArrayList<>();
            sendTo.invoke(lib, "guest", notAMessage);
            check(notAMessage.contains("handled here"), "anything but a mod's message stays as in single player");
        } finally {
            ModMessages.route = null;
        }
        List<String> noHost = new ArrayList<>();
        sendTo.invoke(lib, "guest", noHost);
        check(noHost.contains("handled here"), "with no host the library does as it always does");
    }

    /** A dedicated host draws no world (its renderers would run on the null GL); a LAN host and a guest do. */
    /** The time goes out every 20 ticks, as the official server sends it; a jump waits for the next. */
    public static void testTimeGoesOutEvery20Ticks() {
        check(TimeSync.due(40), "every 20 ticks");
        check(!TimeSync.due(45), "only every 20 ticks: a jump waits for the next");
    }

    /**
     * A guest saved in the Nether logs in to the Nether, and its login carries the Nether's time and rain
     * (round 8: it got the overworld's, as a fixed 6 against the Nether's 14044).
     */
    public static void testALoginIsServedFromThePlayersOwnWorld() {
        java.util.function.IntFunction<String> realms = d -> d == LoginWorld.NETHER ? "nether" : null;
        check(LoginWorld.of(-1, 0, "overworld", realms, true).equals("nether"), "a Nether player logs in to the Nether");
        check(LoginWorld.of(0, 0, "overworld", realms, true).equals("overworld"), "an overworld player to the overworld");
        check(LoginWorld.of(-1, 0, "overworld", realms, false).equals("overworld"),
                "with the Nether off, the home world");
        check(LoginWorld.of(7, 0, "overworld", realms, true).equals("overworld"), "a dimension the host lacks: home");
    }

    /**
     * The field mirror's known gap (round 8): a change sent to a guest whose chunk was announced but whose
     * data had not gone out landed on no block entity and never came again. Now a change reaches only a guest
     * with the chunk's data, and every field the host changed follows each send of that data.
     */
    public static void testAFieldChangeIsNeverLostBeforeItsChunkData() {
        check(!MovedFields.reaches(false), "a guest with only the announcement gets no change");
        check(MovedFields.reaches(true), "a guest with the chunk's data gets it");
        MovedFields<Object> book = new MovedFields<>();
        Object generator = new Object();
        Object chest = new Object();
        check(book.since(generator) == 0, "nothing changed yet: only the save data follows the chunk");
        book.changed(generator, 1L << 3);
        book.changed(generator, 1L << 63);
        book.changed(chest, 0);
        check(book.since(generator) == (1L << 3 | 1L << 63), "every changed field follows the chunk data, field 63 too");
        check(book.since(chest) == 0, "an unchanged block entity sends no fields");
        book.forget(be -> be == generator);
        check(book.since(generator) == 0, "a block entity that left the world is forgotten");
    }

    /** A guest that opens a screen is told the numbers behind it, changed or not; what each side sets up itself stays. */
    public static void testAScreenIsToldTheNumbersBehindIt() {
        Class<?>[] types = {int.class, boolean.class, float.class, String.class, short.class, double.class};
        check(MovedFields.numbers(types, new long[] {5, 1, 6, 0, 7, 8}, 0) == 0b110101, "numbers of every kind, no flag and no text");
        check(MovedFields.numbers(types, new long[] {5, 0, 0, 0, 0, 8}, 0) == 0b100001, "no nothing that never was more: the screen's own"
                + " message may have set it");
        check(MovedFields.numbers(types, new long[] {0, 0, 0, 0, 0, 0}, 0b1011) == 0b1, "a number that ran out, no flag and no text");
        check(MovedFields.numbers(new Class<?>[0], new long[0], 0) == 0, "a block entity without fields sends none");
    }

    /** Rule {@code guest.menu-left}: a mod closed its window, and the client still has the menu. */
    public static void testAMenuWithoutItsWindowIsLeft() {
        lazuria.multiplayer.modcode.LeftMenu look = new lazuria.multiplayer.modcode.LeftMenu();
        Object bag = new Object();
        check(!look.left(null, false) && !look.left(null, false), "its own inventory's is no open menu");
        check(!look.left(bag, true) && !look.left(bag, true), "a menu with its window stays");
        check(!look.left(bag, false), "for a tick a window may be on its way");
        check(look.left(bag, false), "then the menu is left");
        check(!look.left(new Object(), false), "another menu has its own tick");
        check(!look.left(bag, true) && !look.left(bag, false), "a window in between starts it anew");
    }

    /** Rule {@code guest.told-numbers}: an oven's total time is told once, and its save data leaves it out. */
    public static void testAMachineBuiltAnewKeepsWhatItWasTold() throws Exception {
        lazuria.multiplayer.rules.ToldNumbers<Oven> told = new lazuria.multiplayer.rules.ToldNumbers<>();
        Oven first = new Oven();
        check(!told.any(first), "nothing was told of a new one");
        told.told(first, ovens("total"), 3000);
        told.told(first, ovens("done"), 40);
        told.told(first, ovens("formed"), true);
        Oven second = new Oven();
        told.lay(first, second);
        second.done = 50; // its save data carries that one
        check(second.total == 3000 && second.done == 50, "what the save data leaves out stays: " + second.total + ", " + second.done);
        check(!second.formed, "a flag is the machine's own to set");
        told.told(second, ovens("total"), 1800);
        Oven third = new Oven();
        told.lay(second, third);
        check(third.total == 1800, "the last word, also of one built anew before");
        Oven other = new Oven();
        told.lay(new Oven(), other);
        check(other.total == 3600 && !told.any(other), "one that comes for a machine nothing was told of starts as every oven");
        Oven large = new Oven() {
        };
        told.lay(third, large);
        check(large.total == 3600, "nor does another kind take them");
    }

    private static java.lang.reflect.Field ovens(String name) throws Exception {
        java.lang.reflect.Field field = Oven.class.getDeclaredField(name);
        field.setAccessible(true); // as the field mirror's are
        return field;
    }

    static class Oven {
        int total = 3600;
        int done;
        boolean formed;
    }

    /** Stand-ins for two kinds of block entity: a machine's and a chest's. */
    private static final class Machine {
    }

    private static final class Chest {
    }

    /** A guest's own copy of a mod's screen and the host's both say a line: the guest reads the host's, once. */
    public static void testAHostsLineTakesThePlaceOfTheGuestsOwn() {
        HeldLines lines = new HeldLines();
        lines.said("Request successful!", 10);
        lines.heard("<GuestB> hello");
        lines.heard("Request successful!");
        check(lines.due(500).isEmpty(), "the host said it");
        lines.said("Request successful!", 10);
        lines.heard("Missing: 6 Dirt");
        check(lines.due(500).isEmpty(), "the host said otherwise: it knows");
        lines.said("one", 10);
        lines.said("two", 12);
        lines.heard("two");
        check(lines.due(49).isEmpty() && lines.due(50).equals(java.util.Collections.singletonList("one")),
                "one nobody answered is shown, in time");
        lines.said("of the world before", 60);
        lines.clear();
        check(lines.due(500).isEmpty(), "none goes with the guest to another world");
    }

    /** A host killed at any moment leaves a player's file: the old one, the new one, or the new one beside its place. */
    public static void testAPlayersFileIsThereWholeAtAnyMoment() throws Exception {
        java.nio.file.Path dir = java.nio.file.Files.createTempDirectory("players");
        java.io.File file = dir.resolve("A.dat").toFile();
        check(WholeFile.there(file) == null, "no file yet");
        java.nio.file.Files.write(WholeFile.beside(file).toPath(), new byte[] {1});
        check(WholeFile.there(file).equals(WholeFile.beside(file)), "a kill left only the one beside it");
        WholeFile.replace(file);
        check(WholeFile.there(file).equals(file) && !WholeFile.beside(file).exists(), "it is in its place");
        java.nio.file.Files.write(WholeFile.beside(file).toPath(), new byte[] {2, 2});
        check(java.nio.file.Files.readAllBytes(WholeFile.there(file).toPath()).length == 1,
                "half written, the old one is read");
        WholeFile.replace(file);
        check(java.nio.file.Files.readAllBytes(file.toPath()).length == 2, "the new one took its place");
        java.nio.file.Files.delete(file.toPath());
        java.nio.file.Files.delete(dir);
    }

    /** A hundred chunks change all the time and a save writes 24: each is written in its turn, a player's at each save. */
    public static void testEachChangedChunkIsWrittenInItsTurn() {
        java.util.List<Integer> chunks = new java.util.ArrayList<>();
        for (int i = 0; i < 400; i++) {
            chunks.add(i);
        }
        SaveTurns<Integer> turns = new SaveTurns<>();
        int[] last = new int[400];
        for (int save = 1; save <= 60; save++) {
            java.util.List<Integer> players = java.util.Arrays.asList(399, 398, 1000);
            turns.before(chunks, players);
            check(chunks.size() == 400 && chunks.get(0) == 399 && chunks.get(1) == 398, "the players' own go first");
            int written = 0;
            for (int chunk : chunks) { // as the game's save: from the front, 24 changed ones at most
                if (chunk % 4 != 3 && chunk < 398 || written == 24) {
                    continue;
                }
                written++;
                turns.written(chunk);
                check(save - last[chunk] <= 5, "chunk " + chunk + " waited " + (save - last[chunk]) + " saves");
                last[chunk] = save;
            }
            turns.after(chunks);
        }
        for (int chunk = 3; chunk < 398; chunk += 4) {
            check(last[chunk] > 54, "chunk " + chunk + " was written last in save " + last[chunk]);
        }
        check(new java.util.HashSet<>(chunks).size() == 400, "none is lost from the list");
    }

    /** A mod asks the keyboard for shift in what a guest does: the guest's own shift key answers. */
    public static void testAHeldKeyIsAskedOfTheGuest() {
        int held = HeldKeys.of(key -> key == 42 || key == 157);
        check(HeldKeys.down(held, 42) && HeldKeys.down(held, 157), "the left shift and right control it holds");
        check(!HeldKeys.down(held, 54) && !HeldKeys.down(held, 29), "not the ones beside them");
        check(!HeldKeys.down(HeldKeys.of(key -> true), 17), "a key it does not tell of is up");
        check(HeldKeys.of(key -> false) == 0, "none held");
    }

    public static void testAScreensMessageIsDroppedOnlyForAnInputTheHostReplayed() {
        ScreenActs acts = new ScreenActs();
        check(!acts.drops(), "a message outside an input acts");
        acts.replayed(1);
        acts.mark(1);
        check(acts.drops(), "the message of a replayed click is its second copy");
        check(!acts.drops(), "the mark is for one message: the next, unmarked, acts");
        acts.mark(2);
        check(!acts.drops(), "an input the host did not replay (no screen, another class, an error) leaves its message");
        acts.replayed(3);
        acts.replayed(4);
        acts.mark(4);
        check(acts.drops(), "the inner input's message");
        acts.mark(3);
        check(acts.drops(), "a message sent by the outer input after an inner one ended (a key that closes the screen)");
        acts.closed("mod.Screen");
        check(acts.closing(5, "mod.Screen"), "the menu's packet closed the host's screen before the guest told of it");
        acts.mark(5);
        check(acts.drops(), "the closing code ran here: its message is the second copy");
        check(!acts.closing(6, "mod.Screen"), "a closing is claimed once");
        acts.mark(6);
        check(!acts.drops(), "a closing the host never ran leaves its message");
        acts.closed("mod.Screen");
        check(!acts.closing(7, "mod.Other"), "another screen's closing is not that one");
        for (int input = 10; input < 40; input++) {
            acts.replayed(input);
        }
        acts.mark(39);
        check(acts.drops(), "the last input is known");
        acts.mark(3);
        check(!acts.drops(), "one long past is forgotten");
    }

    public static void testAJoinedClientKeepsTheBlockEntityTheHostKeptThroughASwap() {
        Machine kept = new Machine();
        Machine built = new Machine();
        check(KeptBlockEntity.decide(true, kept, false, built) == KeptBlockEntity.KEEP,
                "a machine's on/off swap keeps the block entity with its contents");
        check(KeptBlockEntity.decide(true, kept, false, new Chest()) == KeptBlockEntity.REPLACE,
                "another kind replaces it, and the old one leaves the world");
        check(KeptBlockEntity.decide(true, null, false, built) == KeptBlockEntity.SET, "an empty place gets it");
        check(KeptBlockEntity.decide(true, kept, true, built) == KeptBlockEntity.SET, "a removed one is not kept");
        check(KeptBlockEntity.decide(true, kept, false, kept) == KeptBlockEntity.SET, "the same one is set again");
        check(KeptBlockEntity.decide(false, kept, false, built) == KeptBlockEntity.SET,
                "outside a host's block packet the game decides");
    }

    public static void testOnlyADedicatedHostSkipsItsWorldDraw() {
        check(!WorldDraw.drawsWorld("dedicated"), "a dedicated host skips the world draw");
        check(WorldDraw.drawsWorld("lan") && WorldDraw.drawsWorld("off"), "a LAN host and a client draw it");
    }

    /** The official server's spawn protection: a dedicated host's, never a LAN host's. */
    public static void testOnlyADedicatedHostProtectsItsSpawn() {
        check(SpawnProtection.radius("dedicated", "16") == 16, "a dedicated host keeps the official radius");
        check(SpawnProtection.radius("lan", "16") == 0 && SpawnProtection.radius("lan", "40") == 0,
                "a LAN host protects nothing, whatever lazuria.toml says");
        check(SpawnProtection.radius("dedicated", "0") == 0, "0 turns it off");
        boolean refused = false;
        try {
            SpawnProtection.radius("dedicated", "-1");
        } catch (IllegalArgumentException expected) {
            refused = true;
        }
        check(refused, "a negative radius is refused");
    }

    public static void testSpawnProtectionMatchesTheOfficialServer() {
        int r = SpawnProtection.VANILLA_RADIUS;
        check(SpawnProtection.refusesAction(r, false, 0, 100 + 16, 50 - 16, 100, 50), "16 away on both axes is in");
        check(!SpawnProtection.refusesAction(r, false, 0, 100 + 17, 50, 100, 50), "17 on x is out");
        check(!SpawnProtection.refusesAction(r, false, 0, 100, 50 - 17, 100, 50), "17 on z is out");
        check(!SpawnProtection.refusesAction(r, true, 0, 100, 50, 100, 50), "an operator is exempt");
        check(!SpawnProtection.refusesAction(r, false, -1, 100, 50, 100, 50), "the Nether is not protected");
        check(!SpawnProtection.refusesAction(0, false, 0, 100, 50, 100, 50), "radius 0 protects nothing");
        check(SpawnProtection.refusesAction(4, false, 0, 104, 50, 100, 50)
                && !SpawnProtection.refusesAction(4, false, 0, 105, 50, 100, 50), "a configured radius");
        check(SpawnProtection.refusesBucket(r, false, 100, 50, 100, 50), "a bucket at spawn is refused");
        check(!SpawnProtection.refusesBucket(r, true, 100, 50, 100, 50), "an operator's bucket is not");
        check(!SpawnProtection.refusesBucket(r, false, 117, 50, 100, 50), "a bucket 17 away is not");
    }

    /** Lockstep players-actions: the official server announces a new player's square in a spiral. */
    public static void testALoginAnnouncesTheSquareInTheOfficialSpiral() {
        ChunkPacing pacing = new ChunkPacing(2);
        List<ChunkPacing.Step> steps = pacing.join(-190.5, 25.5);
        check(steps.size() == 25, "the whole 5x5 square is announced at once: " + steps.size());
        long[] spiral = {ChunkPacing.key(-12, 1), ChunkPacing.key(-11, 1), ChunkPacing.key(-11, 2),
            ChunkPacing.key(-12, 2), ChunkPacing.key(-13, 2), ChunkPacing.key(-13, 1), ChunkPacing.key(-13, 0),
            ChunkPacing.key(-12, 0), ChunkPacing.key(-11, 0), ChunkPacing.key(-10, 0)};
        for (int i = 0; i < spiral.length; i++) {
            check(steps.get(i).key == spiral[i] && steps.get(i).load, "spiral step " + i);
        }
        check(ChunkPacing.column(-0.5) == 0, "the column of a truncated coordinate, as the official server's");
    }

    public static void testEachMoveSendsTheFirstWaitingChunk() {
        ChunkPacing pacing = new ChunkPacing(2);
        FakeLink link = new FakeLink();
        List<ChunkPacing.Step> steps = pacing.join(8.0, 8.0);
        check(pacing.has(steps.get(1).key) && !pacing.filled(steps.get(1).key), "announced, not filled");
        check(pacing.next(link) == steps.get(0).key, "the first announced chunk's data first");
        check(pacing.next(link) == steps.get(1).key, "then the next, in announcement order");
        check(pacing.filled(steps.get(0).key), "own chunk filled");
    }

    public static void testChunkDataKeepsFewerThanFourPacketsWaiting() {
        ChunkPacing pacing = new ChunkPacing(3);
        FakeLink link = new FakeLink();
        pacing.join(0.0, 0.0);
        link.waiting = 3;
        check(pacing.next(link) != null, "one more chunk while three wait");
        link.waiting = ChunkPacing.MAX_IN_FLIGHT;
        check(pacing.next(link) == null, "no chunk while four wait");
    }

    public static void testTheChunksInFlightAreTheOfficialQueueAtTheTicksEnd() {
        SendQueues queues = new SendQueues();
        for (int i = 0; i < 3; i++) {
            queues.queued(true);
        }
        queues.drain();
        check(queues.delayed() == 3, "the warm-up holds chunk data: " + queues.delayed());
        for (int i = 0; i < SendQueues.WARM_UP; i++) {
            queues.queued(false);
        }
        queues.queued(true);
        check(queues.delayed() == 4, "a tick's packets wait until it is over: " + queues.delayed());
        queues.drain();
        check(queues.delayed() == 0, "the writer drains both queues once the warm-up is over: " + queues.delayed());
        queues.queued(true);
        queues.queued(true);
        check(queues.delayed() == 2, "the next tick counts only its own: " + queues.delayed());
    }

    public static void testAChunkThatLeftTheSquareIsUnloadedAndNotSent() {
        ChunkPacing pacing = new ChunkPacing(1);
        FakeLink link = new FakeLink();
        pacing.join(8.0, 8.0);
        check(pacing.move(14.0, 8.0).isEmpty(), "a move under 8 blocks keeps the square");
        List<ChunkPacing.Step> moved = pacing.move(88.0, 8.0);
        int loads = 0;
        for (ChunkPacing.Step step : moved) {
            loads += step.load ? 1 : 0;
        }
        check(moved.size() == 18 && loads == 9, "the old square unloads, the new one is announced: " + moved.size());
        for (Long k = pacing.next(link); k != null; k = pacing.next(link)) {
            check(ChunkPacing.x(k) >= 4, "data for a chunk that left: " + ChunkPacing.x(k));
        }
        check(pacing.move(8.0, 8.0).get(0).load, "a chunk that comes back is announced again");
    }

    public static void testMovesCountOnlyOnceThePlaceIsEchoed() {
        Placement placement = new Placement();
        check(placement.accepts(true, 1.0, 64.0, 1.0), "moves count with nothing pending");
        placement.sent(10.5, 70.0, -3.5);
        check(!placement.accepts(true, 1.0, 64.0, 1.0), "a move sent before the place does not count");
        check(!placement.accepts(false, 0.0, 0.0, 0.0), "a look-only packet does not confirm");
        check(!placement.accepts(true, 10.5, 70.5, -3.5), "half a block off is not the echo");
        check(placement.accepts(true, 10.5, 70.05, -3.5), "the echo confirms and counts");
        check(placement.accepts(true, 11.0, 70.0, -3.5), "moves count again after the echo");
    }

    public static void testARidingMoveIsTakenBeforeTheStanceCheck() {
        double input = MoveChecks.RIDER_INPUT;
        check(MoveChecks.judge(true, false, true, 0.12, input, input, -0.3) == MoveChecks.Verdict.RIDE,
                "a riding client's input (y and stance -999) rides, never an illegal stance");
        check(MoveChecks.judge(true, false, true, 5.0, 70.0, 75.0, 5.0) == MoveChecks.Verdict.RIDE,
                "a rider's move is not checked as a place, as on the official server");
        check(MoveChecks.judge(false, false, true, 0.12, input, input, -0.3) == MoveChecks.Verdict.LOOK,
                "rider input just after leaving the vehicle carries no place");
        check(MoveChecks.judge(false, false, true, 5.0, 64.0, 64.05, 5.0) == MoveChecks.Verdict.ILLEGAL_STANCE,
                "a stance under 0.1 still kicks a walking guest");
        check(MoveChecks.judge(false, false, true, 5.0, 64.0, 65.7, 5.0) == MoveChecks.Verdict.ILLEGAL_STANCE,
                "a stance over 1.65 still kicks a walking guest");
        check(MoveChecks.judge(false, true, true, 5.0, 64.0, 64.0, 5.0) == MoveChecks.Verdict.PLACE,
                "a sleeper's stance is not checked");
        check(MoveChecks.judge(false, false, true, 3.3E7, 64.0, 65.62, 5.0) == MoveChecks.Verdict.ILLEGAL_POSITION,
                "the position bound");
        check(MoveChecks.judge(false, false, true, 3.3E7, 64.0, 64.0, 5.0) == MoveChecks.Verdict.ILLEGAL_STANCE,
                "the stance is checked before the position, as there");
        check(MoveChecks.judge(false, false, false, 0.0, 0.0, 0.0, 0.0) == MoveChecks.Verdict.LOOK, "a look only");
        check(MoveChecks.judge(false, false, true, 5.0, 64.0, 65.62, 5.0) == MoveChecks.Verdict.PLACE, "a walk");
    }

    public static void testADeadPlayersHealthStaysDeadOnTheWireAndInItsFile() {
        int killed = 20 - (int) ((2147483647L * 25 % (1L << 32)) / 25); // /kill through no armour: -85899324
        check(killed == -85899324, "the game's health after PlayerHelper's /kill: " + killed);
        check((short) killed == 18372, "as a bare short it reads alive (18372)");
        check(PlayerHealth.carried(killed) == Short.MIN_VALUE, "carried, it stays dead");
        check(PlayerHealth.carried(Integer.MAX_VALUE) == Short.MAX_VALUE, "a health past the top stays the top");
        for (int h : new int[] {-20, -1, 0, 1, 14, 20, 32767, -32768}) {
            check(PlayerHealth.carried(h) == h, "a health in range is carried unchanged: " + h);
        }
    }

    /** What a guest kept over its death goes to its places once; what finds its place taken is answered, and none stays. */
    public static void testThingsKeptOverADeathComeBackOnce() {
        String[] kept = {"boots", null, "pick", "ball"};
        String[] places = {null, null, "apple"};
        List<String> left = lazuria.multiplayer.rules.KeptThings.back(places, kept);
        check(java.util.Arrays.asList(places).equals(java.util.Arrays.asList("boots", null, "apple")), "each in its place: " + java.util.Arrays.asList(places));
        check(left.equals(java.util.Arrays.asList("pick", "ball")), "the rest is for wherever there is room: " + left);
        check(lazuria.multiplayer.rules.KeptThings.none(kept), "none is kept any longer");
        String[] again = new String[3];
        check(lazuria.multiplayer.rules.KeptThings.back(again, kept).isEmpty() && lazuria.multiplayer.rules.KeptThings.none(again),
                "a second time there is nothing");
    }

    public static void testAStatisticGainedWithAnUndoneGiftIsNotGained() {
        lazuria.multiplayer.modcode.GainedStats stats = new lazuria.multiplayer.modcode.GainedStats();
        stats.gain(7, 2);
        stats.begin();
        stats.gain(7, 1);
        stats.gain(9, 1);
        stats.gain(9, 1);
        check(stats.has(9) && stats.count(9) == 2, "gained at once: a mod asks again in the same tick");
        stats.end(false);
        check(!stats.has(9) && stats.count(7) == 2, "the gift was undone, so it is still to come: " + stats.all());
        stats.begin();
        stats.gain(9, 1);
        stats.end(true);
        check(stats.has(9) && stats.count(9) == 1 && !stats.has(8), "the gift was kept: none comes again: " + stats.all());
    }

    public static void testAThrowingDeathHookStillCompletesTheDeath() {
        List<String> logs = new ArrayList<>();
        DeathFaults deaths = new DeathFaults(logs::add);
        int[] completed = {0};
        for (int i = 0; i < 3; i++) {
            check(deaths.die("Guest", () -> {
                Object texture = null;
                texture.hashCode(); // a death hook's NPE
            }, () -> completed[0]++), "a throwing death is reported");
        }
        check(completed[0] == 3, "every throwing death is completed");
        check(logs.size() == 1 && logs.get(0).contains("NullPointerException"), "logged once per origin: " + logs);
        check(!deaths.die("Guest", () -> { }, () -> completed[0]++) && completed[0] == 3,
                "a death that ends normally is not completed again");
    }

    /**
     * Moon Dimension's death hook puts the moon back in "the local player's" sky; single player runs it at
     * the death, a guest's client never did (issue #4: only the host ran it, on a copy of its textures).
     * The joined client now runs its own death once, on the tick the host's health kills it.
     */
    public static void testAJoinedClientRunsItsOwnDeathOnceWhenTheHostKillsIt() {
        OwnDeath own = new OwnDeath();
        Object player = new Object();
        check(!own.died(player, 20, 0), "the first sight of a player is no death");
        check(own.died(player, 0, 10), "a hit from alive to dead is the death");
        check(!own.died(player, 0, 9) && !own.died(player, -3, 9), "it dies once");
        Object respawned = new Object();
        check(!own.died(respawned, 20, 0) && !own.died(respawned, 19, 10), "the respawned player is alive");
        check(own.died(respawned, -100, 10), "a kill past the range dies too");
        Object loggedIn = new Object();
        check(!own.died(loggedIn, 20, 0) && !own.died(loggedIn, -5, 0), "a player whose first health is dead took no hit");
        check(!own.died(null, 0, 10), "no player, no death");
    }

    public static void testAHeldPlaceRefusesEveryMoveUntilSentAndEchoed() {
        Placement placement = new Placement();
        placement.hold();
        check(!placement.accepts(true, 0.0, 0.0, 0.0), "no move counts before the place is sent");
        placement.sent(2.5, 66.0, 2.5);
        check(placement.pending(), "pending until echoed");
        check(placement.accepts(true, 2.5, 66.0, 2.5), "the echo confirms");
        check(!placement.pending(), "confirmed");
    }

    public static void testTheConsoleCompletesACommandThenAPlayer() {
        LineEditor e = new LineEditor();
        java.util.List<String> commands = java.util.Arrays.asList("help", "kick", "kill", "list", "say");
        java.util.List<String> players = java.util.Arrays.asList("Alice", "alfred", "Bob");
        type(e, "li");
        check(e.complete(commands, players).isEmpty() && e.line().equals("list "), "one match completes with a space");
        e.clear();
        type(e, "k");
        java.util.List<String> shown = e.complete(commands, players);
        check(e.line().equals("ki") && shown.size() == 2, "several complete to their common start and are shown");
        type(e, "ck al");
        shown = e.complete(commands, players);
        check(e.line().equals("kick Al") && shown.size() == 2, "a later word completes to a player, ignoring case");
        type(e, "i");
        e.complete(commands, players);
        check(e.line().equals("kick Alice "), "then to the only player left");
    }

    public static void testTheConsoleHistoryKeepsTheLineBeingTyped() {
        LineEditor e = new LineEditor();
        type(e, "list");
        e.submit();
        type(e, "list");
        e.submit();
        type(e, "say hi");
        e.submit();
        type(e, "sto");
        e.up();
        check(e.line().equals("say hi"), "up recalls the last line");
        e.up();
        check(e.line().equals("list"), "a line sent twice in a row is kept once");
        e.up();
        check(e.line().equals("list"), "the oldest line stays");
        e.down();
        e.down();
        check(e.line().equals("sto"), "down past the newest gives back the line being typed");
        e.left();
        e.backspace();
        check(e.line().equals("so") && e.cursor() == 1, "editing happens at the cursor");
    }

    public static void testAMixedTickHookRunsItsPlayerCallForEachGuest() throws Throwable {
        SplitGame game = new SplitGame();
        PlayerTicks.install(call -> {
            for (String guest : new String[] {"alice", "bob"}) {
                game.player = guest;
                call.run();
            }
            game.player = "host";
        }, "lazuria/multiplayer/SplitGame", "player", new HashSet<>(java.util.Collections.singleton("world")),
                name -> false, new HashSet<String>());
        try {
            SplitMod mod = new SplitMod();
            check(PlayerTicks.inGame(mod, game), "the hook's result is kept");
            check(mod.log.equals(java.util.Arrays.asList("world " + "overworld".hashCode(), "player host",
                    "player alice guest", "player bob guest")), "world work once, the player call per guest: " + mod.log);
        } finally {
            PlayerTicks.install(null, "", "", new HashSet<String>(), name -> false, new HashSet<String>());
        }
    }

    public static void testAHookMixingPlayerAndWorldIsReplayedForEachGuest() throws Throwable {
        SplitGame game = new SplitGame();
        List<String> replays = new ArrayList<>();
        PlayerTicks.install(new PlayerTicks.Guests() {
            @Override
            public void each(Runnable call) {
                throw new AssertionError("a mixed hook is not run plainly for guests");
            }

            @Override
            public void replay(Object mod, Runnable call) {
                for (String guest : new String[] {"alice", "bob"}) {
                    replays.add(mod.getClass().getSimpleName() + " " + guest);
                    game.player = guest;
                    call.run();
                }
                game.player = "host";
            }
        }, "lazuria/multiplayer/SplitGame", "player", new HashSet<>(java.util.Collections.singleton("world")),
                name -> false, new HashSet<String>());
        try {
            ReplayMod mod = new ReplayMod();
            check(PlayerTicks.inGame(mod, game), "the hook's result is kept");
            check(mod.log.equals(java.util.Arrays.asList("world and host", "world and alice guest", "world and bob guest")),
                    "the hook runs once, then once per guest as a replay: " + mod.log);
            WorldMod world = new WorldMod();
            PlayerTicks.inGame(world, game);
            check(world.log.size() == 1 && replays.equals(java.util.Arrays.asList("ReplayMod alice", "ReplayMod bob")),
                    "a hook that never reads the player is not replayed: " + replays);
            PlayerTicks.inGame(new ForeignMod(), game);
            check(ForeignMod.CLOCK.ticks == 1 && replays.size() == 2,
                    "a hook that advances another class's state is not replayed: " + replays);
        } finally {
            PlayerTicks.install(null, "", "", new HashSet<String>(), name -> false, new HashSet<String>());
        }
    }

    public static void testReplaysCanBeTurnedOff() throws Throwable {
        SplitGame game = new SplitGame();
        List<String> replays = new ArrayList<>();
        PlayerTicks.install(new PlayerTicks.Guests() {
            @Override
            public void each(Runnable call) {
            }

            @Override
            public void replay(Object mod, Runnable call) {
                replays.add("replay");
            }
        }, "lazuria/multiplayer/SplitGame", "player", new HashSet<>(java.util.Collections.singleton("world")),
                name -> false, new HashSet<>(java.util.Collections.singleton(ReplayMod.class.getName())));
        try {
            PlayerTicks.inGame(new ReplayMod(), game);
            check(replays.isEmpty(), "side_split.once keeps a mod's hook from being replayed");
        } finally {
            PlayerTicks.install(null, "", "", new HashSet<String>(), name -> false, new HashSet<String>());
        }
    }

    /**
     * More Creeps' loyal army guy lets go of a player target within 6 blocks of the game's player; on a host
     * that player was the host's own, so the ally killed the guest beside it (coverage, More Creeps Moment 1).
     * A mod's instance method now asks which player it means; a static one has no entity to ask for.
     */
    public static void testAModEntitysReadOfTheGamesPlayerAsksForTheNearest() {
        org.objectweb.asm.ClassWriter w = new org.objectweb.asm.ClassWriter(0);
        w.visit(org.objectweb.asm.Opcodes.V1_5, org.objectweb.asm.Opcodes.ACC_PUBLIC, "t/Guy", null, "java/lang/Object", null);
        for (int access : new int[] {org.objectweb.asm.Opcodes.ACC_PUBLIC, org.objectweb.asm.Opcodes.ACC_STATIC}) {
            boolean own = access == org.objectweb.asm.Opcodes.ACC_PUBLIC;
            org.objectweb.asm.MethodVisitor m = w.visitMethod(access, own ? "near" : "any", "(Lt/Game;)Lt/Player;", null, null);
            m.visitCode();
            m.visitVarInsn(org.objectweb.asm.Opcodes.ALOAD, own ? 1 : 0);
            m.visitFieldInsn(org.objectweb.asm.Opcodes.GETFIELD, "t/Game", "player", "Lt/Player;");
            m.visitInsn(org.objectweb.asm.Opcodes.ARETURN);
            m.visitMaxs(1, 2);
            m.visitEnd();
        }
        byte[] out = ModLocalPlayer.rewrite(w.toByteArray(), "t/Game", "player", "Lt/Player;");
        check(out != null, "a class reading the game's player is rewritten");
        org.objectweb.asm.tree.ClassNode node = new org.objectweb.asm.tree.ClassNode();
        new org.objectweb.asm.ClassReader(out).accept(node, 0);
        for (org.objectweb.asm.tree.MethodNode m : node.methods) {
            boolean asks = false;
            for (org.objectweb.asm.tree.AbstractInsnNode i : m.instructions.toArray()) {
                asks |= i instanceof org.objectweb.asm.tree.MethodInsnNode
                        && ((org.objectweb.asm.tree.MethodInsnNode) i).owner.equals("lazuria/multiplayer/modcode/ModLocalPlayer");
            }
            check(asks == m.name.equals("near"), m.name + ": only an instance method asks, asks=" + asks);
        }
        check(ModLocalPlayer.of("host", "guy").equals("host"), "with no host running the read is the original");
        byte[] asks = ModLocalPlayer.statistics(w.toByteArray(), "t/Game", "player", "Lt/Player;"); // as if they were a player's
        check(asks != null && new String(asks, java.nio.charset.StandardCharsets.ISO_8859_1).contains("stats"),
                "a creature asks what its player has reached, not what the host's has");
        check(ModLocalPlayer.statistics(w.toByteArray(), "t/Game", "world", "Lt/World;") == null, "another read stays");
        check(ModLocalPlayer.stats("host's", "guy").equals("host's"), "with no host running it is the game's");
    }

    /**
     * BuildCraft 2.1.1's menus never opened on a mixed guest: its {@code isClient(world)} tests
     * {@code instanceof} the network world, and the rewrite looked for that class in the archive on disk,
     * where a jar-mod keeps its official names. The class is now found as it loads, in runtime names.
     */
    /** Rule {@code mods.hidden-stacks}: How Many Items walks the hidden stacks of the stack it just made. */
    public static void testHowManyItemsComparesAStackWithHiddenOnesOfItsKind() throws Exception {
        org.objectweb.asm.ClassWriter w = new org.objectweb.asm.ClassWriter(0);
        w.visit(org.objectweb.asm.Opcodes.V1_5, 1, "hmi/Utils", null, "java/lang/Object", null);
        org.objectweb.asm.MethodVisitor m = w.visitMethod(9, "itemList", "()Ljava/util/ArrayList;", null, null);
        org.objectweb.asm.Label item = new org.objectweb.asm.Label();
        org.objectweb.asm.Label damage = new org.objectweb.asm.Label();
        org.objectweb.asm.Label nextItem = new org.objectweb.asm.Label();
        m.visitLabel(item);
        m.visitLabel(damage);
        m.visitInsn(org.objectweb.asm.Opcodes.ACONST_NULL);
        m.visitVarInsn(org.objectweb.asm.Opcodes.ASTORE, 5);
        m.visitFieldInsn(org.objectweb.asm.Opcodes.GETSTATIC, "hmi/GuiOverlay", "hiddenItems", "Ljava/util/ArrayList;");
        m.visitMethodInsn(org.objectweb.asm.Opcodes.INVOKEVIRTUAL, "java/util/ArrayList", "iterator",
                "()Ljava/util/Iterator;", false);
        m.visitJumpInsn(org.objectweb.asm.Opcodes.IFNULL, nextItem);
        m.visitIincInsn(4, 1);
        m.visitJumpInsn(org.objectweb.asm.Opcodes.GOTO, damage);
        m.visitLabel(nextItem);
        m.visitIincInsn(1, 1);
        m.visitJumpInsn(org.objectweb.asm.Opcodes.GOTO, item);
        m.visitMaxs(2, 6);
        w.visitEnd();
        org.objectweb.asm.tree.ClassNode node = new org.objectweb.asm.tree.ClassNode();
        new org.objectweb.asm.ClassReader(lazuria.mods.patches.hmi.HmiSubtypesPatch.patch(w.toByteArray()))
                .accept(node, 0);
        java.util.List<String> walk = new java.util.ArrayList<>();
        for (org.objectweb.asm.tree.AbstractInsnNode i : node.methods.get(0).instructions) {
            if (i instanceof org.objectweb.asm.tree.FieldInsnNode) {
                walk.add(((org.objectweb.asm.tree.FieldInsnNode) i).name);
            } else if (i instanceof org.objectweb.asm.tree.MethodInsnNode) {
                org.objectweb.asm.tree.MethodInsnNode call = (org.objectweb.asm.tree.MethodInsnNode) i;
                walk.add(call.name);
                if (call.owner.startsWith("lazuria/")) { // a game alone has no host's classes
                    check(call.owner.startsWith("lazuria/mods/"), "the patch calls its own class: " + call.owner);
                    Class.forName(call.owner.replace('/', '.'));
                }
            } else if (i.getOpcode() == org.objectweb.asm.Opcodes.ALOAD) {
                walk.add("stack " + ((org.objectweb.asm.tree.VarInsnNode) i).var);
            }
        }
        check(walk.equals(java.util.Arrays.asList("hiddenItems", "stack 5", "like", "iterator", "last")), "the walk: " + walk);
    }

    /** Rule {@code chunks.edge-ticks}: the random tick's block is asked of EdgeTicks, the game's call or the bridge's. */
    public static void testAModBlocksRandomTickAsksForTheChunksAroundIt() {
        for (boolean bridge : new boolean[] {false, true}) {
            org.objectweb.asm.ClassWriter w = new org.objectweb.asm.ClassWriter(0);
            w.visit(org.objectweb.asm.Opcodes.V1_5, 1, "t/World", null, "java/lang/Object", null);
            for (String method : new String[] {"tickChunks", "scheduled"}) {
                org.objectweb.asm.MethodVisitor m = w.visitMethod(1, method, "()V", null, null);
                m.visitInsn(org.objectweb.asm.Opcodes.ACONST_NULL);
                m.visitVarInsn(org.objectweb.asm.Opcodes.ALOAD, 0);
                m.visitInsn(org.objectweb.asm.Opcodes.ICONST_1);
                m.visitInsn(org.objectweb.asm.Opcodes.ICONST_2);
                m.visitInsn(org.objectweb.asm.Opcodes.ICONST_3);
                m.visitInsn(org.objectweb.asm.Opcodes.ACONST_NULL);
                String desc = "Lt/World;IIILjava/util/Random;)V";
                if (bridge) {
                    m.visitMethodInsn(org.objectweb.asm.Opcodes.INVOKESTATIC, "t/Bridge", "tick", "(Lt/Block;" + desc, false);
                } else {
                    m.visitMethodInsn(org.objectweb.asm.Opcodes.INVOKEVIRTUAL, "t/Block", "tick", "(" + desc, false);
                }
                m.visitInsn(org.objectweb.asm.Opcodes.RETURN);
                m.visitMaxs(6, 1);
            }
            w.visitEnd();
            org.objectweb.asm.tree.ClassNode node = new org.objectweb.asm.tree.ClassNode();
            new org.objectweb.asm.ClassReader(new RandomTickEdge("t/World", "tickChunks", "t/Block", "tick")
                    .transform("t/World", w.toByteArray())).accept(node, 0);
            for (org.objectweb.asm.tree.MethodNode m : node.methods) {
                java.util.List<String> calls = new java.util.ArrayList<>();
                for (org.objectweb.asm.tree.AbstractInsnNode i : m.instructions) {
                    if (i instanceof org.objectweb.asm.tree.MethodInsnNode) {
                        calls.add(((org.objectweb.asm.tree.MethodInsnNode) i).owner);
                    }
                }
                String call = bridge ? "t/Bridge" : "t/Block";
                check(calls.equals(m.name.equals("tickChunks") ? java.util.Arrays.asList(RandomTickEdge.EDGE_TICKS, call)
                        : java.util.Collections.singletonList(call)), m.name + " calls " + calls);
            }
        }
    }

    public static void testAModsNetworkWorldTestIsFoundInTheClassAsItLoads() throws Exception {
        org.objectweb.asm.ClassWriter w = new org.objectweb.asm.ClassWriter(org.objectweb.asm.ClassWriter.COMPUTE_MAXS);
        w.visit(org.objectweb.asm.Opcodes.V1_6, org.objectweb.asm.Opcodes.ACC_PUBLIC, "buildcraft/api/APIProxy", null,
                "java/lang/Object", null);
        org.objectweb.asm.MethodVisitor m = w.visitMethod(org.objectweb.asm.Opcodes.ACC_PUBLIC
                | org.objectweb.asm.Opcodes.ACC_STATIC, "isClient", "(Ljava/lang/Object;)Z", null, null);
        m.visitCode();
        m.visitVarInsn(org.objectweb.asm.Opcodes.ALOAD, 0);
        m.visitTypeInsn(org.objectweb.asm.Opcodes.INSTANCEOF, "t/NetworkWorld");
        m.visitInsn(org.objectweb.asm.Opcodes.IRETURN);
        m.visitMaxs(0, 0);
        m.visitEnd();
        byte[] bytes = w.toByteArray();
        lazuria.api.ClassTransform test = NetworkWorldTest.naming(
                (name, b) -> NetworkWorldTest.rewrite(b, "t/NetworkWorld"), "t/NetworkWorld");
        byte[] out = test.transform("buildcraft/api/APIProxy", bytes);
        check(out != null, "a mod class testing for the network world is rewritten");
        org.objectweb.asm.tree.ClassNode node = new org.objectweb.asm.tree.ClassNode();
        new org.objectweb.asm.ClassReader(out).accept(node, 0);
        for (org.objectweb.asm.tree.AbstractInsnNode i : node.methods.get(0).instructions.toArray()) {
            check(i.getOpcode() != org.objectweb.asm.Opcodes.INSTANCEOF, "its instanceof asks NetworkWorldTest.is");
        }
        check(test.transform("net/minecraft/unmapped/C_1", bytes) == null
                && test.transform("lazuria/X", bytes) == null, "the game's and the loader's classes keep theirs");
        check(NetworkWorldTest.naming((name, b) -> b, "t/Other").transform("buildcraft/api/APIProxy", bytes) == null,
                "a class that names no such class is left as it is");
        check(NetworkWorldTest.naming((name, b) -> b, "t/Other", "isClient").transform("buildcraft/api/APIProxy",
                bytes) != null, "a class naming any one of the names (a member too) is taken");
    }

    /**
     * The portal gun fires from {@code y + 1.88 - height}, single player's eye y; a guest's player keeps the
     * official server's feet y, so its shot left 1.62 lower and hit the floor (coverage, portal gun Moment).
     */
    public static void testAModsReadOfAGuestsYIsAtItsEyes() throws Exception {
        org.objectweb.asm.ClassWriter w = new org.objectweb.asm.ClassWriter(org.objectweb.asm.ClassWriter.COMPUTE_FRAMES);
        w.visit(org.objectweb.asm.Opcodes.V1_6, org.objectweb.asm.Opcodes.ACC_PUBLIC, "t/Gun", null, "java/lang/Object", null);
        w.visitField(org.objectweb.asm.Opcodes.ACC_PUBLIC, "aN", "D", null, null).visitEnd();
        w.visitField(org.objectweb.asm.Opcodes.ACC_PUBLIC, "set", "D", null, null).visitEnd();
        org.objectweb.asm.MethodVisitor m = w.visitMethod(org.objectweb.asm.Opcodes.ACC_PUBLIC | org.objectweb.asm.Opcodes.ACC_STATIC,
                "shot", "(Lt/Gun;)D", null, null);
        m.visitCode();
        m.visitVarInsn(org.objectweb.asm.Opcodes.ALOAD, 0);
        m.visitFieldInsn(org.objectweb.asm.Opcodes.GETFIELD, "t/Gun", "aN", "D");
        m.visitLdcInsn(1.88);
        m.visitInsn(org.objectweb.asm.Opcodes.DADD);
        m.visitInsn(org.objectweb.asm.Opcodes.DRETURN);
        m.visitMaxs(4, 1);
        m.visitEnd();
        org.objectweb.asm.MethodVisitor c = w.visitMethod(org.objectweb.asm.Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        c.visitCode();
        c.visitVarInsn(org.objectweb.asm.Opcodes.ALOAD, 0);
        c.visitMethodInsn(org.objectweb.asm.Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        c.visitInsn(org.objectweb.asm.Opcodes.RETURN);
        c.visitMaxs(1, 1);
        c.visitEnd();
        org.objectweb.asm.MethodVisitor l = w.visitMethod(org.objectweb.asm.Opcodes.ACC_PUBLIC | org.objectweb.asm.Opcodes.ACC_STATIC,
                "lift", "(Lt/Gun;)V", null, null);
        l.visitCode();
        l.visitVarInsn(org.objectweb.asm.Opcodes.ALOAD, 0);
        l.visitVarInsn(org.objectweb.asm.Opcodes.ALOAD, 0);
        l.visitFieldInsn(org.objectweb.asm.Opcodes.GETFIELD, "t/Gun", "aN", "D");
        l.visitInsn(org.objectweb.asm.Opcodes.DCONST_1);
        l.visitInsn(org.objectweb.asm.Opcodes.DADD);
        l.visitFieldInsn(org.objectweb.asm.Opcodes.PUTFIELD, "t/Gun", "aN", "D");
        l.visitInsn(org.objectweb.asm.Opcodes.RETURN);
        l.visitMaxs(5, 1);
        l.visitEnd();
        org.objectweb.asm.MethodVisitor e = w.visitMethod(org.objectweb.asm.Opcodes.ACC_PUBLIC, "e", "(DDD)V", null, null);
        e.visitCode();
        e.visitVarInsn(org.objectweb.asm.Opcodes.ALOAD, 0);
        e.visitVarInsn(org.objectweb.asm.Opcodes.DLOAD, 3);
        e.visitFieldInsn(org.objectweb.asm.Opcodes.PUTFIELD, "t/Gun", "set", "D"); // the game's setter: not rewritten
        e.visitInsn(org.objectweb.asm.Opcodes.RETURN);
        e.visitMaxs(3, 7);
        e.visitEnd();
        org.objectweb.asm.MethodVisitor stay = w.visitMethod(org.objectweb.asm.Opcodes.ACC_PUBLIC | org.objectweb.asm.Opcodes.ACC_STATIC,
                "stay", "(Lt/Gun;)V", null, null);
        stay.visitCode();
        stay.visitVarInsn(org.objectweb.asm.Opcodes.ALOAD, 0);
        stay.visitInsn(org.objectweb.asm.Opcodes.DCONST_1);
        stay.visitVarInsn(org.objectweb.asm.Opcodes.ALOAD, 0);
        stay.visitFieldInsn(org.objectweb.asm.Opcodes.GETFIELD, "t/Gun", "aN", "D");
        stay.visitInsn(org.objectweb.asm.Opcodes.DCONST_0);
        stay.visitMethodInsn(org.objectweb.asm.Opcodes.INVOKEVIRTUAL, "t/Gun", "e", "(DDD)V", false);
        stay.visitInsn(org.objectweb.asm.Opcodes.RETURN);
        stay.visitMaxs(8, 1);
        stay.visitEnd();
        org.objectweb.asm.MethodVisitor ride = w.visitMethod(org.objectweb.asm.Opcodes.ACC_PUBLIC, "I", "()D", null, null);
        ride.visitCode();
        ride.visitLdcInsn(-0.5);
        ride.visitInsn(org.objectweb.asm.Opcodes.DRETURN);
        ride.visitMaxs(2, 1);
        ride.visitEnd();
        org.objectweb.asm.MethodVisitor sent = w.visitMethod(org.objectweb.asm.Opcodes.ACC_PUBLIC | org.objectweb.asm.Opcodes.ACC_STATIC,
                "sent", "(Lt/Gun;)V", null, null); // IC2's teleporter: 1.5 over the block it sends to, and the height on a mount
        sent.visitCode();
        sent.visitVarInsn(org.objectweb.asm.Opcodes.ALOAD, 0);
        sent.visitInsn(org.objectweb.asm.Opcodes.DCONST_1);
        sent.visitLdcInsn(101.5);
        sent.visitVarInsn(org.objectweb.asm.Opcodes.ALOAD, 0);
        sent.visitMethodInsn(org.objectweb.asm.Opcodes.INVOKEVIRTUAL, "t/Gun", "I", "()D", false);
        sent.visitInsn(org.objectweb.asm.Opcodes.DADD);
        sent.visitInsn(org.objectweb.asm.Opcodes.DCONST_0);
        sent.visitMethodInsn(org.objectweb.asm.Opcodes.INVOKEVIRTUAL, "t/Gun", "e", "(DDD)V", false);
        sent.visitInsn(org.objectweb.asm.Opcodes.RETURN);
        sent.visitMaxs(9, 1);
        sent.visitEnd();
        byte[] bytes = ModPlayerY.rewrite(w.toByteArray(), "aN", "bf", "w", "I",
                new HashSet<String>(java.util.Collections.singleton("e(DDD)V")));
        check(bytes != null, "a class reading y is rewritten");
        Class<?> gun = new ClassLoader(HostTests.class.getClassLoader()) {
            Class<?> load() {
                return defineClass("t.Gun", bytes, 0, bytes.length);
            }
        }.load();
        Object g = gun.getConstructor().newInstance();
        gun.getField("aN").setDouble(g, 64.0);
        java.lang.reflect.Method shot = gun.getMethod("shot", gun);
        try {
            check((Double) shot.invoke(null, g) == 65.88, "no host: the y as it is");
            ModPlayerY.guests = gun;
            check((Double) shot.invoke(null, g) == 64.0 + 1.62f + 1.88, "a guest's player: its y at its eyes");
            gun.getMethod("lift", gun).invoke(null, g);
            check(Math.abs(gun.getField("aN").getDouble(g) - 65.0) < 1e-9, "a write gives the feet back: one block up");
            gun.getMethod("stay", gun).invoke(null, g);
            check(Math.abs(gun.getField("set").getDouble(g) - 65.0) < 1e-9, "a setter given the read y keeps the guest in place");
            gun.getMethod("sent", gun).invoke(null, g);
            check(Math.abs(gun.getField("set").getDouble(g) - 101.0) < 1e-6, "sent on top of a block at 100, not into it: "
                    + gun.getField("set").getDouble(g));
        } finally {
            ModPlayerY.guests = null;
        }
    }

    /** A guest a mod's code moved a block or more is told its place; a push of less, or its own move, is not. */
    public static void testAGuestAModMovedIsToldItsPlaceOnce() {
        lazuria.multiplayer.rules.KnownPlace stood = new lazuria.multiplayer.rules.KnownPlace();
        check(!stood.moved(500, 64, 500), "a player just come in was moved by nobody");
        stood.at(0.5, 100, 0.5);
        check(!stood.moved(0.5, 100.4, 0.9), "a push is the client's to answer");
        check(stood.moved(10.5, 101, 0.5) && stood.moved(0.5, 101, 0.5), "a teleporter, and a leap straight up");
        stood.at(10.5, 101, 0.5);
        check(!stood.moved(10.5, 101, 0.5), "told once");
    }

    /**
     * Thaumcraft's portal places a guest by the setter that adds the eye offset itself: lowered as well, the guest came
     * out 1.62 under the floor and fell to its death. Each of the game's setters of a place and a look that adds the
     * offset takes the feet, and is not lowered; each that does not takes the eyes, and is.
     */
    public static void testASetterThatAddsTheEyeOffsetTakesTheFeet() throws Exception {
        org.objectweb.asm.tree.ClassNode entity = new org.objectweb.asm.tree.ClassNode();
        new org.objectweb.asm.ClassReader(lazuria.core.archive.Jars.read(java.nio.file.Paths.get(lazuria.tests.RunTests.inputs[3]))
                .get("sn.class")).accept(entity, 0);
        int seen = 0;
        for (org.objectweb.asm.tree.MethodNode method : entity.methods) {
            if (!method.desc.equals("(DDDFF)V")) {
                continue;
            }
            boolean adds = false;
            boolean sets = false;
            for (org.objectweb.asm.tree.AbstractInsnNode insn : method.instructions.toArray()) {
                if (insn instanceof org.objectweb.asm.tree.FieldInsnNode) {
                    String field = ((org.objectweb.asm.tree.FieldInsnNode) insn).name;
                    adds |= !sets && field.equals("bf");
                    sets |= insn.getOpcode() == org.objectweb.asm.Opcodes.PUTFIELD && field.equals("aN");
                }
            }
            if (sets) {
                seen++;
                check(ModPlayerY.takesEyes(method.name + method.desc) != adds, method.name + (adds ? " takes the feet"
                        : " takes the eyes"));
            }
        }
        check(seen == 2, "both setters of a place and a look were read: " + seen);
    }

    /** A player as the game measures it, for the test below: at its feet, but for a mod's question. */
    public static class Measured implements lazuria.multiplayer.modcode.ModPlayerSight.Body {
        public double y = 64.0;

        public double height(double from, Measured other) {
            if (from < 0.0) {
                throw new IllegalArgumentException("no answer");
            }
            return y - from + (other == null ? 0.0 : other.y);
        }

        @Override
        public double[] rise() {
            y += 1.62;
            return new double[] {64.0};
        }

        @Override
        public void stand(double[] feet) {
            y = feet[0];
        }
    }

    /**
     * Thaumcraft's wand of lightning casts its ray from {@code getPosition}: a guest's left from its feet and passed under
     * the tree it looked at. Each entity the game is asked about rises for the answer, and stands on its feet again.
     */
    public static void testAModAsksTheGameOfAGuestAsOfSinglePlayers() throws Exception {
        String measured = Measured.class.getName().replace('.', '/');
        org.objectweb.asm.ClassWriter w = new org.objectweb.asm.ClassWriter(org.objectweb.asm.ClassWriter.COMPUTE_MAXS);
        w.visit(org.objectweb.asm.Opcodes.V1_6, org.objectweb.asm.Opcodes.ACC_PUBLIC, "t/Ray", null, "java/lang/Object", null);
        org.objectweb.asm.MethodVisitor m = w.visitMethod(org.objectweb.asm.Opcodes.ACC_PUBLIC
                | org.objectweb.asm.Opcodes.ACC_STATIC, "cast", "(L" + measured + ";L" + measured + ";D)D", null, null);
        m.visitCode();
        m.visitVarInsn(org.objectweb.asm.Opcodes.ALOAD, 0);
        m.visitVarInsn(org.objectweb.asm.Opcodes.DLOAD, 2);
        m.visitVarInsn(org.objectweb.asm.Opcodes.ALOAD, 1);
        m.visitMethodInsn(org.objectweb.asm.Opcodes.INVOKEVIRTUAL, measured, "height", "(DL" + measured + ";)D", false);
        m.visitInsn(org.objectweb.asm.Opcodes.DRETURN);
        m.visitMaxs(0, 0);
        m.visitEnd();
        w.visitEnd();
        String asked = "height(DL" + measured + ";)D";
        byte[] bytes = lazuria.multiplayer.modcode.ModPlayerSight.rewrite(w.toByteArray(), java.util.Collections.singleton(asked));
        check(lazuria.multiplayer.modcode.ModPlayerSight.rewrite(w.toByteArray(), java.util.Collections.singleton("other()D"))
                == null, "a class that asks nothing of the kind is left as it is");
        Class<?> ray = new ClassLoader(HostTests.class.getClassLoader()) {
            Class<?> load() {
                return defineClass("t.Ray", bytes, 0, bytes.length);
            }
        }.load();
        java.lang.reflect.Method cast = ray.getMethod("cast", Measured.class, Measured.class, double.class);
        Measured a = new Measured();
        Measured b = new Measured();
        check(Math.abs((Double) cast.invoke(null, a, b, 1.0) - (65.62 - 1.0 + 65.62)) < 1e-9, "both are measured at their eyes");
        check(Math.abs((Double) cast.invoke(null, a, null, 1.0) - 64.62) < 1e-9, "none is no matter");
        check(a.y == 64.0 && b.y == 64.0, "and stand on their feet again");
        try {
            cast.invoke(null, a, b, -1.0);
            check(false, "a call that throws still throws");
        } catch (java.lang.reflect.InvocationTargetException thrown) {
            check(thrown.getCause() instanceof IllegalArgumentException, "with its own reason: " + thrown.getCause());
        }
        check(a.y == 64.0 && b.y == 64.0, "and nobody is left risen");
    }

    /**
     * The Aether's player base writes the worn accessories to {@code aether.dat} in the world's folder: with every
     * guest's save over the same file, a guest that came back wore nothing, or another guest's rings.
     */
    public static void testAPlayerBasesFileInTheWorldIsEachGuestsOwn() throws Exception {
        org.objectweb.asm.ClassWriter b = new org.objectweb.asm.ClassWriter(0);
        b.visit(org.objectweb.asm.Opcodes.V1_6, org.objectweb.asm.Opcodes.ACC_PUBLIC, "PlayerBase", null, "java/lang/Object", null);
        b.visitField(org.objectweb.asm.Opcodes.ACC_PUBLIC, "player", "Ljava/lang/String;", null, null).visitEnd();
        constructor(b, "java/lang/Object");
        org.objectweb.asm.ClassWriter w = new org.objectweb.asm.ClassWriter(0);
        w.visit(org.objectweb.asm.Opcodes.V1_6, org.objectweb.asm.Opcodes.ACC_PUBLIC, "Worn", null, "PlayerBase", null);
        constructor(w, "PlayerBase");
        org.objectweb.asm.MethodVisitor m = w.visitMethod(org.objectweb.asm.Opcodes.ACC_PUBLIC, "file",
                "(Ljava/io/File;)Ljava/io/File;", null, null);
        m.visitCode();
        m.visitTypeInsn(org.objectweb.asm.Opcodes.NEW, "java/io/File");
        m.visitInsn(org.objectweb.asm.Opcodes.DUP);
        m.visitVarInsn(org.objectweb.asm.Opcodes.ALOAD, 1);
        m.visitLdcInsn("aether.dat");
        m.visitMethodInsn(org.objectweb.asm.Opcodes.INVOKESPECIAL, "java/io/File", "<init>",
                "(Ljava/io/File;Ljava/lang/String;)V", false);
        m.visitInsn(org.objectweb.asm.Opcodes.ARETURN);
        m.visitMaxs(4, 2);
        m.visitEnd();
        byte[] base = b.toByteArray();
        byte[] worn = PlayerOwnFiles.rewrite(w.toByteArray(), "Ljava/lang/String;");
        check(worn != null, "a player base that names a file is rewritten");
        check(PlayerOwnFiles.rewrite(base, "Ljava/lang/String;") == null, "any other class is left as it is");
        Class<?> type = new ClassLoader(HostTests.class.getClassLoader()) {
            Class<?> load() {
                defineClass("PlayerBase", base, 0, base.length);
                return defineClass("Worn", worn, 0, worn.length);
            }
        }.load();
        java.lang.reflect.Method file = type.getMethod("file", java.io.File.class);
        java.io.File world = new java.io.File("world");
        Object ana = type.getConstructor().newInstance();
        type.getField("player").set(ana, "Ana");
        Object bia = type.getConstructor().newInstance();
        type.getField("player").set(bia, "Bia");
        check(file.invoke(ana, world).equals(new java.io.File(world, "aether.dat")), "no host: the world's file");
        PlayerOwnFiles.own = (player, shared) -> new java.io.File(new java.io.File(world, (String) player), shared.getName());
        try {
            check(file.invoke(ana, world).equals(new java.io.File("world/Ana/aether.dat")), "a guest's own file");
            check(!file.invoke(ana, world).equals(file.invoke(bia, world)), "no guest reads another guest's");
        } finally {
            PlayerOwnFiles.own = null;
        }
    }

    private static void constructor(org.objectweb.asm.ClassWriter w, String parent) {
        org.objectweb.asm.MethodVisitor c = w.visitMethod(org.objectweb.asm.Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        c.visitCode();
        c.visitVarInsn(org.objectweb.asm.Opcodes.ALOAD, 0);
        c.visitMethodInsn(org.objectweb.asm.Opcodes.INVOKESPECIAL, parent, "<init>", "()V", false);
        c.visitInsn(org.objectweb.asm.Opcodes.RETURN);
        c.visitMaxs(1, 1);
        c.visitEnd();
    }

    /**
     * NetherCraft's slime egg leaves from {@code y + eyes}: single player's player answers its eyes and 0.12,
     * a guest's player answered its eyes and the server's 1.62, so its egg left 1.5 higher and landed a cell
     * off (coverage row nethercraftv1-9b-i-31782). Its feet, {@code y - offset}, read as single player's too.
     */
    public static void testAModReadsAGuestsEyeHeightAsSinglePlayers() throws Exception {
        org.objectweb.asm.ClassWriter w = new org.objectweb.asm.ClassWriter(org.objectweb.asm.ClassWriter.COMPUTE_FRAMES);
        w.visit(org.objectweb.asm.Opcodes.V1_6, org.objectweb.asm.Opcodes.ACC_PUBLIC, "t/Egg", null, "java/lang/Object", null);
        w.visitField(org.objectweb.asm.Opcodes.ACC_PUBLIC, "aN", "D", null, null).visitEnd();
        w.visitField(org.objectweb.asm.Opcodes.ACC_PUBLIC, "bf", "F", null, null).visitEnd();
        org.objectweb.asm.MethodVisitor c = w.visitMethod(org.objectweb.asm.Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        c.visitCode();
        c.visitVarInsn(org.objectweb.asm.Opcodes.ALOAD, 0);
        c.visitMethodInsn(org.objectweb.asm.Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        c.visitInsn(org.objectweb.asm.Opcodes.RETURN);
        c.visitMaxs(1, 1);
        c.visitEnd();
        org.objectweb.asm.MethodVisitor eyes = w.visitMethod(org.objectweb.asm.Opcodes.ACC_PUBLIC, "w", "()F", null, null);
        eyes.visitCode();
        eyes.visitLdcInsn(1.62f); // the guest's own answer: the server's eyes above its feet
        eyes.visitInsn(org.objectweb.asm.Opcodes.FRETURN);
        eyes.visitMaxs(1, 1);
        eyes.visitEnd();
        org.objectweb.asm.MethodVisitor start = w.visitMethod(org.objectweb.asm.Opcodes.ACC_PUBLIC | org.objectweb.asm.Opcodes.ACC_STATIC,
                "start", "(Lt/Egg;)D", null, null);
        start.visitCode();
        start.visitVarInsn(org.objectweb.asm.Opcodes.ALOAD, 0);
        start.visitFieldInsn(org.objectweb.asm.Opcodes.GETFIELD, "t/Egg", "aN", "D");
        start.visitVarInsn(org.objectweb.asm.Opcodes.ALOAD, 0);
        start.visitMethodInsn(org.objectweb.asm.Opcodes.INVOKEVIRTUAL, "t/Egg", "w", "()F", false);
        start.visitInsn(org.objectweb.asm.Opcodes.F2D);
        start.visitInsn(org.objectweb.asm.Opcodes.DADD);
        start.visitInsn(org.objectweb.asm.Opcodes.DRETURN);
        start.visitMaxs(5, 1);
        start.visitEnd();
        org.objectweb.asm.MethodVisitor feet = w.visitMethod(org.objectweb.asm.Opcodes.ACC_PUBLIC | org.objectweb.asm.Opcodes.ACC_STATIC,
                "feet", "(Lt/Egg;)D", null, null);
        feet.visitCode();
        feet.visitVarInsn(org.objectweb.asm.Opcodes.ALOAD, 0);
        feet.visitFieldInsn(org.objectweb.asm.Opcodes.GETFIELD, "t/Egg", "aN", "D");
        feet.visitVarInsn(org.objectweb.asm.Opcodes.ALOAD, 0);
        feet.visitFieldInsn(org.objectweb.asm.Opcodes.GETFIELD, "t/Egg", "bf", "F");
        feet.visitInsn(org.objectweb.asm.Opcodes.F2D);
        feet.visitInsn(org.objectweb.asm.Opcodes.DSUB);
        feet.visitInsn(org.objectweb.asm.Opcodes.DRETURN);
        feet.visitMaxs(5, 1);
        feet.visitEnd();
        byte[] bytes = ModPlayerY.rewrite(w.toByteArray(), "aN", "bf", "w", "I", new HashSet<String>());
        check(bytes != null, "a class reading the eye height is rewritten");
        Class<?> egg = new ClassLoader(HostTests.class.getClassLoader()) {
            Class<?> load() {
                return defineClass("t.Egg", bytes, 0, bytes.length);
            }
        }.load();
        Object e = egg.getConstructor().newInstance();
        egg.getField("aN").setDouble(e, 64.0); // the guest's feet; its offset stays 0, as the server's player's
        java.lang.reflect.Method from = egg.getMethod("start", egg);
        java.lang.reflect.Method under = egg.getMethod("feet", egg);
        try {
            check((Double) from.invoke(null, e) == 64.0 + 1.62f, "no host: the server's eyes above the feet");
            check((Double) under.invoke(null, e) == 64.0, "no host: the offset as it is");
            ModPlayerY.guests = egg;
            // single player: y = feet + (double) 1.62f, eye height 0.12f
            check((Double) from.invoke(null, e) == 64.0 + 1.62f + 0.12f, "a guest's player: its egg leaves as single player's");
            check((Double) under.invoke(null, e) == 64.0 + 1.62f - 1.62f, "a guest's player: y - offset is its feet");
        } finally {
            ModPlayerY.guests = null;
        }
    }

    /**
     * One join in five to a StationAPI host stalled: Mini Multiplayer Patches replaces the connection's queues at the end of its
     * constructor, after the reader thread started, and the host built the connection when the guest's handshake was
     * already waiting, so the reader put it in the dropped queue and the host never answered. A held socket reads
     * nothing until the connection is built: the first packet reaches the queue the connection keeps.
     */
    public static void testAGuestsFirstPacketWaitsUntilItsConnectionIsBuilt() throws Throwable {
        java.net.InetAddress loopback = java.net.InetAddress.getLoopbackAddress();
        try (java.net.ServerSocket server = HeldSocket.server()) {
            server.bind(new java.net.InetSocketAddress(loopback, 0));
            try (java.net.Socket guest = new java.net.Socket(loopback, server.getLocalPort())) {
                guest.getOutputStream().write(2); // the handshake, waiting before the host builds the connection
                guest.getOutputStream().flush();
                try (java.net.Socket socket = server.accept()) {
                    QueueSwap connection = new QueueSwap(socket);
                    HeldSocket.markBuilt(socket, () -> 0);
                    connection.reader.join(5000);
                    check(connection.queue.contains(2), "the handshake reached the queue the connection kept: " + connection.queue);
                }
            }
        }
    }

    /**
     * A host logged nothing for a connection that never logged in (rule login.wait). Now it is dropped on
     * the tick after its 600 ticks, as the official login handler drops it, and both of its lines name it by the
     * address of the socket the host accepted, with the login's name once its login packet came.
     */
    public static void testALoginWaitIsDroppedAndLoggedAsTheOfficialServer() throws Throwable {
        java.net.InetAddress loopback = java.net.InetAddress.getByAddress(new byte[] {127, 0, 0, 1});
        String address;
        try (java.net.ServerSocket server = new java.net.ServerSocket(0, 1, loopback);
                java.net.Socket guest = new java.net.Socket(loopback, server.getLocalPort());
                java.net.Socket accepted = server.accept()) {
            address = String.valueOf(accepted.getRemoteSocketAddress());
            check(address.equals("/127.0.0.1:" + guest.getLocalPort()), "the accepted socket's address: " + address);
        }
        LoginWait wait = new LoginWait(address);
        for (int tick = 1; tick <= LoginWait.TICKS; tick++) {
            check(!wait.expired(), "tick " + tick + " still reads its packets");
        }
        check(wait.expired(), "the tick after its 600 drops it, reading nothing");
        check(!wait.expired(), "it is dropped once");
        check(wait.disconnecting("Took too long to log in").equals("Disconnecting " + address + ": Took too long to log in"),
                wait.disconnecting("Took too long to log in"));
        check(wait.lost().equals(address + " lost connection"), "a drop before the login packet: " + wait.lost());
        wait.named("bob");
        check(wait.lost().equals("bob [" + address + "] lost connection"), "after it: " + wait.lost());
        check(wait.disconnecting("Outdated client!").equals("Disconnecting bob [" + address + "]: Outdated client!"),
                wait.disconnecting("Outdated client!"));
    }

    /**
     * A guest whose furnace menu had 18 more slots than the host's clicked slot 56, and the host's handling threw
     * (rule menus.click-range). A click the menu code would read past its slots is caught before it runs and fails
     * with the list's index error; a click outside the window and a button that reads no slot still run.
     */
    public static void testAClickPastTheMenusSlotsFailsBeforeTheMenuRuns() {
        check(ClickRange.outside(56, 0, 39) && ClickRange.outside(39, 1, 39), "past the last slot, either button");
        check(ClickRange.outside(-1, 0, 39), "a negative index other than the window's outside");
        check(!ClickRange.outside(38, 0, 39) && !ClickRange.outside(0, 1, 39), "a slot of the menu runs");
        check(!ClickRange.outside(ClickRange.OUTSIDE_WINDOW, 0, 39), "a click outside the window drops the cursor");
        check(!ClickRange.outside(56, 2, 39), "another button reads no slot");
        check(ClickRange.error(56, 39).equals("java.lang.IndexOutOfBoundsException: Index 56 out of bounds for length 39"),
                ClickRange.error(56, 39));
    }

    public static void testAModsErrorInAGuestsActIsLeftAtThat() {
        java.util.List<String> log = new java.util.ArrayList<>();
        lazuria.multiplayer.modcode.ActFaults faults = new lazuria.multiplayer.modcode.ActFaults(log::add,
                name -> name.startsWith("mod."));
        NullPointerException error = new NullPointerException("no chunks");
        error.setStackTrace(new StackTraceElement[] {new StackTraceElement("fd", "c", "World.java", 1),
            new StackTraceElement("mod.Ship", "build", "Ship.java", 2), new StackTraceElement("host.Guest", "tick", "G", 3)});
        check(faults.left("Ann", "host.Guest", error) && faults.left("Ben", "host.Guest", error), "both guests stay");
        check(log.size() == 1 && log.get(0).startsWith("mod.Ship" + lazuria.multiplayer.modcode.ActFaults.MARK + "Ann: ")
                && log.get(0).contains("\n\tat mod.Ship.build"), "told once, with the mod and the stack: " + log);
        error.setStackTrace(new StackTraceElement[] {new StackTraceElement("fd", "c", "World.java", 1),
            new StackTraceElement("host.Guest", "tick", "G", 3), new StackTraceElement("mod.Loop", "run", "L", 4)});
        check(!faults.left("Ann", "host.Guest", error), "no mod ran in the act: as on the official server");
        check(!faults.left("Ann", "host.Guest", new OutOfMemoryError()), "nothing can go on");
    }

    public static void testWhatAClosingMenuDropsFallsOnce() {
        lazuria.multiplayer.rules.DroppedOnce once = new lazuria.multiplayer.rules.DroppedOnce();
        String stack = new String("stones");
        check(!once.fell(stack, 7) && !once.fell(stack, 7), "nothing closes: what is dropped falls");
        once.closing(8);
        check(!once.fell(stack, 8), "it falls out of the menu");
        once.closing(8);
        check(once.fell(stack, 8), "the menu closes again: it lies there");
        check(!once.fell(new String("stones"), 8), "another stack of the same falls");
        check(!once.fell(stack, 9), "picked up and dropped later, it falls");
    }

    /**
     * A stack moved with shift into a slot emptied that very tick was on the host and not on the guest's screen (rule
     * menus.crossed-move): the message that it was empty came after the move.
     */
    public static void testAMoveThatCrossesASlotsMessageIsFoundOut() {
        SlotsInFlight slots = new SlotsInFlight();
        slots.begin();
        slots.moved(36);
        check(!slots.crossed(0, 100), "nothing was told of");
        slots.told(0, 36, 100);
        check(slots.crossed(0, 100), "the slot was told of in the move's tick");
        slots.begin();
        slots.moved(20);
        check(slots.crossed(0, 100), "another slot too: the guest may have used it and the host not");
        check(!slots.crossed(0, 101), "a tick later only a slot the move changed counts");
        slots.moved(36);
        check(slots.crossed(0, 110), "its message may still be on its way");
        check(!slots.crossed(0, 111), "after half a second it is there");
        slots.told(0, 36, 200);
        check(!slots.crossed(5, 200), "another menu's messages are not this one's");
    }

    /**
     * A mixed host kicked a bot with "Internal server error" when its item count after a click walked the world's
     * block entities and an inventory read there added one (rule host.count-snapshot): the walk goes over a copy.
     */
    public static void testTheHostsItemCountWalksACopyOfTheWorldsLists() {
        List<Object> blockEntities = new ArrayList<>(java.util.Arrays.asList((Object) "chest", "furnace"));
        int walked = 0;
        for (Object be : ListSnapshot.taken(blockEntities)) {
            blockEntities.add("made by " + be);
            walked++;
        }
        check(walked == 2 && blockEntities.size() == 4, "the copy is walked whole; the list keeps what was added");
    }

    /**
     * A host logged "Kicky lost connection: Kicked by admin" for a kicked player, where the official server logs
     * nothing (rule guests.quit-line): its kick logs the player out with no line. A quit or a lost connection keeps
     * its line, with the connection's reason.
     */
    public static void testAKickedPlayerLeavesWithNoConsoleLine() {
        check(QuitLine.of("Kicky", "Kicked by admin", true) == null, "a console kick logs no line");
        check(QuitLine.of("Twin", "You logged in from another location", true) == null, "nor a second login's kick");
        check(QuitLine.of("Leaver", "disconnect.endOfStream", false).equals("Leaver lost connection: disconnect.endOfStream"),
                QuitLine.of("Leaver", "disconnect.endOfStream", false));
    }

    /**
     * An online-mode check whose answer has no line refused with "Failed to verify username!" on a host, where the
     * official verifier's comparison of that line throws and the refusal carries the error (rule login.name-check).
     */
    public static void testANameCheckEndsAsTheOfficialVerifier() {
        check(NameCheck.admits("YES") && !NameCheck.admits("NO") && !NameCheck.admits(""), "only YES admits");
        try {
            NameCheck.admits(null);
            check(false, "an answer with no line fails the check");
        } catch (NullPointerException error) {
            check(NameCheck.failedCheck(error).equals("Failed to verify username! [internal error java.lang.NullPointerException]"),
                    NameCheck.failedCheck(error));
        }
    }

    /** A connection whose constructor starts its reader, then has its queue replaced, as a mod's constructor code does. */
    private static final class QueueSwap {
        volatile List<Integer> queue = java.util.Collections.synchronizedList(new ArrayList<Integer>());
        final Thread reader;

        QueueSwap(java.net.Socket socket) throws java.io.IOException, InterruptedException {
            java.io.InputStream in = socket.getInputStream();
            reader = new Thread(() -> {
                try {
                    int packet = in.read();
                    queue.add(packet);
                } catch (java.io.IOException error) {
                    queue.add(-2);
                }
            });
            reader.start();
            Thread.sleep(200); // long enough for an unheld reader to take the waiting handshake
            queue = java.util.Collections.synchronizedList(new ArrayList<Integer>());
        }
    }

    private static void type(LineEditor e, String text) {
        for (char c : text.toCharArray()) {
            e.insert(c);
        }
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    /** A mod's part of a block entity, with a part of its own, each knowing the world. */
    private static final class Pipe {
        StringBuilder world;
        String name;
        Pipe transport;
        static Object shared;
    }

    /** BuildCraft makes its pipe anew as it reads the host's data and gives it no world: the one before it had one. */
    public static void testWhatHeldTheOldOneHoldsTheOneMadeInItsPlace() throws NoSuchFieldException {
        Pipe middle = new Pipe();
        Pipe beside = new Pipe();
        beside.transport = middle;
        Pipe apart = new Pipe();
        apart.transport = new Pipe();
        Pipe kept = apart.transport;
        Pipe now = new Pipe();
        for (Pipe one : new Pipe[] {beside, apart}) {
            RemadePart.follow(java.util.Arrays.asList(Pipe.class.getDeclaredField("name"),
                    Pipe.class.getDeclaredField("transport")), one, middle, now);
        }
        check(beside.transport == now, "the one that held it holds the new one");
        check(apart.transport == kept, "another's is left alone");
    }

    public static void testAClickThatDidMoreThanTheClientShowsIsTold() {
        lazuria.multiplayer.rules.ClickEffects click = new lazuria.multiplayer.rules.ClickEffects();
        click.begin(true, 2, false, 0);
        click.changed(2, 0, 50);
        check(click.untold().isEmpty(), "a stack laid in the clicked slot was seen already");
        click.changed(0, 40, 0);
        click.changed(1, 0, 60);
        check(click.untold().equals(java.util.Arrays.asList(2, 0, 1)), "a brew made of it is told: " + click.untold());
        click.begin(true, 12, true, 50);
        click.changed(12, 50, 0);
        click.changed(2, 0, 50);
        check(click.untold().isEmpty(), "a stack moved with shift was seen already");
        click.changed(1, 0, 60);
        check(click.untold().size() == 3, "what was made of it is told");
        click.begin(false, 2, false, 0);
        click.changed(0, 40, 0);
        check(click.untold().isEmpty(), "the game's own menus stay as the official server's");
    }

    /** Rule {@code blocks.quiet-mod-set}: a mod's call of the world's quiet setter goes to the host's, any other stays. */
    public static void testAModsQuietSetOfABlockIsTold() {
        org.objectweb.asm.ClassWriter w = new org.objectweb.asm.ClassWriter(org.objectweb.asm.ClassWriter.COMPUTE_MAXS);
        w.visit(org.objectweb.asm.Opcodes.V1_6, 1, "BlockHutTownHall", null, "java/lang/Object", null);
        org.objectweb.asm.MethodVisitor m = w.visitMethod(9, "c", "(Lfd;)V", null, null);
        m.visitCode();
        for (String[] call : new String[][] {{"fd", "c"}, {"fd", "f"}, {"fd", "e"}, {"other", "c"}}) {
            m.visitVarInsn(org.objectweb.asm.Opcodes.ALOAD, 0);
            for (int i = 0; i < 4; i++) {
                m.visitInsn(org.objectweb.asm.Opcodes.ICONST_1);
            }
            m.visitMethodInsn(org.objectweb.asm.Opcodes.INVOKEVIRTUAL, call[0], call[1], "(IIII)Z", false);
            m.visitInsn(org.objectweb.asm.Opcodes.POP);
        }
        m.visitInsn(org.objectweb.asm.Opcodes.RETURN);
        m.visitMaxs(0, 0);
        m.visitEnd();
        w.visitEnd();
        java.util.Map<String, String> quiet = new java.util.HashMap<>();
        quiet.put("c(IIII)Z", "set");
        quiet.put("e(IIII)Z", "setMetadata");
        byte[] bytes = lazuria.multiplayer.modcode.ModQuietSets.rewrite(w.toByteArray(), "fd", quiet);
        org.objectweb.asm.tree.ClassNode node = new org.objectweb.asm.tree.ClassNode();
        new org.objectweb.asm.ClassReader(bytes).accept(node, 0);
        StringBuilder calls = new StringBuilder();
        for (org.objectweb.asm.tree.AbstractInsnNode insn : node.methods.get(0).instructions.toArray()) {
            if (insn instanceof org.objectweb.asm.tree.MethodInsnNode) {
                org.objectweb.asm.tree.MethodInsnNode call = (org.objectweb.asm.tree.MethodInsnNode) insn;
                calls.append(call.owner.substring(call.owner.lastIndexOf('/') + 1)).append('.').append(call.name).append(' ');
            }
        }
        check(calls.toString().equals("ModQuietSets.set fd.f ModQuietSets.setMetadata other.c "), "the quiet ones alone: " + calls);
        check(lazuria.multiplayer.modcode.ModQuietSets.rewrite(bytes, "fd", quiet) == null, "nothing left to change");
    }

    /** Rule {@code players.use-entity}: a mill's vanes are in the open where its middle is in the axle. */
    public static void testAThingIsSeenByAnyPointOfItsBox() {
        double[] eye = {0.5, 1.6, 0.5};
        double[] mill = {-6.0, 1.0, 3.0, 7.0, 14.0, 4.0};
        List<double[]> points = lazuria.multiplayer.rules.SightPoints.of(eye, mill);
        double[] first = points.get(0);
        check(first[0] == 0.5 && first[1] == 1.6 && Math.abs(first[2] - 3.01) < 1.0E-9, "the nearest first: "
                + java.util.Arrays.toString(first));
        for (double[] point : points) {
            double far = Math.sqrt(Math.pow(point[0] - eye[0], 2) + Math.pow(point[1] - eye[1], 2) + Math.pow(point[2] - eye[2], 2));
            check(far < 6.0, "none out of reach: " + java.util.Arrays.toString(point));
        }
        check(points.size() == 2, "of a mill's others only the lower vane's foot is near enough: " + points.size());
        check(lazuria.multiplayer.rules.SightPoints.of(eye, new double[] {0.0, 1.0, 2.0, 1.0, 2.0, 3.0}).size() == 15,
                "a small thing's nearest point, eight corners and six faces");
        check(lazuria.multiplayer.rules.SightPoints.of(eye, new double[] {10.0, 1.0, 2.0, 11.0, 2.0, 3.0}).isEmpty(), "a far one's none");
    }

    /** Rule {@code entities.creature-state}: only what changed, and all of it where that alone would not do. */
    public static void testOfACreatureWhatChangedIsTold() {
        lazuria.multiplayer.rules.ToldThings told = new lazuria.multiplayer.rules.ToldThings();
        java.util.Map<String, byte[]> horse = new java.util.TreeMap<>();
        check(told.look(horse).isEmpty() && !told.tellsAll(), "of one that saves nothing, nothing");
        horse.put("Name", new byte[] {1});
        horse.put("Tamed", new byte[] {0});
        check(told.look(horse).size() == 2 && told.tellsAll(), "all at first");
        check(told.look(horse).isEmpty() && !told.tellsAll(), "nothing while it stays as it is");
        horse.put("Tamed", new byte[] {1});
        horse.put("Saddle", new byte[] {5});
        check(told.look(horse).toString().equals("[Saddle, Tamed]") && !told.tellsAll(), "the changed and the new alone");
        horse.remove("Saddle");
        check(told.look(horse).toString().equals("[Name, Tamed]") && told.tellsAll(), "all of it once one is saved no more");
        told.forget();
        check(told.look(horse).size() == 2 && told.tellsAll(), "all of it after a guest's act");
        horse.clear();
        check(told.look(horse).isEmpty() && told.tellsAll(), "and that nothing is left");
    }

    /** Rule {@code guest.block-resets}: the game's own walk over a village's blocks, as often as the host sends one. */
    public static void testManyPredictedBlocksDoNotHoldTheClient() {
        List<Object> village = new ArrayList<>();
        for (int i = 0; i < 40000; i++) {
            village.add(i);
        }
        java.util.LinkedList<Object> resets = new lazuria.multiplayer.rules.BlockResets(village);
        check(resets.add("last") && resets.size() == 40001 && resets.get(40000).equals("last"), "one more at its end");
        long started = System.nanoTime();
        for (int sent = 0; sent < 2000; sent++) {
            for (int i = 0; i < resets.size(); i++) {
                if (resets.get(i).equals(sent * 3)) {
                    resets.remove(i--);
                }
            }
        }
        check(resets.size() == 38001 && resets.get(0).equals(1), "each sent one is taken out: " + resets.size());
        check(System.nanoTime() - started < 20_000_000_000L, "the walks took " + (System.nanoTime() - started) / 1000000 + " ms");
        resets.clear();
        check(resets.isEmpty() && !resets.iterator().hasNext(), "none is left");
    }

    /** Rule {@code faults.tick-isolated}: a hundred ticks without it, told once, then tried again. */
    public static void testAMachineThatThrowsIsLeftOutForAWhile() {
        List<String> log = new ArrayList<>();
        java.util.Set<Object> gone = new java.util.HashSet<>();
        lazuria.multiplayer.modcode.TickFaults faults = new lazuria.multiplayer.modcode.TickFaults(log::add, gone::contains);
        int[] ran = {0};
        boolean[] works = {false};
        Object machine = new Object();
        for (long tick = 1; tick <= 250; tick++) {
            works[0] = tick > 150;
            faults.run(machine, () -> "the machine", tick, () -> {
                ran[0]++;
                if (!works[0]) {
                    throw new IllegalStateException("no chunks");
                }
            });
        }
        check(ran[0] == 2 + 50, "at tick 1, 101 and from 201 on: " + ran[0]);
        check(log.size() == 2 && log.get(0).startsWith("the machine" + lazuria.multiplayer.modcode.TickFaults.MARK
                + "java.lang.IllegalStateException: no chunks\n\tat ") && log.get(1).equals("the machine runs again"),
                "told once, and that it runs again: " + log);
        Object deep = "a machine without end";
        faults.run(deep, () -> "the deep one", 300, () -> {
            throw new StackOverflowError();
        });
        gone.add(deep);
        faults.run(machine, () -> "the machine", 500, () -> { });
        check(log.get(log.size() - 1).equals("the deep one is gone"), "told that it is gone: " + log);
        try {
            faults.run(machine, () -> "the machine", 501, () -> {
                throw new OutOfMemoryError();
            });
            check(false, "out of memory is not swallowed");
        } catch (OutOfMemoryError stops) {
            check(log.size() == 4, "and not told as a fault: " + log);
        }
    }

    public static void testAPartMadeAnewKeepsItsWorld() {
        Pipe old = new Pipe();
        old.world = new StringBuilder("world");
        old.name = "old";
        old.transport = new Pipe();
        old.transport.world = old.world;
        Pipe now = new Pipe();
        now.transport = new Pipe();
        RemadePart.keep(old, now, StringBuilder.class, 3);
        check(now.world == old.world && now.transport.world == old.world, "the pipe and its transport know the world");
        check(now.name == null, "nothing else of the old part is kept");
        Pipe other = new Pipe();
        other.world = new StringBuilder("its own");
        RemadePart.keep(old, other, StringBuilder.class, 3);
        check(other.world.toString().equals("its own"), "a part that has a world keeps it");
    }
}
