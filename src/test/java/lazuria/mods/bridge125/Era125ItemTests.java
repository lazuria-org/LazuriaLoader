package lazuria.mods.bridge125;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Collections;
import java.util.Set;
import java.util.SortedMap;
import java.util.TreeMap;
import lazuria.mods.bridge125.jar125.Game125;
import lazuria.mods.bridge125.translate.ModTranslation;
import lazuria.mods.bridge125.translate.BlockEntityOverrides;
import lazuria.mods.bridge125.translate.SubtypeOverrides;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.analysis.Analyzer;
import org.objectweb.asm.tree.analysis.BasicVerifier;

/** 1.2.5 items as Beta's code that lists items asks them. */
public final class Era125ItemTests {
    private Era125ItemTests() {
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    /**
     * A 1.2.5 item whose sprite and name throw a plain runtime error for a damage it has no subtype for (Railcraft's
     * track: {@code Unknown Track Spec}) fails it with an index error, as Beta's dye does: How Many Items' damage walk
     * catches that and stops, where the plain error stopped the game on the first menu it opened.
     */
    public static void testAModItemFailsAnUnknownDamageAsBetasItemsDo() throws Exception {
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        w.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, "SpecItem", null, "yr", null);
        MethodVisitor init = w.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "(I)V", null, null);
        init.visitCode();
        init.visitVarInsn(Opcodes.ALOAD, 0);
        init.visitVarInsn(Opcodes.ILOAD, 1);
        init.visitMethodInsn(Opcodes.INVOKESPECIAL, "yr", "<init>", "(I)V", false);
        init.visitInsn(Opcodes.RETURN);
        init.visitMaxs(0, 0);
        init.visitEnd();
        for (String[] m : new String[][] {{"b", "(I)I"}, {"a", "(Laan;)Ljava/lang/String;"}}) {
            MethodVisitor own = w.visitMethod(Opcodes.ACC_PUBLIC, m[0], m[1], null, null);
            own.visitCode();
            own.visitTypeInsn(Opcodes.NEW, "java/lang/RuntimeException");
            own.visitInsn(Opcodes.DUP);
            own.visitLdcInsn("Unknown Track Spec = 28");
            own.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/RuntimeException", "<init>", "(Ljava/lang/String;)V", false);
            own.visitInsn(Opcodes.ATHROW);
            own.visitMaxs(0, 0);
            own.visitEnd();
        }
        w.visitEnd();
        SortedMap<String, byte[]> classes = new TreeMap<>();
        classes.put("SpecItem.class", w.toByteArray());
        ModTranslation.Result result = ModTranslation.translate(classes, Collections.emptyMap(),
                Collections.singletonList("SpecItem"), Bridge125Tests.tiny(), "clientOfficial",
                Bridge125Tests.mappings("clientOfficial"), Bridge125Tests.game("clientOfficial")::get,
                Bridge125Tests.api("clientOfficial")::get, Game125.of(StandIn125.jar()));
        check(result.problems.isEmpty(), "the item translates: " + result.problems);
        ClassNode node = Bridge125Tests.fullNode(result.entries.get("SpecItem.class"));
        int guarded = 0;
        for (MethodNode m : node.methods) {
            if (m.name.endsWith(SubtypeOverrides.SUFFIX) || !m.desc.equals("(I)I") && !m.desc.endsWith(")Ljava/lang/String;")) {
                continue;
            }
            guarded++;
            check(m.tryCatchBlocks.size() == 1 && "java/lang/RuntimeException".equals(m.tryCatchBlocks.get(0).type),
                    m.name + " catches the override's runtime errors");
            check(Era125EntityTests.calls(result, "SpecItem", m.name, m.desc).contains("Subtypes.asIndexError"),
                    m.name + " sends them through Subtypes.asIndexError");
            new Analyzer<>(new BasicVerifier()).analyze(node.name, m);
            check(node.methods.stream().anyMatch(o -> o.name.equals(m.name + SubtypeOverrides.SUFFIX) && o.desc.equals(m.desc)),
                    "the override moved to " + m.name + SubtypeOverrides.SUFFIX);
        }
        Class<?> subtypes = Bridge125Tests.client(Collections.emptyMap())
                .loadClass("lazuria.mods.bridge125.api.era.Subtypes");
        Method asIndex = subtypes.getMethod("asIndexError", Object.class, RuntimeException.class);
        RuntimeException plain = new RuntimeException("Unknown Track Spec = 28");
        RuntimeException error = (RuntimeException) asIndex.invoke(null, "track", plain);
        check(error instanceof IndexOutOfBoundsException && error.getCause() == plain, "fails as Beta's dye: " + error);
        NullPointerException none = new NullPointerException();
        check(asIndex.invoke(null, "track", none) == none, "a null-pointer error stays one");
        check(guarded == 2, "the sprite and the name are guarded: " + guarded);
    }

    /**
     * A 1.2.5 block that leaves its block entity to Forge's chunk in {@code onBlockAdded} and {@code onBlockRemoval}
     * (IC2's machines) still gets and loses it: each is followed by the bridge's, and so are Beta's own.
     */
    public static void testABlocksEntityComesAndGoesWithIt() throws Exception {
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        w.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER | Opcodes.ACC_ABSTRACT, "GhostBlock", null, "agy", null);
        for (String told : new String[] {"a", "b_"}) {
            MethodVisitor own = w.visitMethod(Opcodes.ACC_PUBLIC, told, "(Lxd;III)V", null, null);
            own.visitCode();
            own.visitInsn(Opcodes.RETURN);
            own.visitMaxs(0, 0);
            own.visitEnd();
        }
        w.visitEnd();
        SortedMap<String, byte[]> classes = new TreeMap<>();
        classes.put("GhostBlock.class", w.toByteArray());
        ModTranslation.Result result = ModTranslation.translate(classes, Collections.emptyMap(),
                Collections.singletonList("GhostBlock"), Bridge125Tests.tiny(), "clientOfficial",
                Bridge125Tests.mappings("clientOfficial"), Bridge125Tests.game("clientOfficial")::get,
                Bridge125Tests.api("clientOfficial")::get, Game125.of(StandIn125.jar()));
        check(result.problems.isEmpty(), "the block translates: " + result.problems);
        BlockEntityOverrides beta = new BlockEntityOverrides(Bridge125Tests.mappings("clientOfficial"));
        String block = beta.targets().iterator().next();
        ClassNode[] nodes = {Bridge125Tests.fullNode(result.entries.get("GhostBlock.class")),
            Bridge125Tests.fullNode(beta.transform(block, Bridge125Tests.game("clientOfficial").get(block)))};
        for (ClassNode node : nodes) {
            Set<String> told = new java.util.TreeSet<>();
            for (MethodNode m : node.methods) {
                new Analyzer<>(new BasicVerifier()).analyze(node.name, m);
                for (org.objectweb.asm.tree.AbstractInsnNode insn : m.instructions) {
                    if (insn instanceof org.objectweb.asm.tree.MethodInsnNode
                            && ((org.objectweb.asm.tree.MethodInsnNode) insn).owner.endsWith("/BlockEntityKeeper")) {
                        told.add(((org.objectweb.asm.tree.MethodInsnNode) insn).name);
                    }
                }
            }
            check(told.toString().equals("[added, replaced]"), node.name + " keeps its block entity: " + told);
        }
    }

    /**
     * A 1.2.5 screen sets {@code GuiContainer.itemRenderer} as well as reading it: Extra Bees' dictionary does as it
     * opens, where the bridge had the read only and the game stopped.
     */
    public static void testAModScreenSetsTheMenusItemRenderer() throws Exception {
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        w.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, "SetScreen", null, "java/lang/Object", null);
        MethodVisitor swap = w.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "swap", "(Ltw;)Ltw;", null, null);
        swap.visitCode();
        swap.visitVarInsn(Opcodes.ALOAD, 0);
        swap.visitFieldInsn(Opcodes.PUTSTATIC, "gb", "a", "Ltw;");
        swap.visitFieldInsn(Opcodes.GETSTATIC, "gb", "a", "Ltw;");
        swap.visitInsn(Opcodes.ARETURN);
        swap.visitMaxs(0, 0);
        swap.visitEnd();
        w.visitEnd();
        SortedMap<String, byte[]> classes = new TreeMap<>();
        classes.put("SetScreen.class", w.toByteArray());
        ModTranslation.Result result = ModTranslation.translate(classes, Collections.emptyMap(),
                Collections.singletonList("SetScreen"), Bridge125Tests.tiny(), "clientOfficial",
                Bridge125Tests.mappings("clientOfficial"), Bridge125Tests.game("clientOfficial")::get,
                Bridge125Tests.api("clientOfficial")::get, Game125.of(StandIn125.jar()));
        check(result.problems.isEmpty(), "the screen translates: " + result.problems);
        int bridged = 0;
        for (MethodNode m : Bridge125Tests.fullNode(result.entries.get("SetScreen.class")).methods) {
            for (AbstractInsnNode insn : m.instructions) {
                if (insn instanceof MethodInsnNode) {
                    MethodInsnNode call = (MethodInsnNode) insn;
                    byte[] helper = Bridge125Tests.api("clientOfficial").get(call.owner);
                    check(helper != null && Bridge125Tests.fullNode(helper).methods.stream()
                            .anyMatch(o -> o.name.equals(call.name) && o.desc.equals(call.desc)),
                            "the bridge has " + call.owner + "." + call.name + call.desc);
                    bridged++;
                }
            }
        }
        check(bridged == 2, "both the write and the read go to the bridge: " + bridged);
    }

    /**
     * A 1.2.5 TileEntity renderer that binds its texture before the first world frame binds nothing: Extra Bees draws
     * its machines' items with one, and Beta's threw as a player with one in the hotbar joined.
     */
    public static void testARendererBindsNothingBeforeTheFirstWorldFrame() throws Exception {
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        w.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, "EarlyRenderer", null, "aar", null);
        MethodVisitor init = w.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        init.visitCode();
        init.visitVarInsn(Opcodes.ALOAD, 0);
        init.visitMethodInsn(Opcodes.INVOKESPECIAL, "aar", "<init>", "()V", false);
        init.visitInsn(Opcodes.RETURN);
        init.visitMaxs(0, 0);
        init.visitEnd();
        MethodVisitor draw = w.visitMethod(Opcodes.ACC_PUBLIC, "draw", "()V", null, null);
        draw.visitCode();
        draw.visitVarInsn(Opcodes.ALOAD, 0);
        draw.visitLdcInsn("/gfx/machine.png");
        draw.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "EarlyRenderer", "a", "(Ljava/lang/String;)V", false);
        draw.visitInsn(Opcodes.RETURN);
        draw.visitMaxs(0, 0);
        draw.visitEnd();
        MethodVisitor tile = w.visitMethod(Opcodes.ACC_PUBLIC, "a", "(Lkw;DDDF)V", null, null);
        tile.visitCode();
        tile.visitInsn(Opcodes.RETURN);
        tile.visitMaxs(0, 0);
        tile.visitEnd();
        w.visitEnd();
        SortedMap<String, byte[]> classes = new TreeMap<>();
        classes.put("EarlyRenderer.class", w.toByteArray());
        ModTranslation.Result result = ModTranslation.translate(classes, Collections.emptyMap(),
                Collections.singletonList("EarlyRenderer"), Bridge125Tests.tiny(), "clientOfficial",
                Bridge125Tests.mappings("clientOfficial"), Bridge125Tests.game("clientOfficial")::get,
                Bridge125Tests.api("clientOfficial")::get, Game125.of(StandIn125.jar()));
        check(result.problems.isEmpty(), "the renderer translates: " + result.problems);
        ClassLoader game = Bridge125Tests.client(result.entries);
        Object renderer = game.loadClass("EarlyRenderer").getConstructor().newInstance();
        renderer.getClass().getMethod("draw").invoke(renderer);
    }

    /**
     * The stand-in for a screen's null menu stays open: 1.2.5's player closes a menu that answers it is out of reach,
     * never a null one, and the host closed Extra Bees' databank on a guest a tick after it opened.
     */
    /** An item picked off the ground keeps its tag, and joins only a stack of the same one: a bee lost its genes so. */
    public static void testAnItemPickedUpKeepsItsTag() throws Exception {
        ClassLoader game = Bridge125Tests.client(Collections.emptyMap());
        Bridge125Tests.Game beta = new Bridge125Tests.Game(Bridge125Tests.mappings("clientOfficial"), game);
        beta.staticField("C_81592558", "f_44428008"); // the game's blocks are made before its items, as it starts
        Class<?> stack = beta.type("C_88708284");
        Class<?> compound = beta.type("C_74087615");
        Class<?> tags = game.loadClass("lazuria.mods.bridge125.api.era.ItemStacks");
        Method set = tags.getMethod("setNbt", stack, compound);
        Method equal = tags.getMethod("tagsEqual", stack, stack);
        Object inventory = beta.type("C_87542771").getConstructors()[0].newInstance((Object) null);
        Method add = beta.method("C_87542771", "m_21544200", "(Lnet/minecraft/unmapped/C_88708284;)Z");
        Object genes = compound.getConstructor().newInstance();
        Object[] picked = {beta.stack(4, 8), beta.stack(4, 5), beta.stack(4, 3)};
        set.invoke(null, picked[0], genes);
        set.invoke(null, picked[2], compound.getConstructor().newInstance());
        Object tagged = beta.stack(4, 1);
        set.invoke(null, tagged, genes);
        Object plain = beta.stack(4, 1);
        for (Object item : picked) {
            check((Boolean) add.invoke(inventory, item), "picked up");
        }
        int withTag = 0;
        int without = 0;
        for (java.lang.reflect.Field field : inventory.getClass().getDeclaredFields()) {
            if (field.getType().isArray() && field.getType().getComponentType() == stack) {
                field.setAccessible(true);
                for (Object held : (Object[]) field.get(inventory)) {
                    int size = held == null ? 0 : beta.sizeOf(held);
                    withTag += held != null && (Boolean) equal.invoke(null, held, tagged) ? size : 0;
                    without += held != null && (Boolean) equal.invoke(null, held, plain) ? size : 0;
                }
            }
        }
        check(withTag == 11 && without == 5, "11 of the tagged and 5 of the plain, apart: " + withTag + " and " + without);
    }

    public static void testAStandInMenuStaysOpen() throws Exception {
        ClassLoader game = Bridge125Tests.client(Collections.emptyMap());
        Bridge125Tests.Game beta = new Bridge125Tests.Game(Bridge125Tests.mappings("clientOfficial"), game);
        Class<?> guis = game.loadClass("lazuria.mods.bridge125.api.era.Guis");
        Method made = Arrays.stream(guis.getMethods()).filter(m -> m.getName().equals("standIn")).findFirst().get();
        Object menu = made.invoke(null, (Object) null);
        Class<?> player = beta.type("C_40996800");
        int asked = 0;
        for (Method m : menu.getClass().getDeclaredMethods()) {
            if (m.getReturnType() == boolean.class && Arrays.equals(m.getParameterTypes(), new Class<?>[] {player})) {
                m.setAccessible(true);
                check((Boolean) m.invoke(menu, (Object) null), "the stand-in is in reach of its player");
                asked++;
            }
        }
        check(asked == 1, "the stand-in answers whether it is in reach: " + asked);
    }

    /** A class of a mod's own that is not public, as RedPower's view of the world a moving frame carries. */
    private static final class Carried {
        public int light(int least) {
            return least + 1;
        }
    }

    /** Such a class's override of a 1.2.5 method is called: the first frame a motor moved stopped the game as it drew. */
    public static void testCallsAnOverrideOfAClassThatIsNotPublic() throws Exception {
        Class<?> overrides = Bridge125Tests.client(Collections.emptyMap())
                .loadClass("lazuria.mods.bridge125.api.era.Overrides");
        Object light = overrides.getConstructor(String.class, Class[].class).newInstance("light",
                new Class<?>[] {int.class});
        Carried carried = new Carried();
        Object found = overrides.getMethod("of", Object.class).invoke(light, carried);
        Object answer = overrides.getMethod("call", Method.class, Object.class, Object[].class).invoke(null, found,
                carried, new Object[] {4});
        check(Integer.valueOf(5).equals(answer), "the class's own answer: " + answer);
    }

    /**
     * A 1.2.5 item that names itself in {@code getItemDisplayName} alone has its line in Beta's language table, where What's
     * This and other Beta mods look: it showed "tile.harvester.0.name" for a Forestry machine.
     */
    public static void testAModItemsOwnNameIsInTheLanguageTable() throws Exception {
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        w.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, "NamedItem", null, "yr", null);
        MethodVisitor init = w.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "(I)V", null, null);
        init.visitCode();
        init.visitVarInsn(Opcodes.ALOAD, 0);
        init.visitVarInsn(Opcodes.ILOAD, 1);
        init.visitMethodInsn(Opcodes.INVOKESPECIAL, "yr", "<init>", "(I)V", false);
        init.visitVarInsn(Opcodes.ALOAD, 0);
        init.visitVarInsn(Opcodes.ILOAD, 1);
        init.visitFieldInsn(Opcodes.PUTFIELD, "NamedItem", "number", "I");
        init.visitInsn(Opcodes.RETURN);
        init.visitMaxs(0, 0);
        init.visitEnd();
        w.visitField(Opcodes.ACC_PUBLIC, "number", "I", null, null).visitEnd();
        for (String[] m : new String[][] {{"a", "tile.harvester.0", ""}, {"d", "Logger ", "number"}}) {
            MethodVisitor own = w.visitMethod(Opcodes.ACC_PUBLIC, m[0], "(Laan;)Ljava/lang/String;", null, null);
            own.visitCode();
            own.visitLdcInsn(m[1]);
            if (!m[2].isEmpty()) { // each item of the class has a name of its own, under the one key
                own.visitVarInsn(Opcodes.ALOAD, 0);
                own.visitFieldInsn(Opcodes.GETFIELD, "NamedItem", m[2], "I");
                own.visitMethodInsn(Opcodes.INVOKESTATIC, "java/lang/String", "valueOf", "(I)Ljava/lang/String;", false);
                own.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/String", "concat",
                        "(Ljava/lang/String;)Ljava/lang/String;", false);
            }
            own.visitInsn(Opcodes.ARETURN);
            own.visitMaxs(0, 0);
            own.visitEnd();
        }
        w.visitEnd();
        SortedMap<String, byte[]> classes = new TreeMap<>();
        classes.put("NamedItem.class", w.toByteArray());
        ModTranslation.Result result = ModTranslation.translate(classes, Collections.emptyMap(),
                Collections.singletonList("NamedItem"), Bridge125Tests.tiny(), "clientOfficial",
                Bridge125Tests.mappings("clientOfficial"), Bridge125Tests.game("clientOfficial")::get,
                Bridge125Tests.api("clientOfficial")::get, Game125.of(StandIn125.jar()));
        check(result.problems.isEmpty(), "the item translates: " + result.problems);
        ClassLoader game = Bridge125Tests.client(result.entries);
        new Bridge125Tests.Game(Bridge125Tests.mappings("clientOfficial"), game).staticField("C_81592558", "f_44428008");
        java.lang.reflect.Constructor<?> make = game.loadClass("NamedItem").getConstructor(int.class);
        Object one = make.newInstance(9000);
        Method fill = game.loadClass("lazuria.mods.bridge125.api.era.names.NameTable").getMethod("fill", Iterable.class,
                java.util.Map.class);
        TreeMap<Object, Object> table = new TreeMap<>();
        fill.invoke(null, Collections.singletonList(one), table);
        check(table.equals(Collections.singletonMap("tile.harvester.0.name", "Logger 9000")), "the item's own name: " + table);
        table.put("tile.harvester.0.name", "Holzer");
        fill.invoke(null, Collections.singletonList(one), table);
        check(table.containsValue("Holzer"), "a line the table has stays: " + table);
        table.clear();
        fill.invoke(null, java.util.Arrays.asList(one, make.newInstance(9001)), table);
        check(table.isEmpty(), "a line that would name another kind wrong is left out: " + table);
    }
}
