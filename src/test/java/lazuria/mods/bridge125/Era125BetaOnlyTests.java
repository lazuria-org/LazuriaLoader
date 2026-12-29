package lazuria.mods.bridge125;

import java.util.List;
import java.util.stream.Collectors;
import lazuria.mods.bridge125.translate.BetaStandIns;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;

/** What a 1.2.5 mod's own code hands out is Beta's while {@code bridge125.beta-only} is on ({@code BetaStandIns}). */
public final class Era125BetaOnlyTests {
    private Era125BetaOnlyTests() {
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    /** IC2 registers a furnace recipe for jungle wood by metadata, outside Beta's table by id. */
    public static void testTheFurnaceMakesNoJungleWood() throws Exception {
        ClassLoader game = Bridge125Tests.client(java.util.Collections.emptyMap());
        Bridge125Tests.Game beta = new Bridge125Tests.Game(Bridge125Tests.mappings("clientOfficial"), game);
        Class<?> smelting = game.loadClass("lazuria.mods.bridge125.api.era.Smelting");
        Class<?> stack = beta.type("C_88708284");
        beta.staticField("C_81592558", "f_44428008"); // Beta's blocks read the furnace table as they load
        Object manager = beta.method("C_13858042", "m_49255699", "()Lnet/minecraft/unmapped/C_13858042;").invoke(null);
        java.lang.reflect.Method add = smelting.getMethod("add", manager.getClass(), int.class, int.class, stack);
        java.lang.reflect.Method result = smelting.getMethod("result", manager.getClass(), stack);
        Object jungle = stack.getConstructor(int.class, int.class, int.class).newInstance(17, 1, 3);
        Object birch = stack.getConstructor(int.class, int.class, int.class).newInstance(17, 1, 2);
        Object wood = beta.stack(200, 1);
        add.invoke(null, manager, 200, 0, jungle);
        add.invoke(null, manager, 17, 3, wood);
        add.invoke(null, manager, 17, 2, wood);
        check(result.invoke(null, manager, wood) == jungle, "before closing off, the mod's own result");
        game.loadClass("lazuria.mods.bridge125.api.BetaContent").getMethod("closeOff").invoke(null);
        check(result.invoke(null, manager, wood) == null, "no jungle wood from the furnace");
        check(result.invoke(null, manager, jungle) != wood, "no recipe asking for jungle wood");
        check(result.invoke(null, manager, birch) == wood, "a recipe for another kind stays");
    }

    /** Iron over a stick to its right is one mod's tool, to its left another's: Beta gave the first for both. */
    public static void testARecipeIsNotHiddenByItsMirrorImage() {
        java.util.function.BiPredicate<String, String> same = String::equals;
        String[] right = {"iron", null, null, "stick"};
        String[] left = {null, "iron", "stick", null};
        check(lazuria.core.MirroredGrids.hides(left, right, 2, same), "one is the other's mirror image");
        check(!lazuria.core.MirroredGrids.hides(right, right, 2, same), "the same grid twice cannot be told apart");
        String[] even = {"iron", "iron", "stick", "stick"};
        check(!lazuria.core.MirroredGrids.hides(even, even, 2, same), "nor can one that is its own mirror image");
        String[] tall = {"iron", null, null, "stick", null, "stick"};
        check(!lazuria.core.MirroredGrids.hides(tall, right, 2, same), "another size is another recipe");
        check(!lazuria.core.MirroredGrids.hides(new String[] {null, "iron", null, null}, right, 2, same), "nor one with a cell less");
    }

    /**
     * Thaumcraft keeps its infusions in lists side by side: with six of them taken out of the ingredients alone, gold
     * and redstone made another recipe's runes, at another's cost.
     */
    public static void testARecipeLeavesEachOfItsTablesLists() {
        List<List<?>> table = new java.util.ArrayList<>();
        table.add(new java.util.ArrayList<>(java.util.Arrays.asList("rune", "extract", "seal")));
        table.add(new java.util.ArrayList<>(java.util.Arrays.asList("nugget", "bottle", "ingot")));
        table.add(new java.util.ArrayList<>(java.util.Arrays.asList(15, 250, 25)));
        check(lazuria.core.TableRows.aligned(table), "three lists of one length are one table");
        check(lazuria.core.TableRows.removeIf(table, "bottle"::equals) == 1, "one recipe names a bottle");
        check(table.toString().equals("[[rune, seal], [nugget, ingot], [15, 25]]"), "each keeps its own: " + table);
        table.get(1).remove(0);
        check(!lazuria.core.TableRows.aligned(table), "lists of two lengths are tables of their own");
    }

    /**
     * Railcraft's file names 4094 for its machines, where 1.2.5's nether brick had moved to: a rock crusher set down was
     * taken away as nether brick. One that moved and that nobody put a block on stays out.
     */
    private static java.util.Set<Integer> kept() {
        java.util.Map<Integer, Object> table = new java.util.HashMap<>();
        table.put(112, "nether brick, moved");
        table.put(4094, "rock crusher");
        table.put(4093, "mycelium, moved");
        java.util.Map<Object, Integer> made = new java.util.HashMap<>();
        made.put("nether brick", 4094);
        made.put("mycelium, moved", 4093);
        return lazuria.core.KeptOut.standing(made.keySet(), made::get, table::get);
    }

    public static void testAModsBlockOnANumberOfTheirsIsNotKeptOut() {
        check(kept().equals(java.util.Collections.singleton(4093)), "mycelium alone is out: " + kept());
    }

    /** Changing how a stone weathers leaves its name and the bridge's own block item in place. */
    public static void testAReplacementWithTheSameBlockItemStaysOut() throws Exception {
        ClassLoader game = Bridge125Tests.client(java.util.Collections.emptyMap());
        Bridge125Tests.Game beta = new Bridge125Tests.Game(Bridge125Tests.mappings("clientOfficial"), game);
        Object[] blocks = (Object[]) beta.staticField("C_81592558", "f_44428008");
        Object[] items = (Object[]) beta.staticField("C_98888256", "f_38445253");
        Class<?> vanilla = game.loadClass("lazuria.mods.bridge125.api.era.Vanilla");
        java.lang.reflect.Constructor<?> stone = blocks[1].getClass().getDeclaredConstructor(int.class, int.class);
        stone.setAccessible(true);
        vanilla.getMethod("created", Object.class).invoke(null, stone.newInstance(200, 1));
        blocks[200] = null;
        stone.newInstance(200, 1);
        check(((java.util.Set<?>) vanilla.getMethod("standing").invoke(null)).contains(200), "still the same stone");
        items[200] = null;
        check(((java.util.Set<?>) vanilla.getMethod("standing").invoke(null)).isEmpty(), "the block item left too");
    }

    public static void testAModsRecipeForABlockOnANumberOfTheirsStays() {
        List<List<?>> table = new java.util.ArrayList<>();
        table.add(new java.util.ArrayList<>(java.util.Arrays.asList(4094, 4093, 5)));
        table.add(new java.util.ArrayList<>(java.util.Arrays.asList("crusher", "mycelium", "planks")));
        check(lazuria.core.TableRows.removeIf(table, kept()::contains) == 1, "one recipe names mycelium");
        check(table.toString().equals("[[4094, 5], [crusher, planks]]"), "the crusher's stays: " + table);
    }

    /** An item's number, read as {@code yr.<field>.bQ}, once per name. */
    private static byte[] reads(String owner, String method, String... fields) {
        return type(owner, method, "()V", m -> {
            for (String field : fields) {
                m.visitFieldInsn(Opcodes.GETSTATIC, "yr", field, "Lyr;");
                m.visitFieldInsn(Opcodes.GETFIELD, "yr", "bQ", "I");
                m.visitInsn(Opcodes.POP);
            }
            m.visitInsn(Opcodes.RETURN);
        });
    }

    private static byte[] type(String owner, String method, String desc, java.util.function.Consumer<MethodVisitor> body) {
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        w.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, owner, null, "java/lang/Object", null);
        MethodVisitor m = w.visitMethod(Opcodes.ACC_PUBLIC, method, desc, null, null);
        m.visitCode();
        body.accept(m);
        m.visitMaxs(0, 0);
        m.visitEnd();
        w.visitEnd();
        return w.toByteArray();
    }

