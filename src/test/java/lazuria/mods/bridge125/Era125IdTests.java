package lazuria.mods.bridge125;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.Set;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.TreeSet;
import lazuria.mods.bridge125.translate.ModTranslation;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * The numbers the bridge gives 1.2.5 blocks and items when several ecosystems share the game (docs/resolver/ids.md,
 * "Ids"): a new configuration number another ecosystem holds moves, a block asked beside the one before stays its
 * neighbour, a mod's own search for a free block sees the wide table, and a fixed item ask asks the bridge first.
 */
public final class Era125IdTests {
    private static final String SHARED = "lazuria.resolve.ids";

    private Era125IdTests() {
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    /** Rule {@code ids.era125-search}: a loop over the block table bounded by 255 reads the bridge's wide table. */
    public static void testASearchForAFreeBlockReadsTheWideTable() throws Exception {
        SortedMap<String, byte[]> classes = new TreeMap<>(Collections.singletonMap("BlockSearch.class", search()));
        Set<String> alone = calls(translate(classes), "BlockSearch", "up");
        String before = System.setProperty(SHARED, "resolver-ids.txt");
        try {
            ModTranslation.Result shared = translate(classes);
            check(shared.problems.isEmpty(), "nothing refused: " + shared.problems);
            check(calls(shared, "BlockSearch", "up").containsAll(java.util.Arrays.asList("Ids.searchTop",
                    "Ids.searchTable")), "the upward search: " + calls(shared, "BlockSearch", "up"));
            check(calls(shared, "BlockSearch", "down").containsAll(java.util.Arrays.asList("Ids.searchTop",
                    "Ids.searchTable")), "the downward search: " + calls(shared, "BlockSearch", "down"));
            check(calls(shared, "BlockSearch", "configured").contains("Ids.searchTable") && tableReads(shared,
                    "configured") == 1, "the configured number's own read keeps the game's table, the search reads"
                    + " the wide one: " + calls(shared, "BlockSearch", "configured"));
            check(calls(shared, "BlockSearch", "light").isEmpty(), "255 that bounds no loop stays: "
                    + calls(shared, "BlockSearch", "light"));
        } finally {
            restore(before);
        }
        check(!alone.contains("Ids.searchTop"), "alone the search stays the mod's: " + alone);
    }

    /** Rule {@code ids.era125-fixed}: an item constructor's fixed number asks the bridge first, only when shared. */
    public static void testAFixedItemAskAsksTheBridgeFirst() throws Exception {
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        w.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, "FixedItem", null, "yr", null);
        MethodVisitor init = w.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        init.visitVarInsn(Opcodes.ALOAD, 0);
        init.visitIntInsn(Opcodes.SIPUSH, 3809);
        init.visitMethodInsn(Opcodes.INVOKESPECIAL, "yr", "<init>", "(I)V", false);
        init.visitInsn(Opcodes.RETURN);
        init.visitMaxs(0, 0);
        w.visitEnd();
        SortedMap<String, byte[]> classes = new TreeMap<>(Collections.singletonMap("FixedItem.class", w.toByteArray()));
        check(!calls(translate(classes), "FixedItem", "<init>").contains("FixedIds.fixedItem"), "alone the ask stays");
        String before = System.setProperty(SHARED, "resolver-ids.txt");
        try {
            check(calls(translate(classes), "FixedItem", "<init>").contains("FixedIds.fixedItem"),
                    "shared, the ask goes to FixedIds.fixedItem: " + calls(translate(classes), "FixedItem", "<init>"));
        } finally {
            restore(before);
        }
    }

