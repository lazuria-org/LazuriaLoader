package lazuria.mods.stationapi.compat;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lazuria.mods.stationapi.compat.blocks.ChunkReads;
import lazuria.mods.stationapi.compat.screens.AchievementPages;
import lazuria.mods.stationapi.compat.screens.CoveredButtons;
import lazuria.mods.stationapi.compat.screens.CreativeInventory;
import lazuria.mods.stationapi.compat.start.MissingSounds;
import lazuria.mods.stationapi.compat.textures.ClassicCells;
import lazuria.mods.stationapi.compat.textures.ClassicSprites;
import lazuria.mods.stationapi.compat.worlds.DimensionChoice;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * The owners' rules on small classes built here under the game's intermediary names: a jar-mod World's
 * own dimension choice gets the game's choice in front, in the shape StationAPI's mixins look for, and
 * still picks the copy's provider for every number while StationAPI holds none; a wide block id read goes
 * back to the game's one-byte read.
 */
public final class OwnerTests {
    private static final String WORLD = "net/minecraft/unmapped/C_64041439";
    private static final String PROPERTIES = "net/minecraft/unmapped/C_64676926";
    private static final String DIMENSION = "net/minecraft/unmapped/C_90532916";
    private static final String CHUNK = "net/minecraft/unmapped/C_14917579";

    private OwnerTests() {
    }

