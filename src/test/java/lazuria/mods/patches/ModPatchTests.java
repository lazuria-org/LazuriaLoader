package lazuria.mods.patches;

import java.io.InputStream;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import lazuria.api.Diagnostics;
import lazuria.api.Severity;

/** The per-mod patch base: version check by class bytes, one run per guest tick, off after a throw. */
public final class ModPatchTests {
    private static final String TARGET = "lazuria/mods/patches/ModPatchTests.class";

    private ModPatchTests() {
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    /** A patch that records the players it ran for, and throws for the player "bad". */
    private static final class Probe extends GuestTickPatch {
        final String hash;
        final List<Object> ran = new ArrayList<>();
        int bound;

        Probe(String hash) {
            this.hash = hash;
        }

        @Override
        public String id() {
            return "probe";
        }

        @Override
        protected Map<String, String> targets() {
            return Collections.singletonMap(TARGET, hash);
        }

        @Override
        protected String version() {
            return "probe 1.0";
        }

        @Override
        protected void bind(ClassLoader game) {
            bound++;
        }

        @Override
        protected void guestTick(Object player, Object minecraft) {
            if ("bad".equals(player)) {
                throw new IllegalStateException("bad player");
            }
            ran.add(player);
        }
    }

    private static List<String> attach(GuestTickPatch patch) {
        List<String> lines = new ArrayList<>();
        patch.diagnostics = new Diagnostics() {
            @Override
            public void log(Severity severity, String message) {
                lines.add(severity + " " + message);
            }

            @Override
            public void report(Severity severity, String code, String subject, String message) {
                lines.add(severity + " " + code + " " + message);
            }

            @Override
            public lazuria.api.LoaderException fatal(String code, String subject, String message) {
                return new lazuria.api.LoaderException(code, message);
            }
        };
        return lines;
    }

    private static String sha256() throws Exception {
        try (InputStream in = ModPatchTests.class.getClassLoader().getResourceAsStream(TARGET)) {
            StringBuilder hex = new StringBuilder();
            for (byte b : MessageDigest.getInstance("SHA-256").digest(readAll(in))) {
                hex.append(String.format("%02x", b));
            }
            return hex.toString();
        }
    }

    private static byte[] readAll(InputStream in) throws Exception {
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        byte[] buffer = new byte[4096];
        for (int n = in.read(buffer); n >= 0; n = in.read(buffer)) {
            out.write(buffer, 0, n);
        }
        return out.toByteArray();
    }

    public static void testAMatchingPatchRunsForEachGuestTick() throws Exception {
        Probe p = new Probe(sha256());
        List<String> lines = attach(p);
        ClassLoader game = ModPatchTests.class.getClassLoader();
        p.run("alice", null, game);
        p.run("bob", null, game);
        p.run("alice", null, game);
        check(p.ran.equals(java.util.Arrays.asList("alice", "bob", "alice")), "ran " + p.ran);
        check(p.bound == 1, "bound " + p.bound + " times");
        check(lines.size() == 1 && lines.get(0).contains("applies to probe 1.0"), "lines " + lines);
    }

    public static void testOtherBytesLeaveThePatchOffWithAWarning() throws Exception {
        Probe p = new Probe("0000");
        List<String> lines = attach(p);
        ClassLoader game = ModPatchTests.class.getClassLoader();
        p.run("alice", null, game);
        p.run("bob", null, game);
        check(p.ran.isEmpty() && p.bound == 0, "ran " + p.ran);
        check(lines.size() == 1 && lines.get(0).startsWith("WARNING mod-patch.version"), "lines " + lines);
    }

    public static void testAPatchThatThrowsIsTurnedOffAndReported() throws Exception {
        Probe p = new Probe(sha256());
        List<String> lines = attach(p);
        ClassLoader game = ModPatchTests.class.getClassLoader();
        p.run("alice", null, game);
        p.run("bad", null, game);
        p.run("alice", null, game);
        check(p.ran.equals(Collections.singletonList("alice")), "ran " + p.ran);
        check(lines.get(lines.size() - 1).startsWith("ERROR mod-patch.failed"), "lines " + lines);
    }

    /**
     * RedPower 1.2.5's item search, in its shape: the patched search returns the number it saves (the index less
     * 256), tells the bridge, and reads the bridge's item view; the configured number's check stays.
     */
    public static void testRedPowersItemSearchReturnsTheNumberItSaves() {
        String table = "[Lyr;";
        org.objectweb.asm.ClassWriter w = new org.objectweb.asm.ClassWriter(org.objectweb.asm.ClassWriter.COMPUTE_FRAMES
                | org.objectweb.asm.ClassWriter.COMPUTE_MAXS) {
            @Override
            protected String getCommonSuperClass(String a, String b) {
                return "java/lang/Object";
            }
        };
        w.visit(org.objectweb.asm.Opcodes.V1_6, org.objectweb.asm.Opcodes.ACC_PUBLIC, "eloraam/core/Config", null,
                "java/lang/Object", null);
        org.objectweb.asm.MethodVisitor m = w.visitMethod(org.objectweb.asm.Opcodes.ACC_PUBLIC
                | org.objectweb.asm.Opcodes.ACC_STATIC, "getItemID", "(Ljava/lang/String;)I", null, null);
        org.objectweb.asm.Label search = new org.objectweb.asm.Label();
        org.objectweb.asm.Label loop = new org.objectweb.asm.Label();
        org.objectweb.asm.Label next = new org.objectweb.asm.Label();
        m.visitInsn(org.objectweb.asm.Opcodes.ICONST_1);
        m.visitVarInsn(org.objectweb.asm.Opcodes.ISTORE, 1);
        m.visitFieldInsn(org.objectweb.asm.Opcodes.GETSTATIC, "yr", "e", table);
        m.visitIntInsn(org.objectweb.asm.Opcodes.SIPUSH, 256);
        m.visitVarInsn(org.objectweb.asm.Opcodes.ILOAD, 1);
        m.visitInsn(org.objectweb.asm.Opcodes.IADD);
        m.visitInsn(org.objectweb.asm.Opcodes.AALOAD);
        m.visitJumpInsn(org.objectweb.asm.Opcodes.IFNONNULL, search);
        m.visitVarInsn(org.objectweb.asm.Opcodes.ILOAD, 1);
        m.visitInsn(org.objectweb.asm.Opcodes.IRETURN);
        m.visitLabel(search);
        m.visitIntInsn(org.objectweb.asm.Opcodes.SIPUSH, 1024);
        m.visitVarInsn(org.objectweb.asm.Opcodes.ISTORE, 2);
        m.visitLabel(loop);
        m.visitFieldInsn(org.objectweb.asm.Opcodes.GETSTATIC, "yr", "e", table);
        m.visitVarInsn(org.objectweb.asm.Opcodes.ILOAD, 2);
        m.visitInsn(org.objectweb.asm.Opcodes.AALOAD);
        m.visitJumpInsn(org.objectweb.asm.Opcodes.IFNONNULL, next);
        m.visitInsn(org.objectweb.asm.Opcodes.ACONST_NULL);
        m.visitVarInsn(org.objectweb.asm.Opcodes.ALOAD, 0);
        m.visitVarInsn(org.objectweb.asm.Opcodes.ILOAD, 2);
        m.visitIntInsn(org.objectweb.asm.Opcodes.SIPUSH, 256);
        m.visitInsn(org.objectweb.asm.Opcodes.ISUB);
        m.visitMethodInsn(org.objectweb.asm.Opcodes.INVOKEVIRTUAL, "eloraam/core/TagFile", "addInt",
                "(Ljava/lang/String;I)V", false);
        m.visitVarInsn(org.objectweb.asm.Opcodes.ILOAD, 2);
        m.visitInsn(org.objectweb.asm.Opcodes.IRETURN);
        m.visitLabel(next);
        m.visitIincInsn(2, 1);
        m.visitJumpInsn(org.objectweb.asm.Opcodes.GOTO, loop);
        m.visitMaxs(0, 0);
        w.visitEnd();
        byte[] patched = lazuria.mods.patches.redpower.RedPowerItemIdsPatch.patch(w.toByteArray());
        check(patched != null, "the search is found");
        org.objectweb.asm.tree.ClassNode node = new org.objectweb.asm.tree.ClassNode();
        new org.objectweb.asm.ClassReader(patched).accept(node, 0);
        StringBuilder code = new StringBuilder();
        for (org.objectweb.asm.tree.AbstractInsnNode insn : node.methods.get(0).instructions) {
            if (insn instanceof org.objectweb.asm.tree.MethodInsnNode) {
                code.append(((org.objectweb.asm.tree.MethodInsnNode) insn).name).append(' ');
            } else if (insn instanceof org.objectweb.asm.tree.FieldInsnNode) {
                code.append("table ");
            } else if (insn.getOpcode() == org.objectweb.asm.Opcodes.IRETURN) {
                code.append("return ");
            } else if (insn.getOpcode() == org.objectweb.asm.Opcodes.ISUB) {
                code.append("less ");
            }
        }
        check(code.toString().equals("table return searchItems less addInt less configuredItem return "),
                "the configured check stays, the search reads the view and returns what it saves: " + code);
    }

    /** A mod's question whether a player holds a key asks for a host's guest first, then answers itself. */
    public static void testAGuestsKeysAnswerForIt() throws Exception {
        org.objectweb.asm.ClassWriter w = new org.objectweb.asm.ClassWriter(0);
        w.visit(org.objectweb.asm.Opcodes.V1_6, 1, "Keys", null, "java/lang/Object", null);
        for (String name : new String[] {"isAltKeyDown", "isBoostKeyDown", "isSneakKeyDown"}) {
            org.objectweb.asm.MethodVisitor m = w.visitMethod(9, name, "(LPlayer;)Z", null, null);
            m.visitCode();
            m.visitInsn(org.objectweb.asm.Opcodes.ICONST_0);
            m.visitInsn(org.objectweb.asm.Opcodes.IRETURN);
            m.visitMaxs(1, 1);
            m.visitEnd();
        }
        w.visitEnd();
        List<String> names = java.util.Arrays.asList("isAltKeyDown", "isBoostKeyDown");
        int[] found = new int[1];
        org.objectweb.asm.tree.ClassNode node = new org.objectweb.asm.tree.ClassNode();
        new org.objectweb.asm.ClassReader(KeyQuestions.open(w.toByteArray(), KeyQuestions.asks("ic2", names), names, found))
                .accept(node, 0);
        List<Object> asked = new ArrayList<>();
        for (org.objectweb.asm.tree.MethodNode m : node.methods) {
            new org.objectweb.asm.tree.analysis.Analyzer<>(new org.objectweb.asm.tree.analysis.BasicVerifier())
                    .analyze(node.name, m);
            for (org.objectweb.asm.tree.AbstractInsnNode insn : m.instructions) {
                if (insn instanceof org.objectweb.asm.tree.LdcInsnNode) {
                    asked.add(((org.objectweb.asm.tree.LdcInsnNode) insn).cst);
                }
            }
        }
        check(found[0] == 2 && asked.toString().equals("[ic2, 0, ic2, 0, ic2, 1, ic2, 1]"), "asked: " + asked);
    }

    /** A Logistics pipe destroyed before it had a router asks for one, as its other methods do. */
    public static void testAPipeWithNoRouterYetCanBeDestroyed() throws Exception {
        org.objectweb.asm.ClassWriter w = new org.objectweb.asm.ClassWriter(org.objectweb.asm.ClassWriter.COMPUTE_MAXS);
        w.visit(org.objectweb.asm.Opcodes.V1_6, 1, "Pipe", null, "java/lang/Object", null);
        w.visitField(1, "router", "Ljava/lang/StringBuilder;", null, null).visitEnd();
        String[][] methods = {{"<init>", "()V"}, {"getRouter", "()Ljava/lang/StringBuilder;"}, {"destroy", "()V"}};
        for (String[] method : methods) {
            org.objectweb.asm.MethodVisitor m = w.visitMethod(1, method[0], method[1], null, null);
            m.visitCode();
            m.visitVarInsn(25, 0);
            if (method[0].equals("<init>")) {
                m.visitMethodInsn(183, "java/lang/Object", "<init>", "()V", false);
                m.visitInsn(177);
            } else if (method[0].equals("getRouter")) {
                m.visitTypeInsn(187, "java/lang/StringBuilder");
                m.visitInsn(89);
                m.visitMethodInsn(183, "java/lang/StringBuilder", "<init>", "()V", false);
                m.visitFieldInsn(181, "Pipe", "router", "Ljava/lang/StringBuilder;");
                m.visitVarInsn(25, 0);
                m.visitFieldInsn(180, "Pipe", "router", "Ljava/lang/StringBuilder;");
                m.visitInsn(176);
            } else {
                m.visitFieldInsn(180, "Pipe", "router", "Ljava/lang/StringBuilder;");
                m.visitMethodInsn(182, "java/lang/StringBuilder", "length", "()I", false);
                m.visitInsn(87);
                m.visitInsn(177);
            }
            m.visitMaxs(0, 0);
            m.visitEnd();
        }
        w.visitEnd();
        byte[] patched = lazuria.mods.patches.logisticspipes.RouterPatch.patch(w.toByteArray());
        Object pipe = new ClassLoader(null) {
            Class<?> type() {
                return defineClass("Pipe", patched, 0, patched.length);
            }
        }.type().getConstructor().newInstance();
        pipe.getClass().getMethod("destroy").invoke(pipe); // threw a NullPointerException
        check(pipe.getClass().getField("router").get(pipe) != null, "the router it ended was made for it");
    }

    /** A worn item's tick reads a guest's motion between {@code lend} and {@code takeBack}, before each of its returns. */
    public static void testAWornItemReadsItsGuestsMotion() throws Exception {
        org.objectweb.asm.ClassWriter w = new org.objectweb.asm.ClassWriter(0);
        w.visit(org.objectweb.asm.Opcodes.V1_5, 1, "Boots", null, "java/lang/Object", null);
        org.objectweb.asm.MethodVisitor m = w.visitMethod(1, "onTick", "(LPlayer;LStack;)Z", null, null);
        org.objectweb.asm.Label none = new org.objectweb.asm.Label();
        m.visitCode();
        m.visitVarInsn(org.objectweb.asm.Opcodes.ALOAD, 2);
        m.visitJumpInsn(org.objectweb.asm.Opcodes.IFNULL, none);
        m.visitInsn(org.objectweb.asm.Opcodes.ICONST_1);
        m.visitInsn(org.objectweb.asm.Opcodes.IRETURN);
        m.visitLabel(none);
        m.visitInsn(org.objectweb.asm.Opcodes.ICONST_0);
        m.visitInsn(org.objectweb.asm.Opcodes.IRETURN);
        m.visitMaxs(1, 3);
        m.visitEnd();
        w.visitEnd();
        int[] found = new int[1];
        org.objectweb.asm.tree.ClassNode node = new org.objectweb.asm.tree.ClassNode();
        new org.objectweb.asm.ClassReader(WornMotion.wrap(w.toByteArray(), found)).accept(node, 0);
        List<String> calls = new ArrayList<>();
        for (org.objectweb.asm.tree.MethodNode method : node.methods) {
            new org.objectweb.asm.tree.analysis.Analyzer<>(new org.objectweb.asm.tree.analysis.BasicVerifier())
                    .analyze(node.name, method);
            for (org.objectweb.asm.tree.AbstractInsnNode insn : method.instructions) {
                if (insn instanceof org.objectweb.asm.tree.MethodInsnNode) {
                    calls.add(((org.objectweb.asm.tree.MethodInsnNode) insn).name);
                }
            }
        }
        check(found[0] == 1 && calls.equals(java.util.Arrays.asList("lend", "takeBack", "takeBack")), "" + calls);
    }

    /** What a machine is, is the server's to say; a machine's settings are a guest's within its reach. */
    public static void testARailcraftGuestSetsWhatItReachesAlone() throws Exception {
        byte[] machine = {1, 0, 1, 0, 0, 0, 7, 0, 0, 0, 64, 0, 0, 0, 9, 5};
        byte[] cart = {1, -1, 0, 0, 0, 0, 42, 5};
        List<String> asked = new ArrayList<>();
        check(railcraft(machine, asked, true) && asked.equals(java.util.Arrays.asList("0[7, 64, 9]")), "a machine: " + asked);
        check(!railcraft(machine, asked, false), "one out of reach stays as it is");
        asked.clear();
        check(railcraft(cart, asked, true) && asked.equals(java.util.Arrays.asList("-1[42]")), "a cart: " + asked);
        asked.clear();
        for (byte server : new byte[] {0, 2}) {
            machine[0] = server;
            check(!railcraft(machine, asked, true) && asked.isEmpty(), "the server's message " + server);
        }
    }

    private static boolean railcraft(byte[] message, List<String> asked, boolean reached) throws Exception {
        return lazuria.mods.patches.railcraft.RailcraftGuestsPatch.asks(new java.io.DataInputStream(
                new java.io.ByteArrayInputStream(message)), (dimension, place) -> {
                    asked.add(dimension + java.util.Arrays.toString(place));
                    return reached;
                });
    }

    /** A key's act is a hand's, a few in a tick's time at most; one guest's many are not another's. */
    public static void testAGuestsKeyActsAsOftenAsAHand() {
        Object eve = new Object();
        int acts = 0;
        for (int i = 0; i < 100; i++) {
            acts += lazuria.mods.patches.ee2.Ee2GuestKeysPatch.often(eve, 3, 1_000_000_000L + i) ? 0 : 1;
        }
        check(acts == 5, "a hundred at once: " + acts);
        check(!lazuria.mods.patches.ee2.Ee2GuestKeysPatch.often(eve, 5, 1_000_000_100L)
                && !lazuria.mods.patches.ee2.Ee2GuestKeysPatch.often(new Object(), 3, 1_000_000_100L), "another key, another guest");
        for (int tick = 1; tick < 100; tick++) {
            check(!lazuria.mods.patches.ee2.Ee2GuestKeysPatch.often(eve, 3, 1_000_000_100L + tick * 50_000_000L), "each tick once");
        }
    }
}