    /** The method's code, in 1.2.5's names, once the stand-ins are read. */
    private static List<AbstractInsnNode> swapped(byte[] bytes, boolean on) {
        boolean was = BetaStandIns.on;
        BetaStandIns.on = on;
        try {
            ClassNode node = new ClassNode();
            new ClassReader(bytes).accept(new BetaStandIns(node), 0);
            return java.util.Arrays.asList(node.methods.get(0).instructions.toArray());
        } finally {
            BetaStandIns.on = was;
        }
    }

    /** Dirt stands for mycelium by its own type too: named as 1.2.5's class it was not there, and no mushroom grew at a hive. */
    public static void testDirtStandsForMyceliumByItsOwnType() {
        String code = swapped(type("forestry/apiculture/FlowerProviderMushroom", "growFlower", "()I", m -> {
            m.visitFieldInsn(Opcodes.GETSTATIC, "pb", "by", "Lalr;");
            m.visitFieldInsn(Opcodes.GETFIELD, "alr", "bO", "I");
            m.visitInsn(Opcodes.IRETURN);
        }), true).stream().filter(i -> i instanceof FieldInsnNode).map(i -> ((FieldInsnNode) i).owner + "." + ((FieldInsnNode) i).name
                + ((FieldInsnNode) i).desc).collect(Collectors.joining(" "));
        check(code.equals("pb.vLpb; pb.bOI"), code);
    }

