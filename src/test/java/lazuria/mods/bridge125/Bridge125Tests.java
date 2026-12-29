package lazuria.mods.bridge125;

import java.io.InputStream;
import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.zip.ZipFile;
import lazuria.api.Archive;
import lazuria.api.Registries;
import lazuria.core.archive.Jars;
import lazuria.core.discovery.ArchiveFile;
import lazuria.core.mapping.RuntimeMappings;
import lazuria.core.registry.RegistryTable;
import lazuria.mods.bridge125.jar125.Game125;
import lazuria.mods.bridge125.sites.BlockModels;
import lazuria.mods.bridge125.sites.CallSites;
import lazuria.mods.bridge125.sites.ForgeSites;
import lazuria.mods.bridge125.sites.ItemModelSites;
import lazuria.mods.bridge125.sites.StackMerges;
import lazuria.mods.bridge125.sites.StackTags;
import lazuria.mods.bridge125.sites.TextureSites;
import lazuria.mods.bridge125.translate.Api125;
import lazuria.mods.bridge125.translate.ModTranslation;
import lazuria.mods.modloader.ModArchives;
import lazuria.tests.RunTests;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.FieldVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * The 1.2.5 bridge on the fixture mod ({@code src/playtest/probes/fixtures/mod125}), written in the 1.2.5
 * client's official names: it is claimed, translated into both runtime namespaces, and run on the
 * official Beta 1.7.3 client, where its block, item, recipes and names work through the game's own
 * code. What Beta or the bridge lacks is refused by name.
 */
public final class Bridge125Tests {
    private static final String MOD = "mod_LazuriaRuby";
    private static TreeMap<String, byte[]> fixture;

