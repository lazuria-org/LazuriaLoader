package lazuria.mods.bridge125;

import java.util.Collections;
import java.util.Set;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.TreeSet;
import lazuria.mods.bridge125.sites.BonemealSites;
import lazuria.mods.bridge125.sites.CallSites;
import lazuria.mods.bridge125.sites.ExplosionSites;
import lazuria.mods.bridge125.sites.FurnaceSites;
import lazuria.mods.bridge125.sites.FlightSites;
import lazuria.mods.bridge125.sites.HandlerSites;
import lazuria.mods.bridge125.sites.ItemModelSites;
import lazuria.mods.bridge125.sites.LightSites;
import lazuria.mods.bridge125.sites.PlacementSites;
import lazuria.mods.bridge125.sites.RenderSites;
import lazuria.mods.bridge125.sites.SolidSites;
import lazuria.mods.bridge125.translate.ModTranslation;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Forge 1.2.5's harvest levels, drops and item tooltips on the official Beta client: mod blocks
 * whose drops Beta's {@code dropItems} asks, mod calls of the Forge members, and Beta's mining and
 * menu screen calls the patch sends to the bridge ({@link CallSites}).
 */
public final class Era125HarvestTests {
    private static final String U = "net/minecraft/unmapped/";

    private Era125HarvestTests() {
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    public static void testBetaDropsAskTheForgeHooks() throws Exception {
        SortedMap<String, byte[]> classes = new TreeMap<>();
        classes.put("ListBlock.class", block("ListBlock", "getBlockDropped", "(Lxd;IIIII)Ljava/util/ArrayList;"));
        classes.put("ChanceBlock.class", block("ChanceBlock", "a", "(Lxd;IIIIFI)V"));
        ModTranslation.Result result = translate(classes);
        check(result.problems.isEmpty(), "nothing refused: " + result.problems);
        String dropItems = Bridge125Tests.mappings("clientOfficial").mapMethod("intermediary", U + "C_81592558",
                "m_86108397", "(L" + U + "C_64041439;IIIIF)V");
        check(calls(result, "ListBlock", dropItems).contains("Drops.dropAll"),
                "Beta's dropItems drops the stacks of getBlockDropped: " + calls(result, "ListBlock", dropItems));
        check(calls(result, "ChanceBlock", dropItems).stream().anyMatch(c -> c.startsWith("ChanceBlock.")),
                "Beta's dropItems calls 1.2.5's dropBlockAsItemWithChance: " + calls(result, "ChanceBlock", dropItems));
    }

    /** Forge's harvest tables are {@code HashMap}s by item id, which IC2's miner reads by reflection and casts. */
    public static void testAModReadsForgesHarvestMaps() throws Exception {
        ClassLoader game = Bridge125Tests.client(Collections.<String, byte[]>emptyMap());
        Class<?> block = Class.forName("uu", true, game); // Beta's blocks before its items, as the game starts them
        Class<?> item = game.loadClass("gm");
        Class<?> harvest = game.loadClass("lazuria.mods.bridge125.api.era.Harvest");
        java.lang.reflect.Field filled = harvest.getDeclaredField("vanilla"); // Beta's own tools need the game's access
        filled.setAccessible(true);
        filled.set(null, true);
        harvest.getMethod("setToolClass", item, String.class, int.class).invoke(null, of(item, 257),
                "pickaxe", 2);
        harvest.getMethod("setLevel", block, int.class, String.class, int.class).invoke(null, of(block, 56), 0,
                "pickaxe", 2);
        java.lang.reflect.Method read = game.loadClass("lazuria.mods.bridge125.api.ModLoader").getMethod(
                "getPrivateValue", Class.class, Object.class, String.class);
        Class<?> hooks = game.loadClass("lazuria.mods.bridge125.api.forge.ForgeHooks");
        java.util.HashMap<?, ?> tools = (java.util.HashMap<?, ?>) read.invoke(null, hooks, null, "toolClasses");
        check(java.util.Arrays.asList("pickaxe", 2).equals(tools.get(257)), "an iron pickaxe: " + tools.get(257));
        java.util.HashMap<?, ?> levels = (java.util.HashMap<?, ?>) read.invoke(null, hooks, null, "toolHarvestLevels");
        Object diamond = levels.get(java.util.Arrays.asList(56, 0, "pickaxe"));
        check(Integer.valueOf(2).equals(diamond), "diamond ore: " + diamond);
    }

    /** The block or item of that number, out of the class's own table of them. */
    private static Object of(Class<?> type, int id) throws Exception {
        for (java.lang.reflect.Field field : type.getFields()) {
            if (field.getType().isArray() && field.getType().getComponentType() == type) {
                return java.lang.reflect.Array.get(field.get(null), id);
            }
        }
        throw new IllegalStateException("no table in " + type);
    }

    public static void testRedirectsTheForgeHarvestMembers() throws Exception {
        ClassWriter user = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        user.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, "HarvestUser", null, "java/lang/Object", null);
        MethodVisitor m = user.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "use", "(Lpb;Lyr;Lyw;Laan;Lxd;)V",
                null, null);
        m.visitCode();
        call(m, "pb", "getBlockDropped", "(Lxd;IIIII)Ljava/util/ArrayList;", 0, "4 I I I I I");
        call(m, "pb", "getHardness", "(I)F", 0, "I");
        call(m, "yw", "getCurrentPlayerStrVsBlock", "(Lpb;I)F", 2, "0 I");
        call(m, "yr", "d", "(Laan;)Ljava/lang/String;", 1, "3");
        call(m, "xd", "A", "()Lakp;", 4, "");
        m.visitInsn(Opcodes.RETURN);
        m.visitMaxs(0, 0);
        m.visitEnd();
        user.visitEnd();
        ModTranslation.Result result = translate(new TreeMap<>(Collections.singletonMap("HarvestUser.class",
                user.toByteArray())));
        check(result.problems.isEmpty(), "nothing refused: " + result.problems);
        Set<String> calls = calls(result, "HarvestUser", "use");
        check(calls.containsAll(new TreeSet<>(java.util.Arrays.asList("Drops.dropped", "Harvest.hardness",
                "Harvest.playerSpeed", "Tooltips.displayName", "Worlds.storage"))), "the Forge members go to the bridge: "
                + calls);
    }

    /** IC2's BuildCraft triggers call Forge's five-argument {@code getIconIndex}, which goes to the bridge. */
    public static void testForgesFiveArgumentIconGoesToTheBridge() throws Exception {
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        w.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, "Trigger", null, "java/lang/Object", null);
        MethodVisitor m = w.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "icon", "(Laan;)I", null, null);
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "aan", "a", "()Lyr;", false);
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitInsn(Opcodes.ICONST_0);
        m.visitInsn(Opcodes.ACONST_NULL);
        m.visitInsn(Opcodes.ACONST_NULL);
        m.visitInsn(Opcodes.ICONST_0);
        m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "yr", "getIconIndex", "(Laan;ILyw;Laan;I)I", false);
        m.visitInsn(Opcodes.IRETURN);
        m.visitMaxs(0, 0);
        w.visitEnd();
        ModTranslation.Result result = translate(new TreeMap<>(Collections.singletonMap("Trigger.class",
                w.toByteArray())));
        check(result.problems.isEmpty(), "nothing refused: " + result.problems);
        check(calls(result, "Trigger", "icon").contains("Layers.icon"), "the call goes to Layers.icon: "
                + calls(result, "Trigger", "icon"));
    }

    /** The solid side, light and handler sites reach their helpers in each class they patch. */
    public static void testPatchesBetaSolidSidesLightAndHandlers() throws Exception {
        lazuria.api.Mappings mappings = Bridge125Tests.mappings("clientOfficial");
        SolidSites solid = new SolidSites(mappings);
        LightSites light = new LightSites(mappings);
        HandlerSites handlers = new HandlerSites(mappings);
        RenderSites render = new RenderSites(mappings);
        ExplosionSites explosions = new ExplosionSites(mappings);
        java.util.Map<String, Integer> asked = new java.util.TreeMap<>();
        for (lazuria.api.ClassTransform sites : java.util.Arrays.<lazuria.api.ClassTransform>asList(solid,
                light, handlers, render, explosions)) {
            Set<String> targets = sites == solid ? solid.targets() : sites == light ? light.targets()
                    : sites == render ? render.targets() : sites == explosions ? explosions.targets() : handlers.targets();
            for (String target : targets) {
                byte[] patched = sites.transform(target, Bridge125Tests.game("clientOfficial").get(target));
                for (MethodNode m : Bridge125Tests.fullNode(patched).methods) {
                    for (AbstractInsnNode insn : m.instructions) {
                        if (insn instanceof MethodInsnNode && ((MethodInsnNode) insn).owner.contains("bridge125/api/")) {
                            asked.merge(((MethodInsnNode) insn).name, 1, Integer::sum);
                        }
                    }
                }
            }
        }
        check(asked.getOrDefault("solidFacing", 0) >= 12 && asked.get("emission") == 3 && asked.get("bucket") == 1
                && asked.get("chunkUnloaded") == 1 && asked.get("unloading") == 1 && asked.get("chunkSaved") == 1 && asked.get("chunkRead") >= 1
                && asked.get("layer") == 1 && asked.get("end") >= 1 && asked.get("miningProgress") == 2
                && asked.get("outline") == 2 && asked.get("blastResistance") == 1 && asked.get("connects") == 1
                && asked.get("toolDestroying") == 1 && asked.get("toolDestroyed") >= 1
                && asked.get("pickup") == 1 && asked.get("pickedUp") == 1,
                "Beta's solid side, light, render and handler sites ask the bridge: " + asked);
    }

    /** Beta's player asks for a 1.2.5 mod's flight in its tick, its movement and its fall, and still verifies. */
    public static void testBetaPlayerFliesWhereAModLetsIt() throws Exception {
        FlightSites sites = new FlightSites(Bridge125Tests.mappings("clientOfficial"));
        String target = sites.targets().iterator().next();
        java.util.List<String> asked = new java.util.ArrayList<>();
        for (MethodNode m : Bridge125Tests.fullNode(sites.transform(target,
                Bridge125Tests.game("clientOfficial").get(target))).methods) {
            new org.objectweb.asm.tree.analysis.Analyzer<>(new org.objectweb.asm.tree.analysis.BasicVerifier())
                    .analyze(target, m);
            for (AbstractInsnNode insn : m.instructions) {
                if (insn instanceof MethodInsnNode && ((MethodInsnNode) insn).owner.endsWith("/Flight")) {
                    asked.add(((MethodInsnNode) insn).name);
                }
            }
        }
        java.util.Collections.sort(asked);
        check(asked.equals(java.util.Arrays.asList("after", "before", "fallsSoftly", "glide", "push")), "" + asked);
    }

    /** {@code World.canPlace} reads the block in the way through {@code Blocks.placedOver}, and still verifies. */
    public static void testBetaPlacementAsksWhetherTheBlockInTheWayIsReplaceable() throws Exception {
        PlacementSites sites = new PlacementSites(Bridge125Tests.mappings("clientOfficial"));
        java.util.Map<String, byte[]> patched = new TreeMap<>();
        int asked = 0;
        for (String target : sites.targets()) {
            byte[] bytes = sites.transform(target, Bridge125Tests.game("clientOfficial").get(target));
            patched.put(target + ".class", bytes);
            for (MethodNode m : Bridge125Tests.fullNode(bytes).methods) {
                for (AbstractInsnNode insn : m.instructions) {
                    if (insn instanceof MethodInsnNode && ((MethodInsnNode) insn).name.equals("placedOver")) {
                        asked++;
                    }
                }
            }
        }
        check(asked == 1, "World.canPlace asks Blocks.placedOver once: " + asked);
        ClassLoader game = Bridge125Tests.client(patched);
        for (String target : sites.targets()) {
            try {
                Class.forName(target.replace('/', '.'), true, game); // the patched class verifies
            } catch (ExceptionInInitializerError windowless) {
                // verified and linked
            }
        }
    }

    /** Beta's furnace reads its recipe through {@code Smelting.cooking} where it can cook and where it cooks. */
    public static void testBetaFurnaceAsksForgeSmeltingByMetadata() throws Exception {
        FurnaceSites sites = new FurnaceSites(Bridge125Tests.mappings("clientOfficial"));
        java.util.Map<String, byte[]> patched = new TreeMap<>();
        int asked = 0;
        for (String target : sites.targets()) {
            byte[] bytes = sites.transform(target, Bridge125Tests.game("clientOfficial").get(target));
            patched.put(target + ".class", bytes);
            for (MethodNode m : Bridge125Tests.fullNode(bytes).methods) {
                for (AbstractInsnNode insn : m.instructions) {
                    if (insn instanceof MethodInsnNode && ((MethodInsnNode) insn).name.equals("cooking")) {
                        asked++;
                    }
                }
            }
        }
        check(asked == 2, "canCook and finishCooking ask Smelting.cooking: " + asked);
        ClassLoader game = Bridge125Tests.client(patched);
        for (String target : sites.targets()) {
            Class.forName(target.replace('/', '.'), true, game); // the patched class verifies
        }
    }

    /** Mods' tubes and pipes ask a furnace which slot a side reaches, as Forge 1.2.5's furnace answers. */
    public static void testBetaFurnaceHasForgesSides() throws Exception {
        FurnaceSites sites = new FurnaceSites(Bridge125Tests.mappings("clientOfficial"));
        String target = sites.targets().iterator().next();
        ClassLoader game = Bridge125Tests.client(java.util.Collections.singletonMap(target + ".class",
                sites.transform(target, Bridge125Tests.game("clientOfficial").get(target))));
        Object furnace = game.loadClass(target.replace('/', '.')).getConstructor().newInstance();
        Class<?> sided = game.loadClass("lazuria.mods.bridge125.api.forge.ISidedInventory");
        check(sided.isInstance(furnace), "the furnace is sided");
        StringBuilder slots = new StringBuilder();
        for (int side = 0; side < 6; side++) {
            slots.append(sided.getMethod("getStartInventorySide", int.class).invoke(furnace, side));
            slots.append(sided.getMethod("getSizeInventorySide", int.class).invoke(furnace, side));
        }
        check(slots.toString().equals("110121212121"), "fuel below, input above, result at the sides: " + slots);
        byte[] twice = sites.transform(target, sites.transform(target, Bridge125Tests.game("clientOfficial").get(target)));
        check(Bridge125Tests.fullNode(twice).methods.stream().filter(m -> m.name.equals("getStartInventorySide"))
                .count() == 1, "a furnace that has its sides keeps them");
    }

    private static int calls(byte[] patched, String helper) throws Exception {
        int calls = 0;
        for (MethodNode m : Bridge125Tests.fullNode(patched).methods) {
            for (AbstractInsnNode insn : m.instructions) {
                calls += insn instanceof MethodInsnNode && ((MethodInsnNode) insn).name.equals(helper) ? 1 : 0;
            }
        }
        return calls;
    }

    /** A guest's own dig, its start and each tick of it, asks Forge's tools as single player's does. */
    public static void testAGuestsMiningAsksForgesTools() throws Exception {
        CallSites sites = new CallSites(Bridge125Tests.mappings("clientOfficial"));
        for (String manager : new String[] {"os", "xk"}) { // single player's interaction manager and a guest's
            check(calls(sites.transform(manager, Bridge125Tests.game("clientOfficial").get(manager)), "mined") == 2,
                    manager + " asks Harvest.mined as a dig starts and goes on");
        }
    }

    /** A jar-mod's Forge answers a 1.2.5 block by the bridge's tools, in each of its three methods; Beta has none. */
    public static void testAJarModsForgeAsksTheBridgeOf125Blocks() throws Exception {
        lazuria.mods.bridge125.sites.JarModForge sites = new lazuria.mods.bridge125.sites.JarModForge(
                Bridge125Tests.mappings("clientOfficial"));
        String block = sites.targets().iterator().next();
        byte[] beta = Bridge125Tests.game("clientOfficial").get(block);
        check(calls(sites.transform(block, beta), "jarModStrength") == 0, "Beta's block class is as it was");
        org.objectweb.asm.ClassWriter forge = new org.objectweb.asm.ClassWriter(0);
        new org.objectweb.asm.ClassReader(beta).accept(new org.objectweb.asm.ClassVisitor(Opcodes.ASM9, forge) {
            private void answer(String name, String desc, int constant, int give, int locals) {
                MethodVisitor m = super.visitMethod(Opcodes.ACC_PUBLIC, name, desc, null, null);
                m.visitCode();
                m.visitInsn(constant);
                m.visitInsn(give);
                m.visitMaxs(1, locals);
                m.visitEnd();
            }

            @Override
            public void visitEnd() {
                answer("blockStrength", "(Lfd;Lgs;III)F", Opcodes.FCONST_2, Opcodes.FRETURN, 6);
                answer("blockStrength", "(Lgs;I)F", Opcodes.FCONST_2, Opcodes.FRETURN, 3);
                answer("canHarvestBlock", "(Lgs;I)Z", Opcodes.ICONST_1, Opcodes.IRETURN, 3);
                super.visitEnd();
            }
        }, 0);
        byte[] patched = sites.transform(block, forge.toByteArray());
        check(calls(patched, "jarModStrength") == 2 && calls(patched, "jarModHarvest") == 1, "each asks the bridge first");
        for (MethodNode m : Bridge125Tests.fullNode(patched).methods) {
            new org.objectweb.asm.tree.analysis.Analyzer<>(new org.objectweb.asm.tree.analysis.BasicVerifier())
                    .analyze(block, m);
        }
    }

    public static void testPatchesBetaMiningAndTooltips() throws Exception {
        CallSites sites = new CallSites(Bridge125Tests.mappings("clientOfficial"));
        Set<String> asked = new TreeSet<>();
        for (String target : sites.targets()) {
            byte[] patched = sites.transform(target, Bridge125Tests.game("clientOfficial").get(target));
            for (MethodNode m : Bridge125Tests.fullNode(patched).methods) {
                for (AbstractInsnNode insn : m.instructions) {
                    if (insn instanceof MethodInsnNode && ((MethodInsnNode) insn).owner.contains("bridge125/api/")) {
                        MethodInsnNode call = (MethodInsnNode) insn;
                        asked.add(call.owner.substring(call.owner.lastIndexOf('/') + 1) + "." + call.name);
                    }
                }
            }
        }
        check(asked.equals(new TreeSet<>(java.util.Arrays.asList("Harvest.mined", "Harvest.canHarvest",
                "Drops.removed", "Drops.wears", "Layers.sprite", "Mobs.blocked", "Tooltips.key", "Tooltips.name", "Tooltips.draw",
                "ForgeEvents.dispense", "Blocks.chunkAdded", "Blocks.fireBase", "Blocks.fenceNeighbor", "Tooltips.achievement", "Menus.remainder"))),
                "Beta's sites ask the bridge: " + asked);
        ClassLoader game = Bridge125Tests.client(Collections.<String, byte[]>emptyMap());
        for (String target : sites.targets()) {
            Class.forName(target.replace('/', '.'), true, game); // the patched class verifies
        }
    }

    public static void testBetaBonemealAndTallGrassAskForgesGrass() throws Exception {
        BonemealSites sites = new BonemealSites(Bridge125Tests.mappings("clientOfficial"));
        Set<String> asked = new TreeSet<>();
        for (String target : sites.targets()) {
            byte[] patched = sites.transform(target, Bridge125Tests.game("clientOfficial").get(target));
            org.objectweb.asm.tree.ClassNode node = Bridge125Tests.fullNode(patched);
            for (MethodNode m : node.methods) {
                new org.objectweb.asm.tree.analysis.Analyzer<>(new org.objectweb.asm.tree.analysis.BasicVerifier())
                        .analyze(node.name, m); // the patched method verifies
                for (AbstractInsnNode insn : m.instructions) {
                    if (insn instanceof MethodInsnNode && ((MethodInsnNode) insn).owner.endsWith("/Grass")) {
                        asked.add(((MethodInsnNode) insn).name);
                    }
                }
            }
        }
        check(asked.equals(new TreeSet<>(java.util.Arrays.asList("bonemeal", "flowerChoice", "flower", "seed"))),
                "Beta's bonemeal and tall grass ask Forge's grass: " + asked);
    }

    public static void testLayeredItemsColourEachPass() throws Exception {
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        w.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, "LayerItem", null, "yr", null);
        for (String[] m : new String[][] {{"c", "()Z"}, {"b", "(II)I"}, {"a", "(II)I"}}) {
            MethodVisitor v = w.visitMethod(Opcodes.ACC_PUBLIC, m[0], m[1], null, null);
            v.visitCode();
            v.visitInsn(Opcodes.ICONST_1);
            v.visitInsn(Opcodes.IRETURN);
            v.visitMaxs(0, 0);
            v.visitEnd();
        }
        w.visitEnd();
        ModTranslation.Result result = translate(new TreeMap<>(Collections.singletonMap("LayerItem.class",
                w.toByteArray())));
        check(result.problems.isEmpty(), "a layered item's 1.2.5 methods are asked: " + result.problems);
        String color = Bridge125Tests.mappings("clientOfficial").mapMethod("intermediary", U + "C_98888256",
                "m_73217034", "(I)I");
        check(calls(result, "LayerItem", color).contains("Layers.pass"),
                "Beta's getDisplayColor asks the colour of the pass: " + calls(result, "LayerItem", color));
    }

    public static void testBetaItemDrawingAsksItemRenderers() throws Exception {
        ItemModelSites sites = new ItemModelSites(Bridge125Tests.mappings("clientOfficial"));
        Set<String> asked = new TreeSet<>();
        for (String target : sites.targets()) {
            byte[] patched = sites.transform(target, Bridge125Tests.game("clientOfficial").get(target));
            for (MethodNode m : Bridge125Tests.fullNode(patched).methods) {
                for (AbstractInsnNode insn : m.instructions) {
                    if (insn instanceof MethodInsnNode && ((MethodInsnNode) insn).owner.endsWith("/ItemModels")) {
                        asked.add(((MethodInsnNode) insn).name);
                    }
                }
            }
        }
        check(asked.equals(new TreeSet<>(java.util.Arrays.asList("entity", "inventory", "equipped"))),
                "Beta's item drawing asks the item renderers: " + asked);
        ClassLoader game = Bridge125Tests.client(Collections.<String, byte[]>emptyMap());
        for (String target : sites.targets()) {
            Class.forName(target.replace('/', '.'), true, game); // the patched class verifies
        }
    }

    /** A block overriding one method, which returns nothing or {@code null}. */
    private static byte[] block(String name, String method, String desc) {
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        w.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, name, null, "pb", null);
        MethodVisitor m = w.visitMethod(Opcodes.ACC_PUBLIC, method, desc, null, null);
        m.visitCode();
        if (desc.endsWith("V")) {
            m.visitInsn(Opcodes.RETURN);
        } else {
            m.visitInsn(Opcodes.ACONST_NULL);
            m.visitInsn(Opcodes.ARETURN);
        }
        m.visitMaxs(0, 0);
        m.visitEnd();
        w.visitEnd();
        return w.toByteArray();
    }

    /** A virtual call on local {@code receiver}; each argument is an object local's number or {@code I} for 0. */
    private static void call(MethodVisitor m, String owner, String name, String desc, int receiver, String args) {
        m.visitVarInsn(Opcodes.ALOAD, receiver);
        for (String arg : args.split(" ")) {
            if (arg.isEmpty()) {
                continue;
            } else if (arg.equals("I")) {
                m.visitInsn(Opcodes.ICONST_0);
            } else {
                m.visitVarInsn(Opcodes.ALOAD, Integer.parseInt(arg));
            }
        }
        m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, owner, name, desc, false);
        m.visitInsn(org.objectweb.asm.Type.getReturnType(desc).getSize() == 2 ? Opcodes.POP2 : Opcodes.POP);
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

    /** Each player's tick asks whether it flies, also where no mod refers to 1.2.5's abilities: there is no such class then. */
    public static void testAPlayerTicksWhereNoModKnowsAbilities() throws Exception {
        ClassLoader game = Bridge125Tests.client(java.util.Collections.<String, byte[]>emptyMap());
        Class<?> flight = Class.forName("lazuria.mods.bridge125.api.era.moves.Flight", true, game);
        for (java.lang.reflect.Method asked : flight.getMethods()) {
            if (asked.getName().equals("fallsSoftly") && !((Boolean) asked.invoke(null, new Object[] {null})).equals(false)) {
                throw new AssertionError("a player no mod gave abilities falls softly");
            }
        }
    }
}