    private static List<String> fields(List<AbstractInsnNode> code) {
        return code.stream().filter(i -> i instanceof FieldInsnNode)
                .map(i -> ((FieldInsnNode) i).owner + "." + ((FieldInsnNode) i).name).collect(Collectors.toList());
    }

    /** What goes through all enchantments to offer some sees the mods' own, a look at one by its number sees each. */
    public static void testATableOffersNoEnchantmentOf125() {
        for (boolean on : new boolean[] {true, false}) {
            check(asks("TCEnchantmentHelper", "mapEnchantmentData", on).equals(on ? "[own]" : "[]"), "the offers, setting " + on);
            check(asks("TCEnchantmentHelper", "buildEnchantmentList", on).equals("[]"), "a look by number, setting " + on);
            check(asks("ic2/common/DataEncoder", "decode", on).equals("[]"), "another mod's look, setting " + on);
            check(asks("thaumcraft/machine/TileEnchanter", "onCraftMatrixChanged", on).equals(on ? "[level]" : "[]"),
                    "the three levels, setting " + on);
        }
    }

    /** Of all enchantments a table is left those out of its own archive: not the game's and not another mod's. */
    public static void testATableOffersItsOwnArchivesEnchantments() throws Exception {
        java.lang.reflect.Method of = Bridge125Tests.client(java.util.Collections.emptyMap())
                .loadClass("lazuria.mods.bridge125.api.BetaEnchantments").getDeclaredMethod("of", Object[].class, Class.class);
        of.setAccessible(true);
        Object own = new ClassNode();
        Object[] all = {own, "the game's", null, java.lang.reflect.Proxy.newProxyInstance(Era125BetaOnlyTests.class.getClassLoader(),
                new Class<?>[] {Runnable.class}, (proxy, method, args) -> null), own};
        Object[] left = (Object[]) of.invoke(null, all, ClassNode.class);
        check(left.length == 5 && left[0] == own && left[1] == null && left[2] == null && left[3] == null && left[4] == own,
                "its own, each at its number: " + java.util.Arrays.toString(left));
        check(all[1] != null, "the game's list stays as it is");
    }