    private Bridge125Tests() {
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    public static void testClaimsTheFixtureAndLeavesBetaMods() throws Exception {
        Archive fixture = new ArchiveFile("ruby.zip", Paths.get("ruby.zip"), "1", Archive.Origin.MODS, 0, fixture());
        Archive jarMod = new ArchiveFile("ruby.zip", Paths.get("ruby.zip"), "1", Archive.Origin.JARMODS, 0, fixture());
        Bridge125Adapter adapter = new Bridge125Adapter();
        check(adapter.classify(fixture, Refusals.client()).owns(), "a 1.2.5 mod is claimed");
        check(Bridge125Adapter.modClasses(fixture).equals(Collections.singletonList(MOD)), "its mod class");
        check(ModArchives.modClasses(fixture).isEmpty(), "the Beta ModLoader adapter leaves it");
        check(!adapter.classify(jarMod, Refusals.client()).owns(), "jar-mods are not claimed");
        TreeMap<String, byte[]> nested = fixture();
        nested.put(MOD + "$1.class", nested.get("LazuriaRubyItem.class"));
        Archive withNested = new ArchiveFile("ruby.zip", Paths.get("ruby.zip"), "1", Archive.Origin.MODS, 0, nested);
        check(ModArchives.modClasses(withNested).isEmpty(), "a nested mod_X$1 class does not make it a Beta mod");
        check(Bridge125Adapter.modClasses(withNested).equals(Collections.singletonList(MOD)), "nor a 1.2.5 mod class");
    }

    public static void testClaimsPackagedModsWithAnInheritedShape() throws Exception {
        Archive packaged = new ArchiveFile("p.zip", Paths.get("p.zip"), "1", Archive.Origin.MODS, 0,
                Refusals.packaged(false));
        check(new Bridge125Adapter().classify(packaged, Refusals.client()).owns(), "a packaged 1.2.5 mod is claimed");
        check(Bridge125Adapter.modClasses(packaged).equals(Collections.singletonList("pkg/mod_Packaged")),
                "its mod class, not the abstract parent: " + Bridge125Adapter.modClasses(packaged));
        ModTranslation.Result ok = ModTranslation.translate(Refusals.packaged(false),
                Collections.singletonList("pkg/mod_Packaged"), tiny(), "clientOfficial", mappings("intermediary"),
                game("intermediary")::get, api("intermediary")::get);
        check(ok.problems.isEmpty(), "an array's clone() is the JDK's: " + ok.problems);
        ModTranslation.Result tick = ModTranslation.translate(Refusals.packaged(true),
                Collections.singletonList("pkg/mod_Packaged"), tiny(), "clientOfficial", mappings("intermediary"),
                game("intermediary")::get, api("intermediary")::get);
        check(String.join("\n", tick.problems).contains("pkg/mod_Packaged\toverrides the BaseMod callback receiveChatPacket"),
                "a callback a parent class overrides is seen: " + tick.problems);
    }

    public static void testTranslatesIntoIntermediaryNames() throws Exception {
        ModTranslation.Result result = translate("intermediary", fixture());
        check(result.problems.isEmpty(), "nothing refused: " + result.problems);
        ClassNode block = node(result.entries.get("LazuriaRubyBlock.class"));
        check(block.superName.equals("net/minecraft/unmapped/C_81592558"), "Block by its Calamus name: " + block.superName);
        boolean override = false;
        for (MethodNode m : block.methods) {
            override |= m.name.equals("m_79262324") && m.desc.equals("(I)I");
        }
        check(override, "the 1.2.5 sprite override a_ takes Beta's intermediary name");
        check(node(result.entries.get(MOD + ".class")).superName.equals(Api125.of("BaseMod")),
                "the main class extends the relocated BaseMod");
    }

    public static void testSeesTheClassesOfOther125Archives() throws Exception {
        TreeMap<String, byte[]> mod = new TreeMap<>();
        Map<String, byte[]> library = new TreeMap<>();
        for (Map.Entry<String, byte[]> e : fixture().entrySet()) {
            if (e.getKey().startsWith(MOD)) {
                mod.put(e.getKey(), e.getValue());
            } else {
                library.put(e.getKey().replace(".class", ""), e.getValue());
            }
        }
        check(String.join("\n", translate("intermediary", mod).problems).contains("bridge125.library\t" + MOD
                + "\tnames LazuriaRubyBlock"), "alone, the mod misses the block class of the other archive");
        ModTranslation.Result together = ModTranslation.translate(mod, library, Collections.singletonList(MOD), tiny(),
                "clientOfficial", mappings("intermediary"), game("intermediary")::get, api("intermediary")::get);
        check(together.problems.isEmpty(), "with the other 1.2.5 archive beside it: " + together.problems);
        check(together.entries.keySet().equals(mod.keySet()), "only its own classes are translated: "
                + together.entries.keySet());
    }

    public static void testLeavesOutAnIntegrationWithAModNotInstalled() throws Exception {
        TreeMap<String, byte[]> archive = Refusals.packaged(false);
        archive.put("pkg/bc/Integration.class", Refusals.subclass("pkg/bc/Integration", "othermod/Api", null));
        archive.put("pkg/bc/Module.class", Refusals.subclass("pkg/bc/Module", "java/lang/Object", "pkg/bc/Integration"));
        ModTranslation.Result alone = ModTranslation.translate(archive, Collections.singletonList("pkg/mod_Packaged"),
                tiny(), "clientOfficial", mappings("intermediary"), game("intermediary")::get, api("intermediary")::get);
        check(alone.problems.isEmpty(), "a class no mod class names, of a mod not installed, is no finding: "
                + alone.problems);
        check(alone.unloaded.equals(new java.util.TreeSet<>(Arrays.asList("pkg/bc/Integration", "pkg/bc/Module"))),
                "it and the class naming it are left out: " + alone.unloaded);
        check(!alone.entries.containsKey("pkg/bc/Integration.class") && alone.entries.containsKey(
                "pkg/mod_Packaged.class"), "they are not translated: " + alone.entries.keySet());
        archive.put("pkg/mod_Named.class", Refusals.subclass("pkg/mod_Named", "pkg/mod_Packaged", "pkg/bc/Module"));
        ModTranslation.Result named = ModTranslation.translate(archive, Collections.singletonList("pkg/mod_Named"),
                tiny(), "clientOfficial", mappings("intermediary"), game("intermediary")::get, api("intermediary")::get);
        check(String.join("\n", named.problems).contains("bridge125.library\tpkg/bc/Integration\tnames othermod/Api"),
                "a class the mod reaches keeps its finding: " + named.problems);
    }

    public static void testTheFixtureWorksOnTheBetaClient() throws Exception {
        RuntimeMappings m = mappings("clientOfficial");
        ModTranslation.Result result = translate("clientOfficial", fixture());
        check(result.problems.isEmpty(), "nothing refused: " + result.problems);
        ClassLoader game = client(result.entries);
        RegistryTable registries = new RegistryTable(null);
        game.loadClass("lazuria.mods.bridge125.api.Mods").getMethod("load", List.class, Registries.class)
                .invoke(null, Collections.singletonList(MOD), registries);
        Game beta = new Game(m, game);
        Object block = Array.get(beta.staticField("C_81592558", "f_44428008"), 200);
        check(block != null && block.getClass().getName().equals("LazuriaRubyBlock"), "block 200 is the mod's");
        Object item = Array.get(beta.staticField("C_98888256", "f_38445253"), 3356);
        check(item != null && item.getClass().getName().equals("LazuriaRubyItem"), "item 3356 is the mod's");
        Method sprite = beta.method("C_81592558", "m_07414817", "(II)I");
        check((Integer) sprite.invoke(block, 1, 0) == 23 && (Integer) sprite.invoke(block, 0, 0) == 22,
                "Beta's sprite lookup reaches the mod's 1.2.5 override");
        Object language = beta.method("C_16154270", "m_56062593", "()Lnet/minecraft/unmapped/C_16154270;").invoke(null);
        Method translate = beta.method("C_16154270", "m_77288988", "(Ljava/lang/String;)Ljava/lang/String;");
        check("Ruby Block".equals(translate.invoke(language, "tile.lazuriaRubyBlock.name"))
                && "Ruby".equals(translate.invoke(language, "item.lazuriaRuby.name")), "names in the language table");
        Object[] grid = new Object[9];
        Arrays.fill(grid, beta.stack(3356, 1));
        check(beta.idOf(beta.craft(grid)) == 200, "nine rubies craft the ruby block");
        Object[] one = new Object[9];
        one[4] = beta.stack(200, 1);
        Object rubies = beta.craft(one);
        check(beta.idOf(rubies) == 3356 && beta.sizeOf(rubies) == 9, "the block crafts back into nine rubies");
        Object smelting = beta.method("C_13858042", "m_49255699", "()Lnet/minecraft/unmapped/C_13858042;").invoke(null);
        Object smelted = beta.method("C_13858042", "m_22042144", "(I)Lnet/minecraft/unmapped/C_88708284;")
                .invoke(smelting, 3356);
        check(beta.idOf(smelted) == 264, "a ruby smelts into a diamond");
        Class<?> callbacks = game.loadClass("lazuria.mods.bridge125.api.Callbacks");
        Method fuel = callbacks.getMethod("fuel", Object.class, int.class);
        check(Integer.valueOf(1600).equals(fuel.invoke(null, beta.stack(3356, 1), 0)), "a ruby burns: addFuel");
        check(fuel.invoke(null, beta.stack(3356, 1), 300) == null, "the furnace's own burn time stands");
        check(fuel.invoke(null, beta.stack(1, 1), 0) == null, "no mod burns stone");
        callbacks.getMethod("smelted", Object.class, Object.class).invoke(null, null, smelted);
        check(game.loadClass(MOD).getField("smelted").getInt(null) == 1, "takenFromFurnace reaches the mod");
        check(registries.snapshot().toString().equals("[BLOCK 200 bridge-1.2.5:" + MOD + " LazuriaRubyBlock, ITEM 3356 "
                + "bridge-1.2.5:" + MOD + " LazuriaRubyItem]"), "the registry facade records both: " + registries.snapshot());
    }

    /** The official Beta client (package access opened as the host does), the bridge API and the translated mod. */
    static ClassLoader client(Map<String, byte[]> translated) throws Exception {
        Map<String, byte[]> classes = new TreeMap<>();
        for (Map.Entry<String, byte[]> e : Jars.read(Paths.get(RunTests.inputs[3])).entrySet()) {
            classes.put(e.getKey(), e.getKey().endsWith(".class") ? packageOpen(e.getValue()) : e.getValue());
        }
        classes.putAll(Jars.read(apiJar("clientOfficial")));
        classes.putAll(translated);
        StackTags tags = new StackTags(mappings("clientOfficial"));
        classes.computeIfPresent(tags.target() + ".class", tags::transform);
        StackMerges merges = new StackMerges(mappings("clientOfficial"));
        for (String target : merges.targets()) {
            classes.computeIfPresent(target + ".class", (name, bytes) -> merges.transform(target, bytes));
        }
        BlockModels models = new BlockModels(mappings("clientOfficial"));
        classes.computeIfPresent(models.target() + ".class", models::transform);
        ForgeSites forge = new ForgeSites(mappings("clientOfficial"));
        for (String target : forge.targets()) {
            classes.computeIfPresent(target + ".class", forge::transform);
        }
        TextureSites textures = new TextureSites(mappings("clientOfficial"));
        for (String target : textures.targets()) {
            classes.computeIfPresent(target + ".class", textures::transform);
        }
        CallSites calls = new CallSites(mappings("clientOfficial"));
        for (String target : calls.targets()) {
            classes.computeIfPresent(target + ".class", (name, bytes) -> calls.transform(target, bytes));
        }
        ItemModelSites models125 = new ItemModelSites(mappings("clientOfficial"));
        for (String target : models125.targets()) {
            classes.computeIfPresent(target + ".class", (name, bytes) -> models125.transform(target, bytes));
        }
        return new ClassLoader(Bridge125Tests.class.getClassLoader()) {
            @Override
            protected Class<?> findClass(String name) throws ClassNotFoundException {
                byte[] bytes = classes.get(name.replace('.', '/') + ".class");
                if (bytes == null) {
                    throw new ClassNotFoundException(name);
                }
                return defineClass(name, bytes, 0, bytes.length);
            }

            @Override
            public InputStream getResourceAsStream(String name) {
                byte[] bytes = classes.get(name.startsWith("/") ? name.substring(1) : name);
                return bytes == null ? super.getResourceAsStream(name) : new java.io.ByteArrayInputStream(bytes);
            }
        };
    }

    public static void testTranslates125OnlyClassesAndConstantsFromThePlayersJar() throws Exception {
        Game125 jar = Game125.of(StandIn125.jar());
        ModTranslation.Result result = ModTranslation.translate(StandIn125.user(false), Collections.emptyMap(),
                Collections.singletonList(StandIn125.USER), tiny(), "clientOfficial", mappings("clientOfficial"),
                game("clientOfficial")::get, api("clientOfficial")::get, jar);
        check(result.problems.isEmpty(), "nothing refused: " + result.problems);
        check(result.game125.keySet().equals(new java.util.TreeSet<>(Arrays.asList("C_83334639.class",
                "Lazuria125Content$pb$bm.class"))), "the damage source class and the stone bricks' holder: "
                + result.game125.keySet());
        check(result.content.equals(new java.util.TreeSet<>(Collections.singletonList("Lazuria125Content$pb$bm"))),
                "one constant to build: " + result.content);
        ClassNode damage = fullNode(result.game125.get("C_83334639.class"));
        check(damage.fields.stream().anyMatch(f -> f.name.equals("f_38698910")), "its own members take intermediary"
                + " names, which no Beta member has");
        Map<String, byte[]> all = new TreeMap<>(result.entries);
        all.putAll(result.game125);
        all.putAll(jar.resources());
        ClassLoader game = client(all);
        RegistryTable registries = new RegistryTable(null);
        game.loadClass("lazuria.mods.bridge125.api.era.Vanilla").getMethod("build", List.class,
                Registries.class).invoke(null, new java.util.ArrayList<>(result.content), registries);
        Game beta = new Game(mappings("clientOfficial"), game);
        Object block = Array.get(beta.staticField("C_81592558", "f_44428008"), 98);
        check(block != null && block.getClass() == beta.type("C_81592558"), "block 98 is a Beta Block: " + block);
        check(Array.get(beta.staticField("C_98888256", "f_38445253"), 98) != null, "with its block item");
        Class<?> user = game.loadClass(StandIn125.USER);
        check(user.getMethod("stone").invoke(null) == block, "the mod's Block.STONE_BRICKS is that block");
        check((Boolean) user.getMethod("generic").invoke(null), "the translated damage source runs");
        check(registries.snapshot().toString().contains("BLOCK 98 " + "bridge-1.2.5:minecraft-1.2.5"),
                "recorded in the registry facade: " + registries.snapshot());
        Object language = beta.method("C_16154270", "m_56062593", "()Lnet/minecraft/unmapped/C_16154270;").invoke(null);
        Method translate = beta.method("C_16154270", "m_77288988", "(Ljava/lang/String;)Ljava/lang/String;");
        check("Stone Bricks".equals(translate.invoke(language, "tile.stonebricksmooth.name")),
                "named from the 1.2.5 language file");
        ModTranslation.Result inter = ModTranslation.translate(StandIn125.user(false), Collections.emptyMap(),
                Collections.singletonList(StandIn125.USER), tiny(), "clientOfficial", mappings("intermediary"),
                game("intermediary")::get, api("intermediary")::get, jar);
        check(inter.problems.isEmpty() && inter.game125.containsKey("net/minecraft/unmapped/C_83334639.class"),
                "in intermediary names the class joins the game's package: " + inter.game125.keySet() + inter.problems);
    }

    public static void testSkipsTheTickOfATileEntityThatCannotUpdate() throws Exception {
        ModTranslation.Result result = ModTranslation.translate(StandIn125.quietTile(), Collections.emptyMap(),
                Collections.<String>emptyList(), tiny(), "clientOfficial", mappings("clientOfficial"),
                game("clientOfficial")::get, api("clientOfficial")::get);
        check(result.problems.isEmpty(), "a TileEntity's canUpdate() is bridged: " + result.problems);
        ClassLoader game = client(result.entries);
        Object tile = game.loadClass("TileQuiet").getConstructor().newInstance();
        Method tick = new Game(mappings("clientOfficial"), game).method("C_40735137", "m_60917416", "()V");
        Field on = tile.getClass().getField("on");
        Field ticks = tile.getClass().getField("ticks");
        tick.invoke(tile);
        check(ticks.getInt(tile) == 0, "Beta's tick skips it while canUpdate() is false");
        on.setBoolean(tile, true);
        tick.invoke(tile);
        tick.invoke(tile);
        check(ticks.getInt(tile) == 2, "and runs it while it is true: " + ticks.getInt(tile));
        ModTranslation.Result inter = ModTranslation.translate(StandIn125.quietTile(), Collections.emptyMap(),
                Collections.<String>emptyList(), tiny(), "clientOfficial", mappings("intermediary"),
                game("intermediary")::get, api("intermediary")::get);
        check(inter.problems.isEmpty(), "in intermediary names too: " + inter.problems);
        ModTranslation.Result idle = ModTranslation.translate(StandIn125.quietTile("TileIdle", true),
                Collections.emptyMap(), Collections.<String>emptyList(), tiny(), "clientOfficial",
                mappings("clientOfficial"), game("clientOfficial")::get, api("clientOfficial")::get);
        ClassLoader quiet = client(idle.entries);
        Object still = quiet.loadClass("TileIdle").getConstructor().newInstance();
        // an empty updateEntity() kept no stack: the guard's own load must fit (Railcraft's TileStructureSignal)
        new Game(mappings("clientOfficial"), quiet).method("C_40735137", "m_60917416", "()V").invoke(still);
    }

    public static void testRefusesWhatThe125JarCannotGive() throws Exception {
        ModTranslation.Result crooked = ModTranslation.translate(StandIn125.user(true), Collections.emptyMap(),
                Collections.singletonList(StandIn125.USER), tiny(), "clientOfficial", mappings("intermediary"),
                game("intermediary")::get, api("intermediary")::get, Game125.of(StandIn125.jar()));
        check(crooked.problems.size() == 1 && crooked.problems.first().startsWith("bridge125.missing-member\t"
                + StandIn125.USER + "\tuses the 1.2.5 member pb.bn"), "a constant built through a local: "
                + crooked.problems);
        ModTranslation.Result none = ModTranslation.translate(StandIn125.user(false), Collections.emptyMap(),
                Collections.singletonList(StandIn125.USER), tiny(), "clientOfficial", mappings("intermediary"),
                game("intermediary")::get, api("intermediary")::get, Game125.absent("/game/versions/1.2.5/1.2.5.jar"));
        String all = String.join("\n", none.problems);
        check(all.contains("bridge125.missing-class\t" + StandIn125.USER + "\tnames the 1.2.5 class md"),
                "without the JAR the class is missing: " + all);
        check(all.contains("bridge125.client-jar\t" + StandIn125.USER + "\t") && all.contains(
                "put Mojang's 1.2.5 client.jar at /game/versions/1.2.5/1.2.5.jar"), "and the finding says where: " + all);
        check(!Game125.read(Paths.get("src/test/java/lazuria/tests/RunTests.java")).present(),
                "another file is not taken for the 1.2.5 JAR");
    }

    public static void testRefusesWhatBetaOrTheBridgeLacks() throws Exception {
        SortedMap<String, byte[]> entries = new TreeMap<>();
        entries.put("mod_Broken.class", Refusals.broken());
        ModTranslation.Result result = ModTranslation.translate(entries, Collections.singletonList("mod_Broken"),
                tiny(), "clientOfficial", mappings("intermediary"), game("intermediary")::get, api("intermediary")::get);
        String all = String.join("\n", result.problems);
        check(result.entries.isEmpty(), "nothing is translated when anything is refused");
        check(all.contains("bridge125.missing-class\tmod_Broken\tnames the 1.2.5 class aic"), "a 1.2.5-only class: " + all);
        check(all.contains("bridge125.missing-member\tmod_Broken\tuses the 1.2.5 member yr.bx Lyr; (net/minecraft/"
                + "unmapped/C_98888256.f_01382254)"), "a 1.2.5-only field of a shared class: " + all);
        check(all.contains("bridge125.unbridged\tmod_Broken\tcalls the 1.2.5 API ModLoader.genericContainerRemoval"),
                "a ModLoader method the bridge lacks: " + all);
        check(all.contains("bridge125.unbridged\tmod_Broken\toverrides the BaseMod callback receiveChatPacket"),
                "a callback the bridge does not call: " + all);
        check(all.contains("bridge125.unbridged\tmod_Broken\tnames the 1.2.5 API class forge/ITextureLoadHandler"),
                "a Forge class the bridge lacks: " + all);
        check(all.contains("bridge125.unbridged\tmod_Broken\tcalls the 1.2.5 API forge/MinecraftForge.getRandomDungeonMob"),
                "a Forge member the bridge lacks: " + all);
        check(all.contains("bridge125.library\tmod_Broken\tnames buildcraft/api/BuildCraftAPI"), "another mod: " + all);
        check(all.contains("bridge125.client-jar\tmod_Broken\t"), "a 1.2.5-only class needs the 1.2.5 JAR: " + all);
        check(result.problems.size() == 8, "eight problems: " + all);
    }

    public static void testRunsTheForgeApiOnTheBetaClient() throws Exception {
        java.nio.file.Path config = Files.createTempDirectory("lazuria-forge125").resolve("config/LazuriaForge.cfg");
        System.setProperty("lazuria.test.config", config.toString());
        TreeMap<String, byte[]> entries = fixture();
        entries.putAll(ForgeFixture.mod());
        ModTranslation.Result result = ModTranslation.translate(entries, Collections.singletonList(ForgeFixture.MOD),
                tiny(), "clientOfficial", mappings("clientOfficial"), game("clientOfficial")::get,
                api("clientOfficial")::get);
        check(result.problems.isEmpty(), "nothing refused: " + result.problems);
        boolean redirected = false;
        for (MethodNode m : fullNode(result.entries.get(ForgeFixture.MOD + ".class")).methods) {
            for (org.objectweb.asm.tree.AbstractInsnNode insn : m.instructions) {
                redirected |= insn instanceof org.objectweb.asm.tree.MethodInsnNode
                        && ((org.objectweb.asm.tree.MethodInsnNode) insn).owner.endsWith("api/era/Tesselators");
            }
        }
        check(redirected, "1.2.5's int Tesselator.end() goes to the bridge's helper");
        ClassLoader game = client(result.entries);
        RegistryTable registries = new RegistryTable(null);
        game.loadClass("lazuria.mods.bridge125.api.Mods").getMethod("load", List.class, Registries.class)
                .invoke(null, Collections.singletonList(ForgeFixture.MOD), registries);
        Game beta = new Game(mappings("clientOfficial"), game);
        Object block = Array.get(beta.staticField("C_81592558", "f_44428008"), 255);
        check(block != null && block.getClass().getName().equals("LazuriaRubyBlock"),
                "Forge's id 300 does not fit Beta: the highest free id, 255, is taken");
        String saved = new String(Files.readAllBytes(config), "ISO-8859-1");
        check(saved.startsWith("# Configuration file\r\n") && saved.contains("block {\r\n   copperBlock=255\r\n}")
                && saved.contains("general {\r\n   glow=true\r\n}"), "the configuration in Forge's layout: " + saved);
        Object ores = game.loadClass("lazuria.mods.bridge125.api.forge.oredict.OreDictionary")
                .getMethod("getOres", String.class).invoke(null, "blockCopper");
        check(((List<?>) ores).size() == 1, "the block is in the ore dictionary");
        check(registries.snapshot().toString().equals("[BLOCK 255 bridge-1.2.5:" + ForgeFixture.MOD + " LazuriaRubyBlock]"),
                "the registry facade records the block: " + registries.snapshot());
    }

    public static void testMergesStacksAs125ContainersDo() throws Exception {
        ClassLoader game = client(new TreeMap<>());
        Game beta = new Game(mappings("clientOfficial"), game);
        beta.staticField("C_81592558", "f_44428008"); // Block's initialiser fills the block items
        Class<?> inventory = beta.type("C_22967193");
        Object chest = inventory.getConstructor(String.class, int.class).newInstance("chest", 27);
        Object player = inventory.getConstructor(String.class, int.class).newInstance("player", 36);
        Class<?> anyInventory = beta.type("C_43616774");
        Object menu = beta.type("C_04419417").getConstructor(anyInventory, anyInventory).newInstance(player, chest);
        Method slot = beta.method("C_46053237", "m_89372629", "(I)Lnet/minecraft/unmapped/C_12356698;");
        Method get = beta.method("C_12356698", "m_96527510", "()Lnet/minecraft/unmapped/C_88708284;");
        Method set = beta.method("C_12356698", "m_06487241", "(Lnet/minecraft/unmapped/C_88708284;)V");
        set.invoke(slot.invoke(menu, 0), beta.stack(1, 30));
        Object moving = beta.stack(1, 50);
        Method move = game.loadClass("lazuria.mods.bridge125.api.era.Menus").getMethod("moveItem",
                beta.type("C_46053237"), beta.type("C_88708284"), int.class, int.class, boolean.class);
        check((Boolean) move.invoke(null, menu, moving, 0, 27, false), "something moved");
        check(beta.sizeOf(get.invoke(slot.invoke(menu, 0))) == 64 && beta.sizeOf(get.invoke(slot.invoke(menu, 1))) == 16
                && beta.sizeOf(moving) == 0, "the stack fills slot 0, then the first empty slot");
        ModTranslation.Result result = ModTranslation.translate(ForgeFixture.menu(), Collections.<String>emptyList(),
                tiny(), "clientOfficial", mappings("clientOfficial"), game("clientOfficial")::get,
                api("clientOfficial")::get);
        check(result.problems.isEmpty(), "nothing refused: " + result.problems);
        java.util.Set<String> calls = new java.util.TreeSet<>();
        for (MethodNode m : fullNode(result.entries.get("PlainMenu.class")).methods) {
            for (org.objectweb.asm.tree.AbstractInsnNode insn : m.instructions) {
                if (insn instanceof org.objectweb.asm.tree.MethodInsnNode) {
                    org.objectweb.asm.tree.MethodInsnNode call = (org.objectweb.asm.tree.MethodInsnNode) insn;
                    calls.add(call.owner.substring(call.owner.lastIndexOf('/') + 1) + "." + call.name);
                }
            }
        }
        check(calls.equals(new java.util.TreeSet<>(Arrays.asList("Menus.moveItem", "Inventories.onOpen"))),
                "mergeItemStack and openChest go to the bridge's helpers: " + calls);
        boolean named = false;
        for (MethodNode m : fullNode(result.entries.get("PlainChest.class")).methods) {
            named |= m.name.equals("m_92895068");
        }
        check(named, "a mod's openChest keeps the intermediary name the helper calls");
    }

    public static void testGivesItemStacksTheTag() throws Exception {
        ClassLoader game = client(new TreeMap<>());
        Game beta = new Game(mappings("clientOfficial"), game);
        beta.staticField("C_81592558", "f_44428008");
        String compound = "Lnet/minecraft/unmapped/C_74087615;";
        Class<?> nbt = beta.type("C_74087615");
        Class<?> stacks = game.loadClass("lazuria.mods.bridge125.api.era.ItemStacks");
        Method setNbt = stacks.getMethod("setNbt", beta.type("C_88708284"), nbt);
        Method getNbt = stacks.getMethod("getNbt", beta.type("C_88708284"));
        Method putInt = beta.method("C_74087615", "m_20318863", "(Ljava/lang/String;I)V");
        Method getInt = beta.method("C_74087615", "m_35587574", "(Ljava/lang/String;)I");
        Object charge = nbt.getConstructor().newInstance();
        putInt.invoke(charge, "charge", 7);
        Object stack = beta.stack(1, 10);
        setNbt.invoke(null, stack, charge);
        Object saved = nbt.getConstructor().newInstance();
        beta.method("C_88708284", "m_58480627", "(" + compound + ")" + compound).invoke(stack, saved);
        Object loaded = stacks.getMethod("fromNbt", nbt).invoke(null, saved);
        check(beta.sizeOf(loaded) == 10 && (Integer) getInt.invoke(getNbt.invoke(null, loaded), "charge") == 7,
                "the tag is saved and loaded with the stack");
        Object copy = beta.method("C_88708284", "m_73216943", "()Lnet/minecraft/unmapped/C_88708284;").invoke(stack);
        Object half = beta.method("C_88708284", "m_67861752", "(I)Lnet/minecraft/unmapped/C_88708284;").invoke(stack, 5);
        check(getNbt.invoke(null, copy) != charge && (Integer) getInt.invoke(getNbt.invoke(null, half), "charge") == 7,
                "copy and split carry a copy of the tag");
        Method matches = beta.method("C_88708284", "m_08870726", "(Lnet/minecraft/unmapped/C_88708284;)Z");
        Object plain = beta.stack(1, 5);
        check((Boolean) matches.invoke(stack, copy) == false && (Boolean) matches.invoke(stack, half),
                "stacks match only with equal tags");
        check(!(Boolean) matches.invoke(stack, plain), "a tagged stack does not match an untagged one");
        ModTranslation.Result result = ModTranslation.translate(ForgeFixture.tags(), Collections.<String>emptyList(),
                tiny(), "clientOfficial", mappings("clientOfficial"), game("clientOfficial")::get,
                api("clientOfficial")::get);
        check(result.problems.isEmpty(), "nothing refused: " + result.problems);
        java.util.Set<String> calls = new java.util.TreeSet<>();
        for (MethodNode m : fullNode(result.entries.get("TagUser.class")).methods) {
            for (org.objectweb.asm.tree.AbstractInsnNode insn : m.instructions) {
                if (insn instanceof org.objectweb.asm.tree.MethodInsnNode) {
                    org.objectweb.asm.tree.MethodInsnNode call = (org.objectweb.asm.tree.MethodInsnNode) insn;
                    calls.add(call.owner.substring(call.owner.lastIndexOf('/') + 1) + "." + call.name);
                }
            }
        }
        check(calls.equals(new java.util.TreeSet<>(Arrays.asList("ItemStacks.hasNbt", "ItemStacks.getNbt",
                "ItemStacks.setNbt", "ItemStacks.fromNbt", "ItemStacks.nbt", "Nbts.copy", "Nbts.compress",
                "Nbts.decompress"))), "the tag members go to the bridge's helpers: " + calls);
    }

    public static void testDrawsBlocksAndItemsFromTheirOwnTextureFiles() throws Exception {
        ModTranslation.Result result = ModTranslation.translate(ForgeFixture.textures(),
                Collections.<String>emptyList(), tiny(), "clientOfficial", mappings("clientOfficial"),
                game("clientOfficial")::get, api("clientOfficial")::get);
        check(result.problems.isEmpty(), "getTextureFile and ITextureProvider are bridged: " + result.problems);
        Map<String, byte[]> translated = new TreeMap<>();
        result.entries.forEach((k, v) -> translated.put(k, v));
        ClassLoader game = client(translated);
        Game beta = new Game(mappings("clientOfficial"), game);
        beta.staticField("C_81592558", "f_44428008");
        Class<?> textures = game.loadClass("lazuria.mods.bridge125.api.era.Textures");
        Method file = textures.getMethod("file", String.class, int.class);
        Object item = game.loadClass("TexItem").getConstructor(int.class).newInstance(3000);
        check(file.invoke(null, "/gui/items.png", 3256).equals("/tex.png"), "the item's own file");
        check(file.invoke(null, "/terrain.png", 1).equals("/terrain.png"), "a Beta block keeps the terrain");
        Class<?> user = game.loadClass("TexUser");
        Object apple = ((Object[]) beta.staticField("C_98888256", "f_38445253"))[260];
        check(user.getMethod("item", beta.type("C_98888256")).invoke(null, item).equals("/tex.png")
                && user.getMethod("item", beta.type("C_98888256")).invoke(null, apple).equals("/gui/items.png"),
                "a mod asks an item for its file");
        user.getMethod("set", beta.type("C_98888256"), String.class).invoke(null, apple, "/apples.png");
        check(file.invoke(null, "/gui/items.png", 260).equals("/apples.png"), "setTextureFile is kept");
        Object stone = ((Object[]) beta.staticField("C_81592558", "f_44428008"))[1];
        check(user.getMethod("block", beta.type("C_81592558")).invoke(null, stone).equals("/terrain.png"),
                "a block's default file");
        TextureSites sites = new TextureSites(mappings("clientOfficial"));
        int patched = 0;
        for (String target : sites.targets()) {
            org.objectweb.asm.tree.ClassNode node = fullNode(sites.transform(target,
                    game("clientOfficial").get(target)));
            for (MethodNode m : node.methods) {
                new org.objectweb.asm.tree.analysis.Analyzer<>(new org.objectweb.asm.tree.analysis.BasicVerifier())
                        .analyze(node.name, m);
                for (org.objectweb.asm.tree.AbstractInsnNode insn : m.instructions) {
                    patched += insn instanceof org.objectweb.asm.tree.MethodInsnNode
                            && ((org.objectweb.asm.tree.MethodInsnNode) insn).owner.endsWith("/Textures") ? 1 : 0;
                }
            }
        }
        check(patched == 10, "the hand, dropped and slot items bind through the helper and chunks draw through it: "
                + patched);
    }

    /** Every particle of the drawn layers and the end of their batch go through the bridge, which picks a block's file. */
    public static void testABlocksBitsAreDrawnFromItsFile() throws Exception {
        lazuria.mods.bridge125.sites.ParticleSites sites = new lazuria.mods.bridge125.sites.ParticleSites(mappings("clientOfficial"));
        for (String target : sites.targets()) {
            List<String> asked = new java.util.ArrayList<>();
            for (MethodNode m : fullNode(sites.transform(target, game("clientOfficial").get(target))).methods) {
                new org.objectweb.asm.tree.analysis.Analyzer<>(new org.objectweb.asm.tree.analysis.BasicVerifier())
                        .analyze(target, m);
                for (org.objectweb.asm.tree.AbstractInsnNode insn : m.instructions) {
                    if (insn instanceof org.objectweb.asm.tree.MethodInsnNode
                            && ((org.objectweb.asm.tree.MethodInsnNode) insn).owner.endsWith("/BlockBits")) {
                        asked.add(((org.objectweb.asm.tree.MethodInsnNode) insn).name);
                    }
                }
            }
            check(asked.equals(java.util.Arrays.asList("draw", "end")), "asked: " + asked);
        }
    }

    public static void testDrawsModBlockModels() throws Exception {
        ModTranslation.Result result = ModTranslation.translate(ForgeFixture.models(), Collections.<String>emptyList(),
                tiny(), "clientOfficial", mappings("clientOfficial"), game("clientOfficial")::get,
                api("clientOfficial")::get);
        check(result.problems.isEmpty(), "renderWorldBlock and renderInvBlock are called: " + result.problems);
        ClassLoader game = client(new TreeMap<>(result.entries));
        Game beta = new Game(mappings("clientOfficial"), game);
        beta.staticField("C_81592558", "f_44428008");
        Class<?> mod = game.loadClass("ModelMod");
        Class<?> loader = game.loadClass("lazuria.mods.bridge125.api.ModLoader");
        Class<?> base = game.loadClass("lazuria.mods.bridge125.api.BaseMod");
        int type = (Integer) loader.getMethod("getUniqueBlockModelID", base, boolean.class).invoke(null,
                mod.getConstructor().newInstance(), true);
        Class<?> models = game.loadClass("lazuria.mods.bridge125.api.era.Models");
        Class<?> renderer = beta.type("C_03670941");
        Class<?> block = beta.type("C_81592558");
        Class<?> view = beta.type("C_46108969");
        check((Boolean) models.getMethod("item3d", boolean.class, int.class).invoke(null, false, type)
                && !(Boolean) models.getMethod("item3d", boolean.class, int.class).invoke(null, false, type + 1),
                "the mod's type draws its item as a block, another unknown type does not");
        check((Boolean) models.getMethod("renderWorld", renderer, view, int.class, int.class, int.class, block, int.class)
                .invoke(null, null, null, 0, 0, 0, null, type), "the mod draws its type in the world");
        models.getMethod("renderInventory", renderer, block, int.class, int.class).invoke(null, null, null, 5, type);
        check(mod.getField("drawn").getInt(null) == 5, "the mod draws its item");
        Object stone = ((Object[]) beta.staticField("C_81592558", "f_44428008"))[1];
        check(!(Boolean) models.getMethod("world", boolean.class, renderer, view, block, int.class, int.class, int.class)
                .invoke(null, false, null, null, stone, 0, 0, 0), "Beta's own types keep Beta's answer");
        BlockModels patch = new BlockModels(mappings("clientOfficial"));
        org.objectweb.asm.tree.ClassNode node = fullNode(patch.transform(patch.target(),
                game("clientOfficial").get(patch.target())));
        java.util.Set<String> helpers = new java.util.TreeSet<>();
        for (MethodNode m : node.methods) {
            new org.objectweb.asm.tree.analysis.Analyzer<>(new org.objectweb.asm.tree.analysis.BasicVerifier())
                    .analyze(node.name, m);
            for (org.objectweb.asm.tree.AbstractInsnNode insn : m.instructions) {
                if (insn instanceof org.objectweb.asm.tree.MethodInsnNode
                        && ((org.objectweb.asm.tree.MethodInsnNode) insn).owner.endsWith("/Models")) {
                    helpers.add(((org.objectweb.asm.tree.MethodInsnNode) insn).name);
                }
            }
        }
        check(helpers.equals(new java.util.TreeSet<>(Arrays.asList("face", "world", "inventory", "item3d"))),
                "the block renderer's faces and three returns reach the helper: " + helpers);
    }

    public static void testRefusesAForgeHookBetaNeverCalls() throws Exception {
        ModTranslation.Result result = ModTranslation.translate(new TreeMap<>(ForgeFixture.hook()),
                Collections.<String>emptyList(), tiny(), "clientOfficial", mappings("intermediary"),
                game("intermediary")::get, api("intermediary")::get);
        check(String.join("\n", result.problems).contains("bridge125.unhooked\tHookBlock\toverrides the Forge 1.2.5 hook "
                + "getChanceToEncourageFire"), "an override Beta would never call is refused: " + result.problems);
        check(result.problems.size() == 1, "addCreativeItems is not refused (Beta has no creative inventory): "
                + result.problems);
        TreeMap<String, byte[]> creative = ForgeFixture.hook();
        ClassNode block = fullNode(creative.get("HookBlock.class"));
        block.methods.removeIf(m -> m.name.equals("getChanceToEncourageFire"));
        ClassWriter writer = new ClassWriter(0);
        block.accept(writer);
        creative.put("HookBlock.class", writer.toByteArray());
        ModTranslation.Result ok = ModTranslation.translate(creative, Collections.<String>emptyList(), tiny(),
                "clientOfficial", mappings("intermediary"), game("intermediary")::get, api("intermediary")::get);
        check(ok.problems.isEmpty(), "nothing refused: " + ok.problems);
        boolean toSuper = false;
        for (MethodNode m : fullNode(ok.entries.get("HookBlock.class")).methods) {
            for (org.objectweb.asm.tree.AbstractInsnNode insn : m.instructions) {
                toSuper |= insn instanceof org.objectweb.asm.tree.MethodInsnNode
                        && ((org.objectweb.asm.tree.MethodInsnNode) insn).name.equals("blockSuper");
            }
        }
        check(toSuper, "super.addCreativeItems goes to Forge's default, not back to the override");
    }

    static ClassNode fullNode(byte[] bytes) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        return node;
    }

