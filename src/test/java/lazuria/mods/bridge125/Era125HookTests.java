package lazuria.mods.bridge125;

import java.lang.reflect.Array;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Collections;
import java.util.Set;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.TreeSet;
import lazuria.mods.bridge125.sites.ForgeSites;
import lazuria.mods.bridge125.translate.Era125Members;
import lazuria.mods.bridge125.translate.ModTranslation;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;

/**
 * 1.2.5 members of game classes Beta also has, redirected to the bridge's helpers, Forge hooks that
 * Beta's patched code calls, and 1.2.5's model part, on the official Beta client with stand-in mod
 * classes written as bytecode in the 1.2.5 client's names.
 */
public final class Era125HookTests {
    private Era125HookTests() {
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    /** Rule {@code guest.nothing-saved}: a mod's save handler hears of a world's save, not of a guest's world's. */
    public static void testAGuestsWorldSavesNothing() throws Exception {
        ClassLoader game = Bridge125Tests.client(Collections.<String, byte[]>emptyMap());
        Bridge125Tests.Game beta = new Bridge125Tests.Game(Bridge125Tests.mappings("clientOfficial"), game);
        Class<?> handler = game.loadClass("lazuria.mods.bridge125.api.forge.ISaveEventHandler");
        int[] told = {0};
        Object listener = java.lang.reflect.Proxy.newProxyInstance(game, new Class<?>[] {handler}, (proxy, method, args) -> {
            told[0] += method.getName().equals("onWorldSave") ? 1 : 0;
            return null;
        });
        game.loadClass("lazuria.mods.bridge125.api.forge.MinecraftForge").getMethod("registerSaveHandler", handler)
                .invoke(null, listener);
        java.lang.reflect.Field field = Class.forName("sun.misc.Unsafe").getDeclaredField("theUnsafe");
        field.setAccessible(true);
        Method bare = Class.forName("sun.misc.Unsafe").getMethod("allocateInstance", Class.class);
        Method saved = game.loadClass("lazuria.mods.bridge125.api.era.ForgeEvents").getMethod("worldSaved", Object.class);
        saved.invoke(null, bare.invoke(field.get(null), beta.type("C_34399650"))); // the client's world of a server
        check(told[0] == 0, "a guest's world has nowhere to save");
        saved.invoke(null, bare.invoke(field.get(null), beta.type("C_64041439")));
        check(told[0] == 1, "any other world's save is told: " + told[0]);
    }

    public static void testRedirectsSharedClassMembers() throws Exception {
        ModTranslation.Result result = translate(hookUser());
        check(result.problems.isEmpty(), "nothing refused: " + result.problems);
        Set<String> calls = new TreeSet<>();
        Set<String> built = new TreeSet<>();
        for (MethodNode m : Bridge125Tests.fullNode(result.entries.get("HookUser.class")).methods) {
            for (AbstractInsnNode insn : m.instructions) {
                if (insn instanceof MethodInsnNode && ((MethodInsnNode) insn).owner.contains("bridge125/api/")) {
                    MethodInsnNode call = (MethodInsnNode) insn;
                    calls.add(call.owner.substring(call.owner.lastIndexOf('/') + 1) + "." + call.name);
                } else if (insn instanceof TypeInsnNode && insn.getOpcode() == Opcodes.NEW) {
                    built.add(((TypeInsnNode) insn).desc);
                }
            }
        }
        check(calls.equals(new TreeSet<>(Arrays.asList("Blocks.solidOnSide", "Blocks.tileEntity",
                "BlockEntities.viewers", "BlockEntities.forgetBlock", "BlockEntities.findNeighbours", "ModelPiece.<init>",
                "Pieces.setTextureSize", "Pieces.addBox", "Blocks.isAir", "ItemStacks.takeDamageAndBreak",
                "Players.canUseItemOn", "Blocks.dropItems"))), "the 1.2.5 members go to the bridge: " + calls);
        check(built.equals(Collections.singleton(Era125Members.PIECE)), "a 1.2.5 model part is the bridge's: " + built);
        ClassLoader game = Bridge125Tests.client(result.entries);
        Bridge125Tests.Game beta = new Bridge125Tests.Game(Bridge125Tests.mappings("clientOfficial"), game);
        Class<?> block = beta.type("C_81592558");
        Object stone = beta.staticField("C_81592558", "f_38442324");
        Object glass = beta.staticField("C_81592558", "f_32420701");
        Class<?> blocks = game.loadClass("lazuria.mods.bridge125.api.era.Blocks");
        Method normal = blocks.getMethod("solidOnSideSuper", block, beta.type("C_64041439"), int.class, int.class,
                int.class, int.class);
        check((Boolean) normal.invoke(null, stone, null, 0, 0, 0, 1) && !(Boolean) normal.invoke(null, glass, null, 0, 0,
                0, 1), "Forge's default: stone is a normal cube, glass is not");
        Class<?> user = game.loadClass("HookUser");
        Object chest = game.loadClass("MetaChest").getConstructor(int.class).newInstance(201);
        Object tile = user.getMethod("tile", block).invoke(null, chest);
        check(tile.getClass().getName().equals("MetaTile") && tile.getClass().getField("meta").getInt(tile) == 3,
                "getTileEntity(3) reaches the block's getBlockEntity(metadata)");
        check(user.getMethod("tile", block).invoke(null, stone) == null, "a block without block entity makes none");
        Object box = beta.type("C_51369719").getConstructor().newInstance();
        check((Integer) user.getMethod("viewers", box.getClass()).invoke(null, box) == 0, "no viewers on Beta");
        user.getMethod("forget", box.getClass()).invoke(null, box);
        Object piece = user.getMethod("part").invoke(null);
        check(piece.getClass().getName().endsWith("api.era.ModelPiece"), "the part is the bridge's: " + piece);
    }

    public static void testCallsForgeHooksFromBetasCode() throws Exception {
        ModTranslation.Result result = translate(hookUser());
        check(result.problems.isEmpty(), "getBlockEntity(metadata) and onItemUseFirst are called: " + result.problems);
        ClassLoader game = Bridge125Tests.client(result.entries);
        Bridge125Tests.Game beta = new Bridge125Tests.Game(Bridge125Tests.mappings("clientOfficial"), game);
        beta.staticField("C_81592558", "f_44428008");
        Object item = game.loadClass("FirstItem").getConstructor(int.class).newInstance(3400);
        Object stack = beta.type("C_88708284").getConstructor(beta.type("C_98888256")).newInstance(item);
        String interaction = Bridge125Tests.mappings("clientOfficial").mapClass("intermediary",
                "net/minecraft/unmapped/C_34267874");
        boolean asks = false;
        for (MethodNode m : Bridge125Tests.fullNode(new ForgeSites(Bridge125Tests.mappings("clientOfficial")).transform(
                interaction, Bridge125Tests.game("clientOfficial").get(interaction))).methods) {
            for (AbstractInsnNode insn : m.instructions) {
                asks |= insn instanceof MethodInsnNode && ((MethodInsnNode) insn).name.equals("useFirst");
            }
        }
        check(asks, "Beta's useBlock asks the bridge first");
        Method useFirst = game.loadClass("lazuria.mods.bridge125.api.era.Items").getMethod("useFirst",
                beta.type("C_88708284"), beta.type("C_40996800"), beta.type("C_64041439"), int.class, int.class,
                int.class, int.class);
        check((Boolean) useFirst.invoke(null, stack, null, null, 1, 2, 3, 4), "the helper calls the override");
        Object manager = beta.type("C_54765678").getDeclaredConstructors()[0].newInstance((Object) null);
        Method use = beta.method("C_34267874", "m_10759796", "(Lnet/minecraft/unmapped/C_40996800;Lnet/minecraft/"
                + "unmapped/C_64041439;Lnet/minecraft/unmapped/C_88708284;IIII)Z");
        check((Boolean) use.invoke(manager, null, null, stack, 1, 2, 3, 4), "the item's onItemUseFirst answers first");
        check(game.loadClass("FirstItem").getField("side").getInt(null) == 4, "with the clicked side");
        boolean placed = false;
        String container = Bridge125Tests.mappings("clientOfficial").mapClass("intermediary",
                "net/minecraft/unmapped/C_73452336");
        byte[] patched = new ForgeSites(Bridge125Tests.mappings("clientOfficial")).transform(container,
                Bridge125Tests.game("clientOfficial").get(container));
        for (MethodNode m : Bridge125Tests.fullNode(patched).methods) {
            for (AbstractInsnNode insn : m.instructions) {
                placed |= insn instanceof MethodInsnNode && ((MethodInsnNode) insn).name.equals("placed");
            }
        }
        check(placed, "Beta's onAdded makes the block entity through the bridge");
        Object chest = game.loadClass("MetaChest").getConstructor(int.class).newInstance(202);
        Class<?> containerType = beta.type("C_73452336");
        Object tile = game.loadClass("lazuria.mods.bridge125.api.era.Blocks").getMethod("blockEntity",
                containerType, int.class).invoke(null, chest, 5);
        check(tile.getClass().getField("meta").getInt(tile) == 5, "a block entity for metadata 5");
        check(Array.getLength(beta.staticField("C_81592558", "f_44428008")) == 256, "Beta's block table");
    }

    /** A block entity set where another stands ends that one, as Forge's chunk does, and one set again goes on. */
    public static void testTheReplacedBlockEntityEnds() throws Exception {
        ClassLoader game = Bridge125Tests.client(java.util.Collections.emptyMap());
        java.lang.reflect.Method succeeds = null;
        for (java.lang.reflect.Method each : game.loadClass("lazuria.mods.bridge125.api.era.BlockEntities")
                .getDeclaredMethods()) {
            succeeds = each.getName().equals("succeeds") ? each : succeeds;
        }
        succeeds.setAccessible(true);
        Class<?> entity = succeeds.getParameterTypes()[1];
        Object first = entity.getConstructor().newInstance();
        Object second = entity.getConstructor().newInstance();
        succeeds.invoke(null, null, first);
        succeeds.invoke(null, first, first);
        check(!removed(first), "one set again where it stands goes on");
        succeeds.invoke(null, first, second);
        check(removed(first) && !removed(second), "the one it takes the place of ends");
    }

    /** What the only question without an argument answers that a block entity has: whether it is gone. */
    private static boolean removed(Object entity) throws Exception {
        for (java.lang.reflect.Method each : entity.getClass().getMethods()) {
            if (each.getReturnType() == boolean.class && each.getParameterCount() == 0 && each.getDeclaringClass() == entity.getClass()) {
                return (Boolean) each.invoke(entity);
            }
        }
        throw new IllegalStateException("a block entity that is never gone");
    }

    public static void testAdaptsOrRefusesOverridesOf125OnlyMethods() throws Exception {
        SortedMap<String, byte[]> classes = new TreeMap<>();
        ClassWriter menu = writer("ModMenu", "gb");
        end(menu.visitMethod(Opcodes.ACC_PROTECTED, "a", "(FII)V", null, null), Opcodes.RETURN);
        menu.visitEnd();
        classes.put("ModMenu.class", menu.toByteArray());
        ModTranslation.Result result = translate(classes);
        check(result.problems.isEmpty(), "a menu's 1.2.5 background is adapted: " + result.problems);
        String beta = Bridge125Tests.mappings("clientOfficial").mapMethod("intermediary",
                "net/minecraft/unmapped/C_87711245", "m_98661498", "(F)V");
        boolean adapted = false;
        for (MethodNode m : Bridge125Tests.fullNode(result.entries.get("ModMenu.class")).methods) {
            adapted |= m.name.equals(beta) && m.desc.equals("(F)V");
        }
        check(adapted, "Beta's renderMenuBackground(float) calls it");
        ClassWriter drops = writer("DropBlock", "pb");
        MethodVisitor drop = drops.visitMethod(Opcodes.ACC_PUBLIC, "a", "(ILjava/util/Random;I)I", null, null);
        drop.visitCode();
        drop.visitInsn(Opcodes.ICONST_4);
        end(drop, Opcodes.IRETURN);
        drops.visitEnd();
        classes.clear();
        classes.put("DropBlock.class", drops.toByteArray());
        result = translate(classes);
        String betaDrop = Bridge125Tests.mappings("clientOfficial").mapMethod("intermediary",
                "net/minecraft/unmapped/C_81592558", "m_78174230", "(ILjava/util/Random;)I");
        boolean dropAdapted = false;
        for (MethodNode m : Bridge125Tests.fullNode(result.entries.get("DropBlock.class")).methods) {
            dropAdapted |= m.name.equals(betaDrop) && m.desc.equals("(ILjava/util/Random;)I");
        }
        check(result.problems.isEmpty() && dropAdapted, "Beta's getDropItem calls 1.2.5's with fortune 0: "
                + result.problems);
        ClassWriter item = writer("NamedItem", "yr");
        MethodVisitor name = item.visitMethod(Opcodes.ACC_PUBLIC, "d", "(Laan;)Ljava/lang/String;", null, null);
        name.visitCode();
        name.visitLdcInsn("x");
        end(name, Opcodes.ARETURN);
        item.visitEnd();
        classes.clear();
        classes.put("NamedItem.class", item.toByteArray());
        check(translate(classes).problems.isEmpty(), "an item's 1.2.5 display name is asked by Beta's tooltip");
        ClassWriter using = writer("UsedItem", "yr");
        MethodVisitor duration = using.visitMethod(Opcodes.ACC_PUBLIC, "b", "(Laan;)I", null, null);
        duration.visitCode();
        duration.visitInsn(Opcodes.ICONST_1);
        end(duration, Opcodes.IRETURN);
        using.visitEnd();
        classes.clear();
        classes.put("UsedItem.class", using.toByteArray());
        check(translate(classes).problems.isEmpty(), "an item's 1.2.5 use duration is not needed: Beta uses at once");
        ClassWriter released = writer("ReleasedItem", "yr");
        MethodVisitor stopped = released.visitMethod(Opcodes.ACC_PUBLIC, "a", "(Laan;Lxd;Lyw;I)V", null, null);
        stopped.visitCode();
        end(stopped, Opcodes.RETURN);
        released.visitEnd();
        classes.clear();
        classes.put("ReleasedItem.class", released.toByteArray());
        check(translate(classes).problems.isEmpty(), "an item's 1.2.5 release of a timed use is asked as the use ends");
        ClassWriter brewed = writer("BrewedItem", "yr");
        MethodVisitor ingredient = brewed.visitMethod(Opcodes.ACC_PUBLIC, "p", "()Z", null, null);
        ingredient.visitCode();
        ingredient.visitInsn(Opcodes.ICONST_1);
        end(ingredient, Opcodes.IRETURN);
        brewed.visitEnd();
        classes.clear();
        classes.put("BrewedItem.class", brewed.toByteArray());
        check(translate(classes).problems.toString().contains("overrides the 1.2.5 method p()Z"),
                "an item's 1.2.5 potion ingredient test, which Beta never calls, is refused");
    }

    /** {@code world instanceof WorldClient} asks the bridge, which a guest's menu replay answers no. */
    public static void testAsksTheBridgeWhetherAWorldIsANetworkCopy() throws Exception {
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        w.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, "SideTest", null, "java/lang/Object", null);
        MethodVisitor m = w.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "isClient", "(Lxd;)Z", null, null);
        m.visitCode();
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitTypeInsn(Opcodes.INSTANCEOF, "je");
        m.visitInsn(Opcodes.IRETURN);
        m.visitMaxs(0, 0);
        m.visitEnd();
        w.visitEnd();
        SortedMap<String, byte[]> classes = new TreeMap<>();
        classes.put("SideTest.class", w.toByteArray());
        ModTranslation.Result result = translate(classes);
        check(result.problems.isEmpty(), "nothing refused: " + result.problems);
        Set<String> calls = new TreeSet<>();
        for (MethodNode method : Bridge125Tests.fullNode(result.entries.get("SideTest.class")).methods) {
            for (AbstractInsnNode insn : method.instructions) {
                check(insn.getOpcode() != Opcodes.INSTANCEOF, "no instanceof of the network world is left");
                if (insn instanceof MethodInsnNode) {
                    calls.add(((MethodInsnNode) insn).name);
                }
            }
        }
        check(calls.contains("networkCopy"), "the test asks Worlds.networkCopy: " + calls);
    }

    /** A 1.2.5 food is built with Beta's constructor; a Beta-private renderer field goes to its accessor. */
    public static void testBuildsWithBetaShapes() throws Exception {
        ClassWriter cw = writer("ShapeUser", "java/lang/Object");
        MethodVisitor food = method(cw, "food", "()Ljava/lang/Object;");
        food.visitTypeInsn(Opcodes.NEW, "amm");
        food.visitInsn(Opcodes.DUP);
        food.visitIntInsn(Opcodes.SIPUSH, 500);
        food.visitInsn(Opcodes.ICONST_3);
        food.visitLdcInsn(0.3F);
        food.visitInsn(Opcodes.ICONST_0);
        food.visitMethodInsn(Opcodes.INVOKESPECIAL, "amm", "<init>", "(IIFZ)V", false);
        end(food, Opcodes.ARETURN);
        MethodVisitor turn = method(cw, "turn", "(Lvl;)I");
        turn.visitVarInsn(Opcodes.ALOAD, 0);
        turn.visitFieldInsn(Opcodes.GETFIELD, "vl", "g", "I");
        end(turn, Opcodes.IRETURN);
        MethodVisitor fields = method(cw, "fields", "()[Ljava/lang/reflect/Field;");
        fields.visitLdcInsn(org.objectweb.asm.Type.getObjectType("java/lang/Object"));
        fields.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/Class", "getDeclaredFields",
                "()[Ljava/lang/reflect/Field;", false);
        end(fields, Opcodes.ARETURN);
        MethodVisitor nbt = method(cw, "nbt", "()Ljava/lang/Object;");
        nbt.visitTypeInsn(Opcodes.NEW, "ahl");
        nbt.visitInsn(Opcodes.DUP);
        nbt.visitLdcInsn("charge");
        nbt.visitLdcInsn(2.5D);
        nbt.visitMethodInsn(Opcodes.INVOKESPECIAL, "ahl", "<init>", "(Ljava/lang/String;D)V", false);
        end(nbt, Opcodes.ARETURN);
        cw.visitEnd();
        SortedMap<String, byte[]> classes = new TreeMap<>();
        classes.put("ShapeUser.class", cw.toByteArray());
        ModTranslation.Result result = translate(classes);
        check(result.problems.isEmpty(), "nothing refused: " + result.problems);
        Set<String> calls = new TreeSet<>();
        for (MethodNode m : Bridge125Tests.fullNode(result.entries.get("ShapeUser.class")).methods) {
            for (AbstractInsnNode insn : m.instructions) {
                if (insn instanceof MethodInsnNode) {
                    MethodInsnNode call = (MethodInsnNode) insn;
                    calls.add(call.owner.substring(call.owner.lastIndexOf('/') + 1) + "." + call.name + call.desc);
                }
            }
        }
        check(calls.contains("Items.saturation(F)V") && calls.toString().contains("RenderFields.north("),
                "the saturation is taken and the rotation read through the accessor: " + calls);
        check(calls.toString().contains(".<init>(IIZ)V") && calls.contains("Items.stacked(Ljava/lang/Object;)V"),
                "the food is built with Beta's constructor, then stacks as in 1.2.5: " + calls);
        check(calls.contains("Nbts.name(Ljava/lang/String;)V") && calls.toString().contains(".<init>(D)V")
                && calls.toString().contains("Nbts.named("), "a named NBT element is built then named: " + calls);
        check(calls.contains("PrivateFields.getDeclaredFields(Ljava/lang/Class;)[Ljava/lang/reflect/Field;"),
                "a game class's declared fields are read by the 1.2.5 table: " + calls);
    }

    /** EE2's members: a tree feature built with Beta's shape, experience, a key held, stack tags compared. */
    public static void testCarriesEquivalentExchangeMembers() throws Exception {
        ClassWriter cw = writer("RingUser", "java/lang/Object");
        MethodVisitor tree = method(cw, "tree", "()Ljava/lang/Object;");
        tree.visitTypeInsn(Opcodes.NEW, "sb");
        tree.visitInsn(Opcodes.DUP);
        tree.visitInsn(Opcodes.ICONST_1);
        tree.visitMethodInsn(Opcodes.INVOKESPECIAL, "sb", "<init>", "(Z)V", false);
        end(tree, Opcodes.ARETURN);
        MethodVisitor mind = method(cw, "mind", "(Lyw;Lafu;Laan;)I");
        mind.visitVarInsn(Opcodes.ALOAD, 0);
        mind.visitIntInsn(Opcodes.BIPUSH, 10);
        mind.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "yw", "i", "(I)V", false);
        mind.visitVarInsn(Opcodes.ALOAD, 0);
        mind.visitInsn(Opcodes.ICONST_1);
        mind.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "yw", "j", "(I)V", false);
        mind.visitVarInsn(Opcodes.ALOAD, 1);
        mind.visitFieldInsn(Opcodes.GETFIELD, "afu", "e", "Z");
        mind.visitInsn(Opcodes.POP);
        mind.visitVarInsn(Opcodes.ALOAD, 2);
        mind.visitVarInsn(Opcodes.ALOAD, 2);
        mind.visitMethodInsn(Opcodes.INVOKESTATIC, "aan", "a", "(Laan;Laan;)Z", false);
        mind.visitInsn(Opcodes.POP);
        mind.visitVarInsn(Opcodes.ALOAD, 0);
        mind.visitFieldInsn(Opcodes.GETFIELD, "yw", "aU", "I");
        end(mind, Opcodes.IRETURN);
        cw.visitEnd();
        SortedMap<String, byte[]> classes = new TreeMap<>();
        classes.put("RingUser.class", cw.toByteArray());
        ModTranslation.Result result = translate(classes);
        check(result.problems.isEmpty(), "nothing refused: " + result.problems);
        Set<String> calls = Era125EntityTests.calls(result, "RingUser", null, null);
        check(calls.containsAll(Arrays.asList("Worlds.treeUpdates", "Experience.add", "Experience.removeLevels",
                "Experience.level",
                "Screens.keyPressed", "ItemStacks.tagsEqual")), "EE2's members go to the bridge: " + calls);
        ClassLoader game = Bridge125Tests.client(result.entries);
        Bridge125Tests.Game beta = new Bridge125Tests.Game(Bridge125Tests.mappings("clientOfficial"), game);
        Class<?> experience = game.loadClass("lazuria.mods.bridge125.api.era.Experience");
        Class<?> player = beta.type("C_40996800");
        experience.getMethod("add", player, int.class).invoke(null, null, 10);
        int level = (Integer) experience.getMethod("level", player).invoke(null, (Object) null);
        float filled = (Float) experience.getMethod("progress", player).invoke(null, (Object) null);
        check(level == 1 && Math.abs(filled - 0.3F) < 1e-5F, "10 points: level 1, 3 of 10 filled: " + level + " " + filled);
    }

    public static void testAModBiomeKeepsItsNumberAfterSuper() throws Exception {
        ClassWriter cw = writer("ModBiome", "abn");
        MethodVisitor init = cw.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        init.visitCode();
        init.visitVarInsn(Opcodes.ALOAD, 0);
        init.visitIntInsn(Opcodes.BIPUSH, 40);
        init.visitMethodInsn(Opcodes.INVOKESPECIAL, "abn", "<init>", "(I)V", false);
        end(init, Opcodes.RETURN);
        cw.visitEnd();
        SortedMap<String, byte[]> classes = new TreeMap<>();
        classes.put("ModBiome.class", cw.toByteArray());
        ModTranslation.Result result = translate(classes);
        check(result.problems.isEmpty(), "nothing refused: " + result.problems);
        org.objectweb.asm.tree.ClassNode node = Bridge125Tests.fullNode(result.entries.get("ModBiome.class"));
        StringBuilder calls = new StringBuilder();
        for (MethodNode m : node.methods) {
            new org.objectweb.asm.tree.analysis.Analyzer<>(new org.objectweb.asm.tree.analysis.BasicVerifier())
                    .analyze(node.name, m); // this, not a copy super(...) does not leave, goes to the helper
            for (AbstractInsnNode insn : m.instructions) {
                if (insn instanceof MethodInsnNode) {
                    calls.append(((MethodInsnNode) insn).name).append(((MethodInsnNode) insn).desc).append(' ');
                }
            }
        }
        check(calls.toString().contains("taking(I)V <init>()V numbered(Ljava/lang/Object;)V"),
                "a mod biome is built with Beta's Biome() and keeps its number: " + calls);
    }

    private static ModTranslation.Result translate(SortedMap<String, byte[]> classes) throws Exception {
        return ModTranslation.translate(classes, Collections.<String>emptyList(), Bridge125Tests.tiny(),
                "clientOfficial", Bridge125Tests.mappings("clientOfficial"), Bridge125Tests.game("clientOfficial")::get,
                Bridge125Tests.api("clientOfficial")::get);
    }

    /**
     * {@code MetaTile} (a TileEntity with its {@code meta}), {@code MetaChest} (a BlockContainer whose
     * {@code getBlockEntity(metadata)} makes one), {@code FirstItem} (an item whose
     * {@code onItemUseFirst} keeps the side in {@code side} and answers true) and {@code HookUser},
     * which calls the 1.2.5 members.
     */
    private static SortedMap<String, byte[]> hookUser() {
        SortedMap<String, byte[]> out = new TreeMap<>();
        ClassWriter tile = writer("MetaTile", "kw");
        tile.visitField(Opcodes.ACC_PUBLIC, "meta", "I", null, null).visitEnd();
        constructor(tile, "kw", "()V");
        out.put("MetaTile.class", tile.toByteArray());
        ClassWriter chest = writer("MetaChest", "agy");
        MethodVisitor init = chest.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "(I)V", null, null);
        init.visitCode();
        init.visitVarInsn(Opcodes.ALOAD, 0);
        init.visitVarInsn(Opcodes.ILOAD, 1);
        init.visitFieldInsn(Opcodes.GETSTATIC, "acn", "e", "Lacn;");
        init.visitMethodInsn(Opcodes.INVOKESPECIAL, "agy", "<init>", "(ILacn;)V", false);
        init.visitInsn(Opcodes.RETURN);
        init.visitMaxs(0, 0);
        init.visitEnd();
        for (int meta = 0; meta < 2; meta++) {
            MethodVisitor make = chest.visitMethod(Opcodes.ACC_PUBLIC, meta == 0 ? "u_" : "getBlockEntity",
                    meta == 0 ? "()Lkw;" : "(I)Lkw;", null, null);
            make.visitCode();
            make.visitTypeInsn(Opcodes.NEW, "MetaTile");
            make.visitInsn(Opcodes.DUP);
            make.visitMethodInsn(Opcodes.INVOKESPECIAL, "MetaTile", "<init>", "()V", false);
            make.visitInsn(Opcodes.DUP);
            make.visitVarInsn(meta == 0 ? Opcodes.BIPUSH : Opcodes.ILOAD, meta == 0 ? -1 : 1);
            make.visitFieldInsn(Opcodes.PUTFIELD, "MetaTile", "meta", "I");
            make.visitInsn(Opcodes.ARETURN);
            make.visitMaxs(0, 0);
            make.visitEnd();
        }
        out.put("MetaChest.class", chest.toByteArray());
        ClassWriter item = writer("FirstItem", "yr");
        item.visitField(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "side", "I", null, null).visitEnd();
        MethodVisitor itemInit = item.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "(I)V", null, null);
        itemInit.visitCode();
        itemInit.visitVarInsn(Opcodes.ALOAD, 0);
        itemInit.visitVarInsn(Opcodes.ILOAD, 1);
        itemInit.visitMethodInsn(Opcodes.INVOKESPECIAL, "yr", "<init>", "(I)V", false);
        itemInit.visitInsn(Opcodes.RETURN);
        itemInit.visitMaxs(0, 0);
        itemInit.visitEnd();
        MethodVisitor first = item.visitMethod(Opcodes.ACC_PUBLIC, "onItemUseFirst", "(Laan;Lyw;Lxd;IIII)Z", null,
                null);
        first.visitCode();
        first.visitVarInsn(Opcodes.ILOAD, 7);
        first.visitFieldInsn(Opcodes.PUTSTATIC, "FirstItem", "side", "I");
        first.visitInsn(Opcodes.ICONST_1);
        first.visitInsn(Opcodes.IRETURN);
        first.visitMaxs(0, 0);
        first.visitEnd();
        out.put("FirstItem.class", item.toByteArray());
        out.put("HookUser.class", user());
        return out;
    }

    private static byte[] user() {
        ClassWriter cw = writer("HookUser", "java/lang/Object");
        MethodVisitor solid = method(cw, "solid", "(Lxd;)Z");
        solid.visitVarInsn(Opcodes.ALOAD, 0);
        for (int i = 0; i < 4; i++) {
            solid.visitInsn(Opcodes.ICONST_1);
        }
        solid.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "xd", "isBlockSolidOnSide", "(IIII)Z", false);
        end(solid, Opcodes.IRETURN);
        MethodVisitor tile = method(cw, "tile", "(Lpb;)Lkw;");
        tile.visitVarInsn(Opcodes.ALOAD, 0);
        tile.visitInsn(Opcodes.ICONST_3);
        tile.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "pb", "getTileEntity", "(I)Lkw;", false);
        end(tile, Opcodes.ARETURN);
        MethodVisitor viewers = method(cw, "viewers", "(Lhb;)I");
        viewers.visitVarInsn(Opcodes.ALOAD, 0);
        viewers.visitFieldInsn(Opcodes.GETFIELD, "hb", "h", "I");
        end(viewers, Opcodes.IRETURN);
        MethodVisitor forget = method(cw, "forget", "(Lhb;)V");
        forget.visitVarInsn(Opcodes.ALOAD, 0);
        forget.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "hb", "b", "()V", false);
        forget.visitVarInsn(Opcodes.ALOAD, 0);
        forget.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "hb", "g", "()V", false);
        end(forget, Opcodes.RETURN);
        MethodVisitor shapes = method(cw, "shapes", "(Lali;Laan;Lacq;Lyw;Lpb;Lxd;)V");
        shapes.visitVarInsn(Opcodes.ALOAD, 0);
        for (int i = 0; i < 3; i++) {
            shapes.visitInsn(Opcodes.ICONST_0);
        }
        shapes.visitMethodInsn(Opcodes.INVOKEINTERFACE, "ali", "i", "(III)Z", true);
        shapes.visitInsn(Opcodes.POP);
        shapes.visitVarInsn(Opcodes.ALOAD, 1);
        shapes.visitInsn(Opcodes.ICONST_1);
        shapes.visitVarInsn(Opcodes.ALOAD, 2);
        shapes.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "aan", "a", "(ILacq;)V", false);
        shapes.visitVarInsn(Opcodes.ALOAD, 3);
        for (int i = 0; i < 3; i++) {
            shapes.visitInsn(Opcodes.ICONST_0);
        }
        shapes.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "yw", "e", "(III)Z", false);
        shapes.visitInsn(Opcodes.POP);
        shapes.visitVarInsn(Opcodes.ALOAD, 4);
        shapes.visitVarInsn(Opcodes.ALOAD, 5);
        for (int i = 0; i < 5; i++) {
            shapes.visitInsn(Opcodes.ICONST_0);
        }
        shapes.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "pb", "a", "(Lxd;IIIII)V", false);
        end(shapes, Opcodes.RETURN);
        MethodVisitor part = method(cw, "part", "()Lqp;");
        part.visitTypeInsn(Opcodes.NEW, "qp");
        part.visitInsn(Opcodes.DUP);
        part.visitInsn(Opcodes.ACONST_NULL);
        part.visitInsn(Opcodes.ICONST_0);
        part.visitInsn(Opcodes.ICONST_0);
        part.visitMethodInsn(Opcodes.INVOKESPECIAL, "qp", "<init>", "(Lho;II)V", false);
        part.visitIntInsn(Opcodes.BIPUSH, 64);
        part.visitIntInsn(Opcodes.BIPUSH, 64);
        part.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "qp", "b", "(II)Lqp;", false);
        for (int i = 0; i < 3; i++) {
            part.visitInsn(Opcodes.FCONST_0);
        }
        for (int i = 0; i < 3; i++) {
            part.visitInsn(Opcodes.ICONST_2);
        }
        part.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "qp", "a", "(FFFIII)Lqp;", false);
        end(part, Opcodes.ARETURN);
        cw.visitEnd();
        return cw.toByteArray();
    }

    private static ClassWriter writer(String name, String parent) {
        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        cw.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, name, null, parent, null);
        return cw;
    }

    private static void constructor(ClassWriter cw, String parent, String desc) {
        MethodVisitor init = cw.visitMethod(Opcodes.ACC_PUBLIC, "<init>", desc, null, null);
        init.visitCode();
        init.visitVarInsn(Opcodes.ALOAD, 0);
        init.visitMethodInsn(Opcodes.INVOKESPECIAL, parent, "<init>", desc, false);
        init.visitInsn(Opcodes.RETURN);
        init.visitMaxs(0, 0);
        init.visitEnd();
        cw.visitEnd();
    }

    private static MethodVisitor method(ClassWriter cw, String name, String desc) {
        MethodVisitor m = cw.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, name, desc, null, null);
        m.visitCode();
        return m;
    }

    private static void end(MethodVisitor m, int returnOp) {
        m.visitInsn(returnOp);
        m.visitMaxs(0, 0);
        m.visitEnd();
    }
}