    /** Rule {@code ids.era125-own-file}: a new number of a mod's own file is a free one, and what the file keeps. */
    public static void testAModsOwnFileAsksForAFreeNumber() throws Exception {
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        w.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, "OwnProps", null, "java/lang/Object", null);
        w.visitField(Opcodes.ACC_PUBLIC, "kept", "I", null, null).visitEnd();
        MethodVisitor m = w.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        m.visitInsn(Opcodes.RETURN);
        m.visitMaxs(0, 0);
        m = w.visitMethod(Opcodes.ACC_PUBLIC, "keep", "(Ljava/lang/String;I)V", null, null);
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitVarInsn(Opcodes.ILOAD, 2);
        m.visitFieldInsn(Opcodes.PUTFIELD, "OwnProps", "kept", "I");
        m.visitInsn(Opcodes.RETURN);
        m.visitMaxs(0, 0);
        m = w.visitMethod(Opcodes.ACC_PUBLIC, "ask", "(Ljava/lang/String;I)I", null, null);
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitVarInsn(Opcodes.ALOAD, 1);
        m.visitVarInsn(Opcodes.ILOAD, 2);
        m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "OwnProps", "keep", "(Ljava/lang/String;I)V", false);
        m.visitVarInsn(Opcodes.ILOAD, 2);
        m.visitInsn(Opcodes.IRETURN);
        m.visitMaxs(0, 0);
        w.visitEnd();
        SortedMap<String, byte[]> classes = new TreeMap<>(Collections.singletonMap("OwnProps.class", w.toByteArray()));
        check(!calls(translate(classes), "OwnProps", "ask").contains("OwnFiles.number"), "alone the file's default stands");
        String before = System.setProperty(SHARED, "resolver-ids.txt");
        try {
            Class<?> type = Bridge125Tests.client(translate(classes).entries).loadClass("OwnProps");
            Object props = type.getConstructor().newInstance();
            java.lang.reflect.Method ask = type.getMethod("ask", String.class, int.class);
            int stone = (Integer) ask.invoke(props, "BlockStone", 1);
            check(stone > 96 && type.getField("kept").getInt(props) == stone, "a taken block number moves, and the file"
                    + " keeps the new one: " + stone + " " + type.getField("kept").getInt(props));
            check((Integer) ask.invoke(props, "BlockChest", 1) != stone, "the next block gets another");
            check((Integer) ask.invoke(props, "ChestGUI", 1) == 1, "a setting that is no block or item stays");
        } finally {
            restore(before);
        }
    }

    /** Rule {@code classes.era125-asked}: a moved mod finds its part by a built name, and is found by its simple name. */
    public static void testAMovedClassIsFoundByTheNameAModBuilds() throws Exception {
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        w.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, "era125/mod_Finder", null, "java/lang/Object", null);
        MethodVisitor find = w.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "find",
                "(Ljava/lang/String;)Ljava/lang/String;", null, null);
        find.visitVarInsn(Opcodes.ALOAD, 0);
        find.visitMethodInsn(Opcodes.INVOKESTATIC, "java/lang/Class", "forName", "(Ljava/lang/String;)Ljava/lang/Class;", false);
        find.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/Class", "getSimpleName", "()Ljava/lang/String;", false);
        find.visitInsn(Opcodes.ARETURN);
        find.visitMaxs(0, 0);
        w.visitEnd();
        ClassWriter part = new ClassWriter(0);
        part.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC, "era125/ic2/SubModule", null, "java/lang/Object", null);
        part.visitEnd();
        SortedMap<String, byte[]> classes = new TreeMap<>();
        classes.put("era125/mod_Finder.class", w.toByteArray());
        classes.put("era125/ic2/SubModule.class", part.toByteArray());
        String before = System.setProperty(SHARED, "resolver-ids.txt");
        try {
            ClassLoader game = Bridge125Tests.client(translate(classes).entries);
            java.lang.reflect.Method finder = game.loadClass("era125.mod_Finder").getMethod("find", String.class);
            check(finder.invoke(null, "ic2.SubModule").equals("SubModule"), "a built name finds the moved part");
            check(finder.invoke(null, "mod_Finder").equals("era125.mod_Finder"), "a moved mod says the name constants spell");
            check(finder.invoke(null, "java.util.List").equals("List"), "any other class answers as it did");
        } finally {
            restore(before);
        }
    }

    /**
     * Rule {@code ids.era125-choice}: alone a new item number stands as Forge's; shared, still and moving oil stay
     * neighbours where the asked numbers are taken (the windowless client cannot make the item table, so the item
     * search is proven by a mixed host).
     */
    public static void testANewNumberAvoidsTheNumbersOthersHold() throws Exception {
        ClassLoader game = Bridge125Tests.client(Collections.<String, byte[]>emptyMap());
        Class<?> type = game.loadClass("lazuria.mods.bridge125.api.forge.Configuration");
        Path file = Files.createTempDirectory("lazuria-ids125").resolve("config/Oil.cfg");
        Object alone = type.getConstructor(java.io.File.class).newInstance(file.toFile());
        check(value(type, alone, "getOrCreateIntProperty", "axe.id", "item", 2).equals("2"),
                "alone a taken item number stands, as Forge's");
        String before = System.setProperty(SHARED, "resolver-ids.txt");
        try {
            Object config = type.getConstructor(java.io.File.class).newInstance(file.toFile());
            check(value(type, config, "getOrCreateIntProperty", "display.corner", "item", 1).equals("1"),
                    "a setting among the item ids, on the iron pickaxe's number, is no item's");
            String still = value(type, config, "getOrCreateBlockIdProperty", "still.id", 1);
            String moving = value(type, config, "getOrCreateBlockIdProperty", "moving.id", 0);
            check(still.equals("254") && moving.equals("253"), "moving oil stays still oil's neighbour: " + still
                    + " " + moving);
            // Extra Bees: the hive's number is read, and its block made, before the next block is asked
            Object bees = type.getConstructor(java.io.File.class).newInstance(file.resolveSibling("Bees.cfg").toFile());
            String hive = value(type, bees, "getOrCreateBlockIdProperty", "hive", 4000);
            String machine = value(type, bees, "getOrCreateBlockIdProperty", "machine", 4001);
            check(value(type, bees, "getOrCreateBlockIdProperty", "hive", 4000).equals(hive),
                    "a number a mod has read stays its number: " + hive);
            check(Integer.parseInt(machine) == Integer.parseInt(hive) + 1, "the next ask is its neighbour: " + hive
                    + " " + machine);
            // Railcraft: the elevator's free default, 97, lies beside a block of the game's, which its next ask wants
            Object rails = type.getConstructor(java.io.File.class).newInstance(file.resolveSibling("Rails.cfg").toFile());
            String elevator = value(type, rails, "getOrCreateBlockIdProperty", "elevator", 97);
            String structure = value(type, rails, "getOrCreateBlockIdProperty", "structure", 96);
            check(value(type, rails, "getOrCreateBlockIdProperty", "elevator", 97).equals(elevator),
                    "a number given is not moved for the next ask: " + elevator);
            check(Integer.parseInt(structure) == Integer.parseInt(elevator) - 1, "and has room beside it: " + elevator
                    + " " + structure);
        } finally {
            restore(before);
        }
    }

    /** Rule {@code ids.era125-saved}: a mod put beside others takes no number they have saved from before. */
    public static void testAModAddedLaterLeavesSavedNumbersAlone() throws Exception {
        ClassLoader game = Bridge125Tests.client(Collections.<String, byte[]>emptyMap());
        Class<?> type = game.loadClass("lazuria.mods.bridge125.api.forge.Configuration");
        Path folder = Files.createTempDirectory("lazuria-ids125").resolve("config");
        Object first = type.getConstructor(java.io.File.class).newInstance(folder.resolve("Oil.cfg").toFile());
        check(value(type, first, "getOrCreateBlockIdProperty", "ore", 1).equals("255"), "a first start is Forge's");
        Path later = Files.createTempDirectory("lazuria-ids125").resolve("config");
        Files.createDirectories(later.resolve("rails"));
        Files.write(later.resolve("rails/rails.cfg"), java.util.Arrays.asList("# rails", "block {", "   block.detector=255",
                "   block.utility=254", "}", "item {", "   crowbar=253", "}"));
        Object added = type.getConstructor(java.io.File.class).newInstance(later.resolve("Oil.cfg").toFile());
        check(value(type, added, "getOrCreateBlockIdProperty", "ore", 1).equals("253"),
                "the rails keep the numbers of their blocks, an item's number is none");
        Object rails = type.getConstructor(java.io.File.class).newInstance(later.resolve("rails/rails.cfg").toFile());
        type.getMethod("load").invoke(rails);
        check(value(type, rails, "getOrCreateBlockIdProperty", "block.utility", 1).equals("254"), "and read them as ever");
    }

    /** Rule {@code ids.era125-choice}: in a wide table a taken number's block goes under Forge's 4096. */
    public static void testANewBlockStaysBelowForges4096() throws Exception {
        byte[] blocks = lazuria.core.archive.Jars.read(java.nio.file.Paths.get(lazuria.tests.RunTests.inputs[3])).get("uu.class");
        ClassLoader game = Bridge125Tests.client(Collections.singletonMap("uu.class",
                lazuria.mods.wideids.WideIdsTests.widened(blocks)));
        Class<?> type = game.loadClass("lazuria.mods.bridge125.api.forge.Configuration");
        Path file = Files.createTempDirectory("lazuria-ids125").resolve("config/Wood.cfg");
        Object alone = type.getConstructor(java.io.File.class).newInstance(file.toFile());
        check(value(type, alone, "getOrCreateBlockIdProperty", "wood", 1).equals("4095"), "alone the highest of Forge's");
        String before = System.setProperty(SHARED, "resolver-ids.txt");
        try {
            Object shared = type.getConstructor(java.io.File.class).newInstance(file.resolveSibling("Leaves.cfg").toFile());
            String leaves = value(type, shared, "getOrCreateBlockIdProperty", "leaves", 1);
            check(Integer.parseInt(leaves) < 4096 && Integer.parseInt(leaves) > 4000, "and beside others: " + leaves);
        } finally {
            restore(before);
        }
    }

    /**
     * Rule {@code ids.era125-vanilla}: a 1.2.5 game block built over another mod's block (ID Resolver hands a
     * game-package class its asked number) gives the number back and takes a free one; alone nothing is copied.
     */
    public static void testA125GameBlockBuiltOverAnotherModsBlockMoves() throws Exception {
        ClassLoader game = Bridge125Tests.client(Collections.<String, byte[]>emptyMap());
        Class<?> block = game.loadClass("uu");
        Class<?> material = game.loadClass("ln");
        Class<?> displaced = game.loadClass("lazuria.mods.bridge125.api.era.Displaced");
        java.lang.reflect.Method before = displaced.getDeclaredMethod("before", boolean.class);
        java.lang.reflect.Method move = displaced.getDeclaredMethod("move", Object.class);
        before.setAccessible(true);
        move.setAccessible(true);
        check(before.invoke(null, false) == null, "alone the tables are not copied");
        Object[] table = (Object[]) block.getField("m").get(null);
        Object held = table[1];
        Object stone = null;
        for (java.lang.reflect.Field f : material.getDeclaredFields()) {
            stone = stone == null && f.getType() == material ? f.get(null) : stone;
        }
        String property = System.setProperty(SHARED, "resolver-ids.txt");
        try {
            table[200] = held;
            Object tables = before.invoke(null, false);
            table[200] = null;
            java.lang.reflect.Constructor<?> make = block.getDeclaredConstructor(int.class, material);
            make.setAccessible(true);
            Object built = make.newInstance(200, stone);
            move.invoke(tables, built);
            int id = -1;
            for (int i = 0; i < table.length; i++) {
                id = table[i] == built ? i : id;
            }
            check(table[200] == held && id > 0 && id != 200, "the other mod keeps 200, the game block moves to " + id);
            table[id] = null;
        } catch (java.lang.reflect.InvocationTargetException error) {
            throw new AssertionError("the move: " + error.getCause(), error.getCause());
        } finally {
            table[200] = null;
            restore(property);
        }
    }

    /** {@code up(n)} searches n to 254, {@code down()} 255 to 20, {@code light()} answers 255 beside the table. */
    private static byte[] search() {
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS | ClassWriter.COMPUTE_FRAMES);
        w.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, "BlockSearch", null, "java/lang/Object", null);
        MethodVisitor up = w.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "up", "(I)I", null, null);
        loop(up, true);
        MethodVisitor down = w.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "down", "(I)I", null, null);
        loop(down, false);
        // RedPower's getBlockID: the configured number's own read first, then the search at another local
        MethodVisitor configured = w.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "configured", "(I)I", null,
                null);
        Label search = new Label();
        configured.visitFieldInsn(Opcodes.GETSTATIC, "pb", "m", "[Lpb;");
        configured.visitVarInsn(Opcodes.ILOAD, 0);
        configured.visitInsn(Opcodes.AALOAD);
        configured.visitJumpInsn(Opcodes.IFNONNULL, search);
        configured.visitVarInsn(Opcodes.ILOAD, 0);
        configured.visitInsn(Opcodes.IRETURN);
        configured.visitLabel(search);
        loop(configured, false);
        MethodVisitor light = w.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "light", "()I", null, null);
        light.visitFieldInsn(Opcodes.GETSTATIC, "pb", "m", "[Lpb;");
        light.visitInsn(Opcodes.ARRAYLENGTH);
        light.visitIntInsn(Opcodes.SIPUSH, 255);
        light.visitInsn(Opcodes.IAND);
        light.visitInsn(Opcodes.IRETURN);
        light.visitMaxs(0, 0);
        w.visitEnd();
        return w.toByteArray();
    }

    private static void loop(MethodVisitor m, boolean up) {
        Label test = new Label();
        Label next = new Label();
        Label none = new Label();
        if (up) {
            m.visitVarInsn(Opcodes.ILOAD, 0);
        } else {
            m.visitIntInsn(Opcodes.SIPUSH, 255);
        }
        m.visitVarInsn(Opcodes.ISTORE, 1);
        m.visitLabel(test);
        m.visitVarInsn(Opcodes.ILOAD, 1);
        if (up) {
            m.visitIntInsn(Opcodes.SIPUSH, 255);
            m.visitJumpInsn(Opcodes.IF_ICMPGE, none);
        } else {
            m.visitIntInsn(Opcodes.BIPUSH, 20);
            m.visitJumpInsn(Opcodes.IF_ICMPLT, none);
        }
        m.visitFieldInsn(Opcodes.GETSTATIC, "pb", "m", "[Lpb;");
        m.visitVarInsn(Opcodes.ILOAD, 1);
        m.visitInsn(Opcodes.AALOAD);
        m.visitJumpInsn(Opcodes.IFNONNULL, next);
        m.visitVarInsn(Opcodes.ILOAD, 1);
        m.visitInsn(Opcodes.IRETURN);
        m.visitLabel(next);
        m.visitIincInsn(1, up ? 1 : -1);
        m.visitJumpInsn(Opcodes.GOTO, test);
        m.visitLabel(none);
        m.visitInsn(Opcodes.ICONST_M1);
        m.visitInsn(Opcodes.IRETURN);
        m.visitMaxs(0, 0);
    }

    private static String value(Class<?> type, Object config, String method, Object... args) throws Exception {
        Class<?>[] shape = new Class<?>[args.length];
        for (int i = 0; i < args.length; i++) {
            shape[i] = args[i] instanceof Integer ? int.class : String.class;
        }
        Object property;
        try {
            property = type.getMethod(method, shape).invoke(config, args);
        } catch (java.lang.reflect.InvocationTargetException error) {
            java.io.StringWriter trace = new java.io.StringWriter();
            error.getCause().printStackTrace(new java.io.PrintWriter(trace));
            throw new AssertionError(method + " " + java.util.Arrays.toString(args) + ": " + trace, error.getCause());
        }
        return (String) property.getClass().getField("value").get(property);
    }

    /** A 1.2.5 mod put over another mod's item is named; its own made again, or one of the game's, is not. */
    public static void testAModPutOverAnothersItemIsNamed() throws Exception {
        java.lang.reflect.Method replaced = Bridge125Tests.client(Collections.<String, byte[]>emptyMap())
                .loadClass("lazuria.mods.bridge125.api.Mods").getDeclaredMethod("replaced", String.class, int.class,
                        Object.class, Object.class);
        replaced.setAccessible(true);
        Path folder = Files.createTempDirectory("lazuria-replaced");
        Path findings = Files.createFile(folder.resolve("resolver-findings.txt"));
        String before = System.setProperty(SHARED, folder.resolve("resolver-ids.txt").toString());
        try {
            replaced.invoke(null, "item", 396, "a bow", 1); // another mod's: named
            replaced.invoke(null, "item", 396, "a bow", "a bow of its own again");
            replaced.invoke(null, "item", 396, null, 1);
            replaced.invoke(null, "item", 257, "the game's pickaxe", 1);
            replaced.invoke(null, "block", 35, "the game's wool", 1);
        } finally {
            restore(before);
        }
        java.util.List<String> named = Files.readAllLines(findings);
        check(named.size() == 1 && named.get(0).startsWith("ids.replaced item 396: ")
                && named.get(0).endsWith("java.lang.Integer took the place of java.lang.String"), named.toString());
    }

    private static void restore(String before) {
        if (before == null) {
            System.clearProperty(SHARED);
        } else {
            System.setProperty(SHARED, before);
        }
    }

    /** The method's reads of a static array field (the game's block table, renamed). */
    private static int tableReads(ModTranslation.Result result, String method) {
        int n = 0;
        for (MethodNode m : Bridge125Tests.fullNode(result.entries.get("BlockSearch.class")).methods) {
            for (AbstractInsnNode insn : m.instructions) {
                n += m.name.equals(method) && insn.getOpcode() == Opcodes.GETSTATIC
                        && ((org.objectweb.asm.tree.FieldInsnNode) insn).desc.startsWith("[") ? 1 : 0;
            }
        }
        return n;
    }

    private static Set<String> calls(ModTranslation.Result result, String type, String method) {
        Set<String> out = new TreeSet<>();
        for (MethodNode m : Bridge125Tests.fullNode(result.entries.get(type + ".class")).methods) {
            for (AbstractInsnNode insn : m.instructions) {
                if (m.name.equals(method) && insn instanceof MethodInsnNode) {
                    MethodInsnNode call = (MethodInsnNode) insn;
                    out.add(call.owner.substring(call.owner.lastIndexOf('/') + 1) + "." + call.name);
                }
            }
        }
        return out;
    }

    private static ModTranslation.Result translate(SortedMap<String, byte[]> classes) throws Exception {
        return ModTranslation.translate(classes, Collections.<String>emptyList(), Bridge125Tests.tiny(),
                "clientOfficial", Bridge125Tests.mappings("clientOfficial"), Bridge125Tests.game("clientOfficial")::get,
                Bridge125Tests.api("clientOfficial")::get);
    }
}