    /** What a method that reads all enchantments and asks for a level asks the bridge. */
    private static String asks(String type, String name, boolean on) {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC, type, null, "java/lang/Object", null);
        MethodVisitor m = writer.visitMethod(Opcodes.ACC_PUBLIC, name, "(Lio;)V", null, null);
        m.visitFieldInsn(Opcodes.GETSTATIC, "jt", "a", "[Ljt;");
        m.visitInsn(Opcodes.POP);
        m.visitMethodInsn(Opcodes.INVOKESTATIC, type, "calcItemStackEnchantability", "()I", false);
        m.visitInsn(Opcodes.POP);
        m.visitInsn(Opcodes.RETURN);
        m.visitMaxs(2, 3);
        m.visitEnd();
        writer.visitEnd();
        boolean was = BetaStandIns.on;
        BetaStandIns.on = on;
        try {
            ClassNode node = new ClassNode();
            new ClassReader(writer.toByteArray()).accept(new lazuria.mods.bridge125.translate.OwnEnchantments(node), 0);
            return java.util.Arrays.stream(node.methods.get(0).instructions.toArray())
                    .filter(i -> i instanceof org.objectweb.asm.tree.MethodInsnNode
                            && ((org.objectweb.asm.tree.MethodInsnNode) i).owner.endsWith("/BetaEnchantments"))
                    .map(i -> ((org.objectweb.asm.tree.MethodInsnNode) i).name).collect(Collectors.toList()).toString();
        } finally {
            BetaStandIns.on = was;
        }
    }

    /** A scrap box reads the numbers of a bone and of cooked porkchop where it read rotten flesh and steak. */
    public static void testAScrapBoxGivesBetasFood() {
        byte[] box = reads("ic2/common/ItemScrapbox", "init", "bm", "bj", "n");
        check(fields(swapped(box, true)).equals(java.util.Arrays.asList("yr.aX", "yr.bQ", "yr.ar", "yr.bQ", "yr.n", "yr.bQ")),
                "a bone, cooked porkchop and the diamond it had: " + fields(swapped(box, true)));
        check(fields(swapped(box, false)).contains("yr.bm"), "left as it was with the setting off");
    }

    /**
     * Forestry's carpenter makes an ender pearl of the mesh bees give, and a case for its beealyzer of a pane of glass. The
     * pane is asked for and becomes glass; the pearl is made, and is not turned into a diamond: a recipe that makes one of
     * 1.2.5's own things goes ({@code BetaContent}).
     */
    public static void testWhatARecipeMakesIsNotGivenAStandIn() {
        byte[] carpenter = type("forestry/factory/MachineCarpenter", "initialize", "()V", m -> {
            for (String[] recipe : new String[][] {{"yr", "bn", "yr", "n"}, {"yr", "n", "pb", "bq"}}) {
                m.visitIntInsn(Opcodes.BIPUSH, 100);
                m.visitTypeInsn(Opcodes.NEW, "aan");
                m.visitInsn(Opcodes.DUP);
                m.visitFieldInsn(Opcodes.GETSTATIC, recipe[0], recipe[1], "L" + recipe[0] + ";");
                m.visitMethodInsn(Opcodes.INVOKESPECIAL, "aan", "<init>", "(L" + recipe[0] + ";)V", false);
                m.visitInsn(Opcodes.ICONST_1);
                m.visitTypeInsn(Opcodes.ANEWARRAY, "java/lang/Object");
                m.visitInsn(Opcodes.DUP);
                m.visitInsn(Opcodes.ICONST_0);
                m.visitTypeInsn(Opcodes.NEW, "aan");
                m.visitInsn(Opcodes.DUP);
                m.visitFieldInsn(Opcodes.GETSTATIC, recipe[2], recipe[3], "L" + recipe[2] + ";");
                m.visitMethodInsn(Opcodes.INVOKESPECIAL, "aan", "<init>", "(L" + recipe[2] + ";)V", false);
                m.visitInsn(Opcodes.AASTORE);
                m.visitMethodInsn(Opcodes.INVOKESTATIC, "Carpenter", "addRecipe", "(ILaan;[Ljava/lang/Object;)V", false);
            }
            m.visitInsn(Opcodes.RETURN);
        });
        check(fields(swapped(carpenter, true)).equals(java.util.Arrays.asList("yr.bn", "yr.n", "yr.n", "pb.M")),
                "the pearl it makes stays, the pane it asks for is glass: " + fields(swapped(carpenter, true)));
    }

    /** Thaumcraft's six extracts ask for a bucket of water where they asked for a bottle of it. */
    public static void testAnExtractIsMadeWithABucketOfWater() {
        byte[] infusing = type("thaumcraft/Config", "initInfusing", "()V", m -> {
            m.visitInsn(Opcodes.ICONST_1);
            m.visitTypeInsn(Opcodes.ANEWARRAY, "java/lang/Object");
            m.visitInsn(Opcodes.DUP);
            m.visitInsn(Opcodes.ICONST_0);
            m.visitFieldInsn(Opcodes.GETSTATIC, "yr", "bs", "Lei;"); // 1.2.5 declares its potion with a class of its own
            m.visitInsn(Opcodes.AASTORE);
            m.visitInsn(Opcodes.POP);
            m.visitInsn(Opcodes.RETURN);
        });
        FieldInsnNode bucket = (FieldInsnNode) swapped(infusing, true).stream().filter(i -> i instanceof FieldInsnNode)
                .findFirst().get();
        check((bucket.name + " " + bucket.desc).equals("ax Lyr;"), "a bucket of water, an item: " + bucket.name + bucket.desc);
        check(fields(swapped(infusing, false)).contains("yr.bs"), "left as it was with the setting off");
    }

    /** A collector makes glowstone of alchemical coal at once, and still turns blaze powder it is given into it. */
    public static void testACollectorSkipsBlazePowder() {
        byte[] collector = reads("ee/TileCollector2", "getNextFuel", "bw", "bw");
        check(fields(swapped(collector, true)).equals(java.util.Arrays.asList("pb.bd", "pb.bO", "yr.bw", "yr.bQ")),
                "the first is what it makes, the second what it meets: " + fields(swapped(collector, true)));
    }

    /** What an IC2 crop returns goes through the bridge, and does not with the setting off. */
    public static void testACropsGainIsAsked() {
        byte[] crop = type("ic2/common/CropAurelia", "getGain", "()Laan;", m -> {
            m.visitInsn(Opcodes.ACONST_NULL);
            m.visitInsn(Opcodes.ARETURN);
        });
        for (boolean on : new boolean[] {true, false}) {
            check(swapped(crop, on).stream().anyMatch(i -> i instanceof MethodInsnNode
                    && ((MethodInsnNode) i).owner.endsWith("BetaContent") && ((MethodInsnNode) i).name.equals("crop")) == on,
                    "a crop's gain is asked: " + on);
        }
    }

    /** The philosopher's essence makes a zombie where it made an enderman, and still knows an enderman it meets. */
    public static void testAnEssenceMakesBetasMobs() {
        List<String> types = swapped(type("ee/EntityPhilosopherEssence", "transmuteMob", "(Lnn;)V", m -> {
            m.visitVarInsn(Opcodes.ALOAD, 1);
            m.visitTypeInsn(Opcodes.INSTANCEOF, "jg");
            m.visitInsn(Opcodes.POP);
            m.visitTypeInsn(Opcodes.NEW, "jg");
            m.visitInsn(Opcodes.DUP);
            m.visitInsn(Opcodes.ACONST_NULL);
            m.visitMethodInsn(Opcodes.INVOKESPECIAL, "jg", "<init>", "(Lxd;)V", false);
            m.visitInsn(Opcodes.POP);
            m.visitInsn(Opcodes.RETURN);
        }), true).stream().filter(i -> i instanceof TypeInsnNode || i instanceof MethodInsnNode)
                .map(i -> i instanceof TypeInsnNode ? ((TypeInsnNode) i).desc : ((MethodInsnNode) i).owner)
                .collect(Collectors.toList());
        check(types.equals(java.util.Arrays.asList("jg", "ajg", "ajg")), "meets an enderman, makes a zombie: " + types);
    }
}