    static ModTranslation.Result translate(String runtime, SortedMap<String, byte[]> entries) throws Exception {
        return ModTranslation.translate(entries, Collections.singletonList(MOD), tiny(), "clientOfficial",
                mappings(runtime), game(runtime)::get, api(runtime)::get);
    }

    private static TreeMap<String, byte[]> fixture() throws Exception {
        if (fixture == null) {
            fixture = Refusals.compileFixture(Paths.get("src/playtest/probes/fixtures/mod125"));
        }
        return new TreeMap<>(fixture);
    }

    static java.nio.file.Path apiJar(String runtime) {
        return Paths.get(RunTests.inputs[7], "classes", "bridge125-game-" + runtime + ".jar");
    }

    static InputStream tiny() throws Exception {
        try (ZipFile calamus = new ZipFile(RunTests.inputs[6])) {
            return new java.io.ByteArrayInputStream(Jars.drain(calamus.getInputStream(
                    calamus.getEntry("mappings/mappings.tiny"))));
        }
    }

    /** Runtime game classes by internal name. */
    static Map<String, byte[]> game(String runtime) throws Exception {
        Map<String, byte[]> out = new TreeMap<>();
        String jar = RunTests.inputs[runtime.equals("intermediary") ? 1 : 3];
        for (Map.Entry<String, byte[]> e : Jars.read(Paths.get(jar)).entrySet()) {
            out.put(e.getKey().replace(".class", ""), e.getValue());
        }
        return out;
    }