    /** Rule {@code textures.classic-sprites}: the classic indices end past the highest one ModLoader handed out. */
    public static void testClassicIndicesEndPastTheHighestHandedOut() throws Exception {
        ClassNode modLoader = new ClassNode();
        modLoader.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC, "ModLoader", null, "java/lang/Object", null);
        modLoader.fields.add(new FieldNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "usedTerrainSprites", "[Z", null,
                null));
        Class<?> type = define(modLoader).get("ModLoader");
        check(ClassicSprites.classicIndices(type.getClassLoader(), 0) == 256, "no table: the game's 256");
        boolean[] used = new boolean[1 << 20];
        used[3] = true;
        used[396] = true;
        type.getField("usedTerrainSprites").set(null, used);
        check(ClassicSprites.classicIndices(type.getClassLoader(), 0) == 397, "InfSprites' long table, used to 396");
        check(ClassicSprites.classicIndices(type.getClassLoader(), 1) == 256, "no item table: the game's 256");
    }

    /**
     * Rule {@code screens.new-world-buttons}: at the default window Hardcore's button lies over "Create New World" and
     * "Cancel", which a classic pack's world settings moved down; it moves beside "Options", and a free one stays.
     */
    public static void testAButtonOverCreateNewWorldMovesToAFreePlace() {
        List<int[]> places = new ArrayList<>();
        places.add(new int[] {59, 212, 150, 20}); // Create New World
        places.add(new int[] {113, 192, 200, 20}); // Survival
        places.add(new int[] {217, 212, 150, 20}); // Cancel
        places.add(new int[] {113, 216, 200, 20}); // Hardcore
        places.add(new int[] {113, 170, 200, 20}); // Options
        places.add(new int[] {60, 100, 20, 20}); // an icon's row holds none
        check(CoveredButtons.covers(places.get(3), places.subList(0, 3)), "the button covers none");
        check(!CoveredButtons.covers(places.get(2), places.subList(0, 2)), "a free button covers one");
        check(java.util.Arrays.equals(CoveredButtons.free(places, 3, 427), new int[] {317, 170, 98, 20}),
                "not the free place beside Options");
        check(java.util.Arrays.equals(CoveredButtons.free(places, 3, 400), new int[] {11, 170, 98, 20}),
                "a place off the screen");
        places.add(new int[] {89, 167, 20, 20});
        check(java.util.Arrays.equals(CoveredButtons.free(places, 3, 400), new int[] {11, 192, 98, 20}),
                "a place over another button");
        ClassNode screen = new ClassNode();
        screen.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC, CoveredButtons.SCREEN, null, "java/lang/Object", null);
        check(CoveredButtons.patch(write(screen)) == null, "a screen that draws nothing changed");
        MethodNode render = new MethodNode(Opcodes.ACC_PUBLIC, "m_93956703", "(IIF)V", null, null);
        render.instructions.add(new InsnNode(Opcodes.RETURN));
        screen.methods.add(render);
        ClassNode out = new ClassNode();
        new org.objectweb.asm.ClassReader(CoveredButtons.patch(write(screen))).accept(out, 0);
        check(((MethodInsnNode) out.methods.get(0).instructions.get(1)).name.equals("uncover"), "nobody asks");
    }

    /**
     * Rule {@code screens.creative-inventory}: Aether puts its inventory in the place of the game's, but not of the
     * one that shows BHCreative's creative list.
     */
    public static void testAethersInventoryWaitsForTheCreativeList() throws Exception {
        ClassNode aether = new ClassNode();
        aether.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC, "mod_Replacing", null, "java/lang/Object", null);
        check(CreativeInventory.patch(write(aether)) == null, "a class that replaces no screen changed");
        MethodNode tick = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "OnTickInGame", "(Ljava/lang/Object;)Z", null,
                null);
        tick.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        tick.instructions.add(new TypeInsnNode(Opcodes.INSTANCEOF, "net/minecraft/unmapped/C_85589673"));
        tick.instructions.add(new InsnNode(Opcodes.IRETURN));
        aether.methods.add(tick);
        ClassNode out = new ClassNode();
        new org.objectweb.asm.ClassReader(CreativeInventory.patch(write(aether))).accept(out, 0);
        check(((MethodInsnNode) out.methods.get(0).instructions.get(1)).name.equals("givesWay"), "nobody asks");

        ClassNode player = new ClassNode();
        player.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC, "Player", null, "java/lang/Object", null);
        player.fields.add(new FieldNode(Opcodes.ACC_PUBLIC, "creative", "Z", null, null));
        MethodNode creative = new MethodNode(Opcodes.ACC_PUBLIC, "creative_isCreative", "()Z", null, null);
        creative.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        creative.instructions.add(new FieldInsnNode(Opcodes.GETFIELD, "Player", "creative", "Z"));
        creative.instructions.add(new InsnNode(Opcodes.IRETURN));
        player.methods.add(creative);
        ClassNode game = new ClassNode();
        game.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC, "net/minecraft/client/Minecraft", null, "java/lang/Object", null);
        game.fields.add(new FieldNode(Opcodes.ACC_PUBLIC, "f_28396371", "LPlayer;", null, null));
        ClassNode screen = new ClassNode();
        screen.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC, "net/minecraft/unmapped/C_85740840", null, "java/lang/Object",
                null);
        screen.fields.add(new FieldNode(Opcodes.ACC_PUBLIC, "f_78495264", "Lnet/minecraft/client/Minecraft;", null,
                null));
        ClassNode inventory = new ClassNode();
        inventory.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC, "net/minecraft/unmapped/C_85589673", null, screen.name, null);
        inventory.fields.add(new FieldNode(Opcodes.ACC_PUBLIC, "creative_normalGUI", "Z", null, null));
        for (ClassNode each : new ClassNode[] {player, game, screen, inventory}) {
            MethodNode init = new MethodNode(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
            init.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
            init.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, each.superName, "<init>", "()V", false));
            init.instructions.add(new InsnNode(Opcodes.RETURN));
            each.methods.add(init);
        }
        Map<String, Class<?>> types = define(player, game, screen, inventory);
        Object open = types.get(inventory.name).getConstructor().newInstance();
        Object minecraft = types.get(game.name).getConstructor().newInstance();
        Object who = types.get("Player").getConstructor().newInstance();
        types.get(game.name).getField("f_28396371").set(minecraft, who);
        types.get(screen.name).getField("f_78495264").set(open, minecraft);
        check(CreativeInventory.givesWay(open), "Aether's inventory never comes");
        types.get("Player").getField("creative").set(who, true);
        check(!CreativeInventory.givesWay(open), "the creative list lost its screen");
        types.get(inventory.name).getField("creative_normalGUI").set(open, true);
        check(CreativeInventory.givesWay(open), "the inventory tab keeps the list");
        check(!CreativeInventory.givesWay("another screen") && !CreativeInventory.givesWay(null), "not an inventory");
    }

    /**
     * Rule {@code screens.halved-button}: "Options" and "Open to LAN", each a quarter of a row in a classic pack's pause
     * menu, become a half and a row of their own; two halves stay.
     */
    public static void testAHalfButtonCutInTwoIsWholeAgain() {
        List<int[]> places = new ArrayList<>();
        places.add(new int[] {113, 164, 200, 20}); // Save and quit to title
        places.add(new int[] {113, 140, 48, 20}); // Options
        places.add(new int[] {215, 140, 98, 20}); // Photo mode
        places.add(new int[] {164, 140, 48, 20}); // Open to LAN
        int[][] whole = CoveredButtons.whole(places, 1, 3, 240);
        check(whole != null && java.util.Arrays.equals(whole[0], new int[] {113, 140, 98, 20})
                && java.util.Arrays.equals(whole[1], new int[] {113, 188, 200, 20}), "the two quarters stayed");
        check(CoveredButtons.whole(places, 1, 3, 200) == null, "a row below the screen");
        places.set(1, new int[] {113, 140, 98, 20});
        check(CoveredButtons.whole(places, 1, 2, 240) == null, "a button of its own size moved");
    }

    /** Rule {@code resources.missing-sounds}: a sound without a file never reaches the manager; one with a file does. */
    public static void testASoundWithoutItsFileIsNotTaken() throws Exception {
        ClassNode manager = new ClassNode();
        manager.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC, MissingSounds.MANAGER, null, "java/lang/Object", null);
        check(MissingSounds.patch(write(manager)) == null, "a class that takes no sound changed");
        MethodNode take = new MethodNode(Opcodes.ACC_PUBLIC, "m_12345678", "(Ljava/lang/String;Ljava/io/File;)V", null,
                null);
        take.instructions.add(new InsnNode(Opcodes.RETURN));
        manager.methods.add(take);
        ClassNode out = new ClassNode();
        new org.objectweb.asm.ClassReader(MissingSounds.patch(write(manager))).accept(out, 0);
        check(((MethodInsnNode) out.methods.get(0).instructions.get(2)).name.equals("soundThere"), "nobody looks");
        java.io.File there = java.io.File.createTempFile("sound", ".ogg");
        check(MissingSounds.soundThere("random/explode1.ogg", there), "a file that is there was refused");
        java.nio.file.Files.delete(there.toPath());
        check(!MissingSounds.soundThere("random/explode.ogg", there), "a file that is not there was taken");
    }

    private static byte[] write(ClassNode node) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        node.accept(writer);
        return writer.toByteArray();
    }

    /** Rule {@code textures.classic-cells}: StationAPI's atlas reader asks the rule for its sources and sprites. */
    public static void testStationApiPlacesASpriteForEachClassicIndex() {
        ClassNode loader = new ClassNode();
        loader.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC, ClassicCells.LOADER, null, "java/lang/Object", null);
        MethodNode init = new MethodNode(Opcodes.ACC_PUBLIC, "<init>", "(Ljava/util/List;)V", null, null);
        init.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        init.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false));
        init.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        init.instructions.add(new VarInsnNode(Opcodes.ALOAD, 1));
        init.instructions.add(new org.objectweb.asm.tree.FieldInsnNode(Opcodes.PUTFIELD, ClassicCells.LOADER, "sources",
                "Ljava/util/List;"));
        init.instructions.add(new InsnNode(Opcodes.RETURN));
        loader.methods.add(init);
        ClassWriter half = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        loader.accept(half);
        check(ClassicCells.patch(half.toByteArray()) == null, "a reader without loadSources was patched");
        MethodNode load = new MethodNode(Opcodes.ACC_PUBLIC, "loadSources", "(Ljava/lang/Object;)Ljava/util/List;", null,
                null);
        load.instructions.add(new InsnNode(Opcodes.ACONST_NULL));
        load.instructions.add(new InsnNode(Opcodes.ARETURN));
        loader.methods.add(load);
        ClassWriter plain = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        loader.accept(plain);
        ClassNode patched = new ClassNode();
        new org.objectweb.asm.ClassReader(ClassicCells.patch(plain.toByteArray())).accept(patched, 0);
        java.util.List<String> calls = new java.util.ArrayList<>();
        for (MethodNode method : patched.methods) {
            for (org.objectweb.asm.tree.AbstractInsnNode insn : method.instructions.toArray()) {
                if (insn.getOpcode() == Opcodes.INVOKESTATIC) {
                    calls.add(((MethodInsnNode) insn).name);
                }
            }
        }
        check(calls.equals(java.util.Arrays.asList("sheetSources", "placedSprites")), "calls " + calls);
    }

    /** Rule {@code classes.achievements-owner}: a screen with Shockah's pages joins StationAPI's when it is made. */
    public static void testAnAchievementsScreenWithItsOwnPagesJoinsStationApisPages() {
        ClassNode screen = new ClassNode();
        screen.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC, AchievementPages.SCREEN, null, "java/lang/Object", null);
        MethodNode init = new MethodNode(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        init.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        init.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false));
        init.instructions.add(new InsnNode(Opcodes.RETURN));
        screen.methods.add(init);
        ClassWriter plain = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        screen.accept(plain);
        check(AchievementPages.patch(plain.toByteArray()) == null, "a screen without pages of its own was changed");
        MethodNode next = new MethodNode(Opcodes.ACC_PUBLIC, "next", "()V", null, null);
        next.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "SAPI", "acPageNext", "()V", false));
        next.instructions.add(new InsnNode(Opcodes.RETURN));
        screen.methods.add(next);
        ClassWriter paged = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        screen.accept(paged);
        ClassNode out = new ClassNode();
        new org.objectweb.asm.ClassReader(AchievementPages.patch(paged.toByteArray())).accept(out, 0);
        AbstractInsnNode first = out.methods.get(0).instructions.getFirst();
        check(first instanceof MethodInsnNode && ((MethodInsnNode) first).name.equals("joinStationPages"),
                "the constructor does not join StationAPI's pages first");
    }

    public static void testAWorldsOwnDimensionChoiceGetsTheGamesInFront() throws Exception {
        ClassNode world = world();
        check(DimensionChoice.patch(world), "the copy's choice was not given the game's");
        check(!DimensionChoice.patch(world), "the game's choice was put in front twice");
        List<Object> shape = new ArrayList<>();
        for (AbstractInsnNode insn : constructor(world).instructions) {
            if (insn.getOpcode() == Opcodes.ICONST_M1 || insn.getOpcode() == Opcodes.IF_ICMPNE) {
                shape.add(insn.getOpcode());
            } else if (insn instanceof MethodInsnNode) {
                shape.add(((MethodInsnNode) insn).name);
            }
        }
        check(shape.subList(0, 5).equals(java.util.Arrays.asList("<init>", "m_49268608", Opcodes.ICONST_M1, Opcodes.IF_ICMPNE,
                Opcodes.ICONST_M1)) && shape.get(5).equals("m_09825512"), "shape " + shape);
        Map<String, Class<?>> types = define(world, properties(), dimension(), plain(
                "net/minecraft/unmapped/C_08489468"));
        Class<?> type = types.get(WORLD);
        for (int number : new int[] {-1, 0, 3}) {
            Object properties = types.get(PROPERTIES).getConstructor(int.class).newInstance(number);
            type.getField("next").set(null, properties);
            Object made = type.getConstructors()[0].newInstance(null, "w", 0L, null);
            Object provider = type.getField("f_00524883").get(made);
            check(provider.getClass().getField("number").getInt(provider) == number, "dimension " + number
                    + " did not get the copy's provider");
        }
    }

    public static void testAWideBlockIdReadGoesBackToTheGamesRead() throws Exception {
        ClassNode reader = new ClassNode();
        reader.visit(Opcodes.V1_5, Opcodes.ACC_PUBLIC, "lazuria/test/Reader", null, "java/lang/Object", null);
        MethodNode read = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "read", "(L" + CHUNK + ";I)I", null,
                null);
        read.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        read.instructions.add(new VarInsnNode(Opcodes.ILOAD, 1));
        read.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "MangoBlockIds", "blockId", "(L" + CHUNK + ";I)I",
                false));
        read.instructions.add(new InsnNode(Opcodes.IRETURN));
        read.maxLocals = 2;
        read.maxStack = 2;
        reader.methods.add(read);
        check(ChunkReads.patch(reader) == 1, "the read was not rewritten");
        ClassNode chunk = plain(CHUNK);
        chunk.fields.add(new FieldNode(Opcodes.ACC_PUBLIC, "f_42859137", "[B", null, null));
        Map<String, Class<?>> types = define(reader, chunk);
        Object made = types.get(CHUNK).getConstructor().newInstance();
        types.get(CHUNK).getField("f_42859137").set(made, new byte[] {7, (byte) 200});
        check((Integer) types.get("lazuria/test/Reader").getMethod("read", types.get(CHUNK), int.class).invoke(null,
                made, 1) == 200, "the game's read does not give the byte");
    }

    /** A World whose constructor picks its provider as Shockah's Dimension API does, from a static field. */
    private static ClassNode world() {
        ClassNode node = plain(WORLD);
        node.fields.add(new FieldNode(Opcodes.ACC_PUBLIC, "f_00524883", "L" + DIMENSION + ";", null, null));
        node.fields.add(new FieldNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "next", "L" + PROPERTIES + ";", null,
                null));
        node.methods.clear();
        MethodNode init = new MethodNode(Opcodes.ACC_PUBLIC, "<init>", "(Lnet/minecraft/unmapped/C_08489468;"
                + "Ljava/lang/String;JL" + DIMENSION + ";)V", null, null);
        LabelNode none = new LabelNode();
        init.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        init.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false));
        init.instructions.add(new InsnNode(Opcodes.ICONST_0));
        init.instructions.add(new VarInsnNode(Opcodes.ISTORE, 6));
        init.instructions.add(new FieldInsnNode(Opcodes.GETSTATIC, WORLD, "next", "L" + PROPERTIES + ";"));
        init.instructions.add(new JumpInsnNode(Opcodes.IFNULL, none));
        init.instructions.add(new FieldInsnNode(Opcodes.GETSTATIC, WORLD, "next", "L" + PROPERTIES + ";"));
        init.instructions.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, PROPERTIES, "m_49268608", "()I", false));
        init.instructions.add(new VarInsnNode(Opcodes.ISTORE, 6));
        init.instructions.add(none);
        init.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        init.instructions.add(new TypeInsnNode(Opcodes.NEW, DIMENSION));
        init.instructions.add(new InsnNode(Opcodes.DUP));
        init.instructions.add(new VarInsnNode(Opcodes.ILOAD, 6));
        init.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, DIMENSION, "<init>", "(I)V", false));
        init.instructions.add(new FieldInsnNode(Opcodes.PUTFIELD, WORLD, "f_00524883", "L" + DIMENSION + ";"));
        init.instructions.add(new InsnNode(Opcodes.RETURN));
        init.maxLocals = 7;
        init.maxStack = 4;
        node.methods.add(init);
        return node;
    }

    private static MethodNode constructor(ClassNode node) {
        for (MethodNode method : node.methods) {
            if (method.name.equals("<init>")) {
                return method;
            }
        }
        throw new AssertionError("no constructor");
    }

    private static ClassNode plain(String name) {
        ClassNode node = new ClassNode();
        node.visit(Opcodes.V1_5, Opcodes.ACC_PUBLIC, name, null, "java/lang/Object", null);
        MethodNode init = new MethodNode(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        init.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        init.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false));
        init.instructions.add(new InsnNode(Opcodes.RETURN));
        init.maxLocals = 1;
        init.maxStack = 1;
        node.methods.add(init);
        return node;
    }

    /** World properties holding a saved dimension number. */
    private static ClassNode properties() {
        ClassNode node = holder(PROPERTIES);
        MethodNode read = new MethodNode(Opcodes.ACC_PUBLIC, "m_49268608", "()I", null, null);
        read.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        read.instructions.add(new FieldInsnNode(Opcodes.GETFIELD, PROPERTIES, "number", "I"));
        read.instructions.add(new InsnNode(Opcodes.IRETURN));
        read.maxLocals = 1;
        read.maxStack = 1;
        node.methods.add(read);
        return node;
    }

    /** A provider holding its number; the game's lookup gives 1000 more, so its provider is told apart. */
    private static ClassNode dimension() {
        ClassNode node = holder(DIMENSION);
        MethodNode lookup = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "m_09825512", "(I)L" + DIMENSION
                + ";", null, null);
        lookup.instructions.add(new TypeInsnNode(Opcodes.NEW, DIMENSION));
        lookup.instructions.add(new InsnNode(Opcodes.DUP));
        lookup.instructions.add(new VarInsnNode(Opcodes.ILOAD, 0));
        lookup.instructions.add(new IntInsnNode(Opcodes.SIPUSH, 1000));
        lookup.instructions.add(new InsnNode(Opcodes.IADD));
        lookup.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, DIMENSION, "<init>", "(I)V", false));
        lookup.instructions.add(new InsnNode(Opcodes.ARETURN));
        lookup.maxLocals = 1;
        lookup.maxStack = 4;
        node.methods.add(lookup);
        return node;
    }

    /** A class with a public int field {@code number} set by its constructor. */
    private static ClassNode holder(String name) {
        ClassNode node = plain(name);
        node.fields.add(new FieldNode(Opcodes.ACC_PUBLIC, "number", "I", null, null));
        MethodNode init = new MethodNode(Opcodes.ACC_PUBLIC, "<init>", "(I)V", null, null);
        init.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        init.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false));
        init.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        init.instructions.add(new VarInsnNode(Opcodes.ILOAD, 1));
        init.instructions.add(new FieldInsnNode(Opcodes.PUTFIELD, name, "number", "I"));
        init.instructions.add(new InsnNode(Opcodes.RETURN));
        init.maxLocals = 2;
        init.maxStack = 2;
        node.methods.add(init);
        return node;
    }

    private static Map<String, Class<?>> define(ClassNode... nodes) throws ClassNotFoundException {
        Map<String, byte[]> bytes = new HashMap<>();
        for (ClassNode node : nodes) {
            ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
            node.accept(writer);
            bytes.put(node.name.replace('/', '.'), writer.toByteArray());
        }
        ClassLoader loader = new ClassLoader(OwnerTests.class.getClassLoader()) {
            @Override
            protected Class<?> findClass(String name) throws ClassNotFoundException {
                byte[] each = bytes.get(name);
                if (each == null) {
                    throw new ClassNotFoundException(name);
                }
                return defineClass(name, each, 0, each.length);
            }
        };
        Map<String, Class<?>> out = new HashMap<>();
        for (ClassNode node : nodes) {
            out.put(node.name, loader.loadClass(node.name.replace('/', '.')));
        }
        return out;
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
