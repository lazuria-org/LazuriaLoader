package lazuria.mods.bridge125;

import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;

/** A classic mod can register a plain item as a pickaxe after the bridge has made its own tables. */
public final class Era125PackToolTests {
    private Era125PackToolTests() {
    }

    public static void testAClassicToolsLevelOnAModsOre() throws Exception {
        ClassWriter forge = new ClassWriter(0);
        forge.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC, "forge/ForgeHooks", null, "java/lang/Object", null);
        forge.visitField(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "toolClasses", "Ljava/util/HashMap;", null, null).visitEnd();
        forge.visitEnd();
        ClassLoader game = Bridge125Tests.client(Collections.singletonMap("forge/ForgeHooks.class", forge.toByteArray()));
        HashMap<Integer, Object> tools = new HashMap<>();
        game.loadClass("forge.ForgeHooks").getField("toolClasses").set(null, tools);
        Class<?> block = Class.forName("uu", true, game);
        Class<?> player = game.loadClass("gs");
        Class<?> stack = game.loadClass("iz");
        Class<?> inventory = game.loadClass("ix");
        Field field = Class.forName("sun.misc.Unsafe").getDeclaredField("theUnsafe");
        field.setAccessible(true);
        Object held = stack.getConstructor(int.class, int.class, int.class).newInstance(280, 1, 0);
        Object miner = Class.forName("sun.misc.Unsafe").getMethod("allocateInstance", Class.class)
                .invoke(field.get(null), game.loadClass("dc"));
        Object bag = inventory.getConstructor(player).newInstance(miner);
        player.getField("c").set(miner, bag);
        Array.set(inventory.getField("a").get(bag), 0, held);

        // Use stone as an ore with a rich vein and a common one. A stick has no tier of its own.
        Object ore = Array.get(block.getField("m").get(null), 1);
        Class<?> harvest = game.loadClass("lazuria.mods.bridge125.api.era.Harvest");
        Field ready = harvest.getDeclaredField("vanilla");
        ready.setAccessible(true);
        ready.set(null, true);
        Method level = harvest.getMethod("setLevel", block, int.class, String.class, int.class);
        level.invoke(null, ore, 0, "pickaxe", 2);
        level.invoke(null, ore, 5, "pickaxe", 0);
        Method drops = harvest.getMethod("toolHarvests", block, player, int.class);
        tools.put(280, Arrays.asList("pickaxe", 0));
        check(!(Boolean) drops.invoke(null, ore, miner, 5), "Beta keeps its answer on its own stone");
        game.loadClass("lazuria.mods.bridge125.api.era.RandomTicks").getMethod("era125", block).invoke(null, ore);
        check((Boolean) drops.invoke(null, ore, miner, 5), "the common ore takes wood");
        check(!(Boolean) drops.invoke(null, ore, miner, 0), "the rich ore needs iron");
        check((Boolean) harvest.getMethod("effective", stack, block, int.class).invoke(null, held, ore, 5),
                "the same tool class digs the ore fast");
        tools.put(280, Arrays.asList("pickaxe", 2));
        check((Boolean) drops.invoke(null, ore, miner, 0), "the mod raised the tool level");
        Object stick = Array.get(game.loadClass("gm").getField("c").get(null), 280);
        harvest.getMethod("setToolClass", game.loadClass("gm"), String.class, int.class).invoke(null, stick, "pickaxe", 1);
        check(!(Boolean) drops.invoke(null, ore, miner, 0), "a bridge registration takes precedence");
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