    static Map<String, byte[]> api(String runtime) throws Exception {
        Map<String, byte[]> out = new TreeMap<>();
        for (Map.Entry<String, byte[]> e : Jars.read(apiJar(runtime)).entrySet()) {
            out.put(e.getKey().replace(".class", ""), e.getValue());
        }
        return out;
    }

    static RuntimeMappings mappings(String runtime) throws Exception {
        Map<String, byte[]> game = game(runtime);
        RuntimeMappings mappings = new RuntimeMappings(runtime, "clientOfficial", game::get,
                Files.createTempDirectory("lazuria-bridge125"));
        try (ZipFile calamus = new ZipFile(RunTests.inputs[4]);
                InputStream tiny = calamus.getInputStream(calamus.getEntry("mappings/mappings.tiny"))) {
            mappings.addTiny(tiny, "intermediary", "clientOfficial");
        }
        return mappings;
    }

    private static ClassNode node(byte[] bytes) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, ClassReader.SKIP_CODE);
        return node;
    }

    /** Package-private game members made public, as the Ornithe host's package-access widening does. */
    private static byte[] packageOpen(byte[] bytes) {
        ClassWriter writer = new ClassWriter(0);
        new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9, writer) {
            @Override
            public FieldVisitor visitField(int access, String name, String desc, String signature, Object value) {
                return super.visitField(open(access), name, desc, signature, value);
            }

            @Override
            public MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] ex) {
                return super.visitMethod(open(access), name, desc, signature, ex);
            }
        }, 0);
        return writer.toByteArray();
    }

    private static int open(int access) {
        int visibility = Opcodes.ACC_PUBLIC | Opcodes.ACC_PROTECTED | Opcodes.ACC_PRIVATE;
        return (access & visibility) == 0 ? access | Opcodes.ACC_PUBLIC : access;
    }

    /** The official Beta client, reached by Calamus names. */
    static final class Game {
        private final RuntimeMappings m;
        private final ClassLoader loader;

        Game(RuntimeMappings m, ClassLoader loader) {
            this.m = m;
            this.loader = loader;
        }

        Class<?> type(String calamus) throws ClassNotFoundException {
            return loader.loadClass(m.mapClass("intermediary", "net/minecraft/unmapped/" + calamus).replace('/', '.'));
        }

        Object staticField(String owner, String field) throws Exception {
            Field f = type(owner).getDeclaredField(m.mapField("intermediary", "net/minecraft/unmapped/" + owner, field, null));
            f.setAccessible(true);
            return f.get(null);
        }

        Method method(String owner, String name, String desc) throws Exception {
            String full = "net/minecraft/unmapped/" + owner;
            String runtime = m.mapMethod("intermediary", full, name, desc);
            org.objectweb.asm.Type wanted = org.objectweb.asm.Type.getMethodType(m.mapDescriptor("intermediary", desc));
            for (Method method : type(owner).getDeclaredMethods()) {
                if (method.getName().equals(runtime) && org.objectweb.asm.Type.getType(method).equals(wanted)) {
                    method.setAccessible(true);
                    return method;
                }
            }
            throw new NoSuchMethodException(owner + "." + name + desc);
        }

        Object stack(int id, int size) throws Exception {
            return type("C_88708284").getConstructor(int.class, int.class, int.class).newInstance(id, size, 0);
        }

        int idOf(Object stack) throws Exception {
            return stack == null ? -1 : (Integer) intField(stack, "f_59294634");
        }

        int sizeOf(Object stack) throws Exception {
            return (Integer) intField(stack, "f_60602012");
        }

        private Object intField(Object stack, String name) throws Exception {
            Field f = type("C_88708284").getDeclaredField(m.mapField("intermediary", "net/minecraft/unmapped/C_88708284",
                    name, null));
            f.setAccessible(true);
            return f.get(stack);
        }

        /** The crafting manager's result for a 3x3 grid, through the game's own recipe matching. */
        Object craft(Object[] stacks) throws Exception {
            Object manager = method("C_70737137", "m_32081319", "()Lnet/minecraft/unmapped/C_70737137;").invoke(null);
            return method("C_70737137", "m_28042030", "(Lnet/minecraft/unmapped/C_11727459;)Lnet/minecraft/unmapped/"
                    + "C_88708284;").invoke(manager, grid(stacks));
        }

        /** A 3x3 crafting grid holding the stacks, with no menu. */
        Object grid(Object[] stacks) throws Exception {
            Class<?> inventory = type("C_11727459");
            Object grid = inventory.getDeclaredConstructors()[0].newInstance(null, 3, 3);
            Field items = inventory.getDeclaredField(m.mapField("intermediary", "net/minecraft/unmapped/C_11727459",
                    "f_82775355", null));
            items.setAccessible(true);
            Object array = items.get(grid);
            for (int i = 0; i < 9; i++) {
                Array.set(array, i, stacks[i]);
            }
            return grid;
        }
    }
}
