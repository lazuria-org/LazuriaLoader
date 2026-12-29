package lazuria.mods.bridge125;

import java.lang.reflect.Array;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.SortedMap;
import java.util.TreeMap;
import lazuria.mods.bridge125.jar125.Game125;
import lazuria.mods.bridge125.translate.ModTranslation;
import lazuria.mods.bridge125.translate.Namespace125;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

/**
 * The bridge's Forge ModLoader (FML) and Forge 1.2.5 API surface on the official Beta client, with
 * stand-in mod classes written as bytecode in the 1.2.5 client's names.
 */
public final class Era125ApiTests {
    private Era125ApiTests() {
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    public static void testAKeyInAScreenWaitsForRelease() throws Exception {
        Class<?> press = Bridge125Tests.client(new TreeMap<>()).loadClass("lazuria.mods.bridge125.api.Keys$Press");
        java.lang.reflect.Constructor<?> create = press.getDeclaredConstructor(boolean.class);
        create.setAccessible(true);
        Method send = press.getDeclaredMethod("send", boolean.class, boolean.class);
        send.setAccessible(true);
        for (boolean repeats : new boolean[] {true, false}) {
            Object key = create.newInstance(repeats);
            check(!(Boolean) send.invoke(key, true, true), "typing in a screen");
            check(!(Boolean) send.invoke(key, true, false), "still held after closing");
            check(!(Boolean) send.invoke(key, false, false), "released");
            check((Boolean) send.invoke(key, true, false), "a new press");
            check((Boolean) send.invoke(key, true, false) == repeats, "the mod chooses repeat");
            check(!(Boolean) send.invoke(key, true, true), "opened a screen mid-press");
            check(!(Boolean) send.invoke(key, true, false), "no delayed repeat");
        }
    }

    public static void testMovesA125ArchiveWhoseClassesAClassicModHas() throws Exception {
        Map<String, java.util.Set<String>> era = new java.util.LinkedHashMap<>();
        era.put("core.zip", new java.util.TreeSet<>(Arrays.asList("mod_Core", "buildcraft/Core", "net/minecraft/client/Minecraft")));
        era.put("module.zip", new java.util.TreeSet<>(Arrays.asList("mod_Module", "buildcraft/Module")));
        era.put("chests.zip", new java.util.TreeSet<>(Arrays.asList("mod_Chests", "chests/Chest")));
        java.util.Set<String> classic = new java.util.HashSet<>(Arrays.asList("mod_Core", "net/minecraft/client/Minecraft"));
        Map<String, List<String>> why = new TreeMap<>();
        Map<String, String> moves = Namespace125.moves(era, classic,
                "net/minecraft/client/Minecraft"::equals, why);
        check(why.keySet().equals(new java.util.TreeSet<>(Arrays.asList("core.zip", "module.zip"))),
                "the colliding archive and the one sharing its package move, the other stays: " + why);
        check(why.get("core.zip").equals(Collections.singletonList("mod_Core")), "the collision is named");
        check("era125/buildcraft/Module".equals(moves.get("buildcraft/Module")) && "era125/mod_Core".equals(
                moves.get("mod_Core")) && !moves.containsKey("net/minecraft/client/Minecraft")
                && !moves.containsKey("mod_Chests"), "a game class and an unmoved archive keep their names: " + moves);
        ClassWriter cw = new ClassWriter(0);
        cw.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC, "buildcraft/Module", null, "buildcraft/Core", null);
        MethodVisitor m = cw.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "names", "()[Ljava/lang/Object;",
                null, null);
        m.visitCode();
        m.visitLdcInsn("buildcraft.Core");
        m.visitLdcInsn("mod_Core");
        m.visitLdcInsn("chests.Chest");
        m.visitInsn(Opcodes.ACONST_NULL);
        m.visitInsn(Opcodes.ARETURN);
        m.visitMaxs(3, 0);
        m.visitEnd();
        cw.visitEnd();
        SortedMap<String, byte[]> entries = new TreeMap<>();
        entries.put("buildcraft/Module.class", cw.toByteArray());
        entries.put("buildcraft/module.png", new byte[] {1});
        SortedMap<String, byte[]> moved = new Namespace125(moves).entries(entries);
        check(moved.keySet().equals(new java.util.TreeSet<>(Arrays.asList("era125/buildcraft/Module.class",
                "buildcraft/module.png"))), "classes move, resources stay: " + moved.keySet());
        org.objectweb.asm.tree.ClassNode node = new org.objectweb.asm.tree.ClassNode();
        new org.objectweb.asm.ClassReader(moved.get("era125/buildcraft/Module.class")).accept(node, 0);
        List<Object> strings = new java.util.ArrayList<>();
        for (org.objectweb.asm.tree.AbstractInsnNode insn : node.methods.get(0).instructions) {
            if (insn instanceof org.objectweb.asm.tree.LdcInsnNode) {
                strings.add(((org.objectweb.asm.tree.LdcInsnNode) insn).cst);
            }
        }
        check("era125/buildcraft/Core".equals(node.superName), "its parent moves with it: " + node.superName);
        check(strings.equals(Arrays.asList("era125.buildcraft.Core", "era125.mod_Core", "chests.Chest")),
                "the strings that spell a moved class follow it: " + strings);
    }

    public static void testReadsGameFieldsByTheir125Index() throws Exception {
        Map<String, byte[]> jar = new TreeMap<>();
        jar.put("hb.class", chest125());
        ModTranslation.Result result = ModTranslation.translate(fmlUser(), Collections.emptyMap(),
                Collections.singletonList("mod_Fml"), Bridge125Tests.tiny(), "clientOfficial",
                Bridge125Tests.mappings("clientOfficial"), Bridge125Tests.game("clientOfficial")::get,
                Bridge125Tests.api("clientOfficial")::get, Game125.of(jar));
        check(result.problems.isEmpty(), "nothing refused: " + result.problems);
        String chest = Bridge125Tests.mappings("clientOfficial").mapClass("intermediary",
                "net/minecraft/unmapped/C_51369719");
        check(result.fields.size() == 2 && result.fields.get(0).startsWith(chest + "\t0\tp\t" + chest + ".")
                && result.fields.get(1).equals(chest + "\t1\ta\t-"), "1.2.5's chest contents is a Beta field, its"
                + " adjacency flag is not: " + result.fields);
        ClassLoader game = Bridge125Tests.client(result.entries);
        game.loadClass("lazuria.mods.bridge125.api.fml.common.PrivateFields").getMethod("table", List.class)
                .invoke(null, result.fields);
        Bridge125Tests.Game beta = new Bridge125Tests.Game(Bridge125Tests.mappings("clientOfficial"), game);
        beta.staticField("C_81592558", "f_44428008");
        Object box = beta.type("C_51369719").getConstructor().newInstance();
        Object stone = beta.stack(1, 3);
        for (Method m : box.getClass().getDeclaredMethods()) {
            if (m.getReturnType() == void.class && Arrays.equals(m.getParameterTypes(),
                    new Class<?>[] {int.class, beta.type("C_88708284")})) {
                m.invoke(box, 0, stone);
            }
        }
        Class<?> user = game.loadClass("FmlUser");
        check(Array.get(user.getMethod("contents", Object.class).invoke(null, box), 0) == stone,
                "ReflectionHelper's field 0 of the chest is its contents");
        try {
            user.getMethod("adjacent", Object.class).invoke(null, box);
            check(false, "a 1.2.5 field Beta lacks is refused");
        } catch (InvocationTargetException refused) {
            check(refused.getCause().getMessage().contains("is not on Beta 1.7.3"), "named: " + refused.getCause());
        }
        Object mod = game.loadClass("mod_Fml").getConstructor().newInstance();
        Object metadata = user.getMethod("metadata", Object.class).invoke(null, mod);
        check("mod_Fml".equals(metadata.getClass().getField("modId").get(metadata)), "FML's container of the mod");
        check(user.getMethod("metadata", Object.class).invoke(null, mod) == metadata, "one container per mod");
    }

    public static void testMatchesOreDictionaryRecipes() throws Exception {
        ClassLoader game = Bridge125Tests.client(new TreeMap<>());
        Bridge125Tests.Game beta = new Bridge125Tests.Game(Bridge125Tests.mappings("clientOfficial"), game);
        beta.staticField("C_81592558", "f_44428008");
        Class<?> stackType = beta.type("C_88708284");
        Class<?> ores = game.loadClass("lazuria.mods.bridge125.api.forge.oredict.OreDictionary");
        ores.getMethod("registerOre", String.class, stackType).invoke(null, "stoneish", beta.stack(4, 1));
        Object result = beta.stack(1, 1);
        Object shaped = game.loadClass("lazuria.mods.bridge125.api.forge.oredict.ShapedOreRecipe")
                .getConstructor(stackType, Object[].class).newInstance(result, (Object) new Object[] {"ab", 'a',
                    "stoneish", 'b', beta.stack(3, 1)});
        Object late = beta.stack(1, 1);
        ores.getMethod("registerOre", String.class, stackType).invoke(null, "stoneish", late);
        Method matches = beta.method("C_30892219", "m_52363298", "(Lnet/minecraft/unmapped/C_11727459;)Z");
        check((Boolean) matches.invoke(shaped, grid(beta, 0, beta.stack(4, 1), beta.stack(3, 1))), "cobblestone, dirt");
        check((Boolean) matches.invoke(shaped, grid(beta, 4, beta.stack(1, 1), beta.stack(3, 1))),
                "stone joined the ore name after the recipe; any offset");
        check((Boolean) matches.invoke(shaped, grid(beta, 0, beta.stack(3, 1), beta.stack(4, 1))), "mirrored");
        check(!(Boolean) matches.invoke(shaped, grid(beta, 0, beta.stack(4, 1), beta.stack(4, 1))), "dirt is asked");
        Object shapeless = game.loadClass("lazuria.mods.bridge125.api.forge.oredict.ShapelessOreRecipe")
                .getConstructor(stackType, Object[].class).newInstance(result, (Object) new Object[] {"stoneish",
                    beta.stack(3, 1)});
        check((Boolean) matches.invoke(shapeless, grid(beta, 6, beta.stack(3, 1), beta.stack(4, 1))), "shapeless");
        check(!(Boolean) matches.invoke(shapeless, grid(beta, 0, beta.stack(3, 1), null)), "one ingredient short");
    }

    /** A 3x3 grid with {@code first} at {@code slot} and {@code second} right of it. */
    private static Object grid(Bridge125Tests.Game beta, int slot, Object first, Object second) throws Exception {
        Object[] stacks = new Object[9];
        stacks[slot] = first;
        stacks[slot + 1] = second;
        return beta.grid(stacks);
    }

    /** A stand-in 1.2.5 TileEntityChest: its contents {@code p}, then the adjacency flag {@code a}. */
    private static byte[] chest125() {
        ClassWriter cw = new ClassWriter(0);
        cw.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC, "hb", null, "kw", new String[] {"io"});
        cw.visitField(Opcodes.ACC_PRIVATE, "p", "[Laan;", null, null).visitEnd();
        cw.visitField(Opcodes.ACC_PUBLIC, "a", "Z", null, null).visitEnd();
        cw.visitEnd();
        return cw.toByteArray();
    }

    /**
     * {@code mod_Fml}, a mod, and {@code FmlUser}: {@code contents(chest)} and {@code adjacent(chest)}
     * through FML's ReflectionHelper by index, {@code metadata(mod)} through FML's container.
     */
    private static SortedMap<String, byte[]> fmlUser() {
        SortedMap<String, byte[]> out = new TreeMap<>();
        ClassWriter mod = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        mod.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, "mod_Fml", null, "BaseMod", null);
        MethodVisitor init = mod.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        init.visitCode();
        init.visitVarInsn(Opcodes.ALOAD, 0);
        init.visitMethodInsn(Opcodes.INVOKESPECIAL, "BaseMod", "<init>", "()V", false);
        init.visitInsn(Opcodes.RETURN);
        init.visitMaxs(0, 0);
        init.visitEnd();
        MethodVisitor version = mod.visitMethod(Opcodes.ACC_PUBLIC, "getVersion", "()Ljava/lang/String;", null, null);
        version.visitCode();
        version.visitLdcInsn("1");
        version.visitInsn(Opcodes.ARETURN);
        version.visitMaxs(0, 0);
        version.visitEnd();
        MethodVisitor load = mod.visitMethod(Opcodes.ACC_PUBLIC, "load", "()V", null, null);
        load.visitCode();
        load.visitInsn(Opcodes.RETURN);
        load.visitMaxs(0, 0);
        load.visitEnd();
        mod.visitEnd();
        out.put("mod_Fml.class", mod.toByteArray());
        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        cw.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, "FmlUser", null, "java/lang/Object", null);
        for (int index = 0; index < 2; index++) {
            MethodVisitor m = cw.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, index == 0 ? "contents"
                    : "adjacent", "(Ljava/lang/Object;)Ljava/lang/Object;", null, null);
            m.visitCode();
            m.visitLdcInsn(Type.getObjectType("hb"));
            m.visitVarInsn(Opcodes.ALOAD, 0);
            m.visitInsn(index == 0 ? Opcodes.ICONST_0 : Opcodes.ICONST_1);
            m.visitMethodInsn(Opcodes.INVOKESTATIC, "cpw/mods/fml/common/ReflectionHelper", "getPrivateValue",
                    "(Ljava/lang/Class;Ljava/lang/Object;I)Ljava/lang/Object;", false);
            m.visitInsn(Opcodes.ARETURN);
            m.visitMaxs(0, 0);
            m.visitEnd();
        }
        MethodVisitor m = cw.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "metadata",
                "(Ljava/lang/Object;)Ljava/lang/Object;", null, null);
        m.visitCode();
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitTypeInsn(Opcodes.CHECKCAST, "cpw/mods/fml/common/modloader/BaseMod");
        m.visitMethodInsn(Opcodes.INVOKESTATIC, "cpw/mods/fml/common/modloader/ModLoaderModContainer", "findContainerFor",
                "(Lcpw/mods/fml/common/modloader/BaseMod;)Lcpw/mods/fml/common/ModContainer;", false);
        m.visitMethodInsn(Opcodes.INVOKEINTERFACE, "cpw/mods/fml/common/ModContainer", "getMetadata",
                "()Lcpw/mods/fml/common/ModMetadata;", true);
        m.visitInsn(Opcodes.ARETURN);
        m.visitMaxs(0, 0);
        m.visitEnd();
        cw.visitEnd();
        out.put("FmlUser.class", cw.toByteArray());
        return out;
    }
}
