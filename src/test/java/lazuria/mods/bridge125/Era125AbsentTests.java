package lazuria.mods.bridge125;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.Arrays;
import java.util.Collections;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import lazuria.core.archive.Jars;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * The 1.2.5 classes the bridge names itself ({@code Vanilla.type}). Such a class is translated only when an installed mod
 * refers to it, so a game of a few mods has none of them: BuildCraft with a pipe mod stopped at a player's first tick on
 * the abilities {@code Flight} looked up. Every pack with more mods hid it.
 */
public final class Era125AbsentTests {
    private static final String API = "lazuria/mods/bridge125/api/";
    /** The places that look one up, each with why none is missing there. A new one belongs here once that is known. */
    private static final TreeSet<String> KNOWN = new TreeSet<>(Arrays.asList(
            // only a mod's code calls it, with the class in what it calls or gives
            "TileUpdates.received", "era/ArmorTiers.addArmorMaterial", "era/Items.raritySuper", "era/MobAi.make",
            "era/MobEffects.bind", "era/MobEffects.potion", "era/ModelPiece.cubes", "era/Mobs.damages",
            "era/Mobs.mobTypeSuper", "era/Players.abilities", "era/Players.hunger", "era/Players.useAction",
            "era/Skies.villages",
            // a potion a mod gave
            "era/MobEffects.undead",
            // armor of a mod's (ISpecialArmor), whose methods take it
            "era/Armors.bypassesArmor", "era/Armors.method", "era/Armors.source",
            // a player that has abilities, which a mod asked for
            "era/moves/Flight.ability",
            // an answer without it: no cause, no enchantment, no chest model
            "era/EnchantEffects.helper", "era/EnchantEffects.protect", "era/Models.chests",
            "era/damage/Causes.lambda", "era/Mobs.source"));

    /** Holds what it looked up as it loads, and is asked only for a player that has abilities. */
    private static final String HOLDER = API + "era/moves/Flight$Known.class";

    private Era125AbsentTests() {
    }

    /** A mod's static map by the world, as IC2 keeps its work: the world that was left goes out of it, the other stays. */
    @SuppressWarnings("unchecked")
    public static void testAWorldThatWasLeftIsForgotten() throws Exception {
        ClassWriter mod = new ClassWriter(0);
        mod.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC, "KeepsWorlds", null, "java/lang/Object", null);
        mod.visitField(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "work", "Ljava/util/Map;", null, null).visitEnd();
        MethodVisitor start = mod.visitMethod(Opcodes.ACC_STATIC, "<clinit>", "()V", null, null);
        start.visitCode();
        start.visitTypeInsn(Opcodes.NEW, "java/util/HashMap");
        start.visitInsn(Opcodes.DUP);
        start.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/util/HashMap", "<init>", "()V", false);
        start.visitFieldInsn(Opcodes.PUTSTATIC, "KeepsWorlds", "work", "Ljava/util/Map;");
        start.visitInsn(Opcodes.RETURN);
        start.visitMaxs(2, 0);
        start.visitEnd();
        mod.visitEnd();
        ClassWriter late = new ClassWriter(0); // one whose map is made later, with no initializer of its own
        late.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC, "KeepsLater", null, "java/lang/Object", null);
        late.visitField(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "work", "Ljava/util/HashMap;", null, null).visitEnd();
        late.visitEnd();
        TreeMap<String, byte[]> archive = new TreeMap<>();
        archive.put("KeepsWorlds.class", mod.toByteArray());
        archive.put("KeepsLater.class", late.toByteArray());
        ClassLoader game = Bridge125Tests.client(Bridge125Tests.translate("clientOfficial", archive).entries);
        Bridge125Tests.Game beta = new Bridge125Tests.Game(Bridge125Tests.mappings("clientOfficial"), game);
        java.lang.reflect.Field unsafe = Class.forName("sun.misc.Unsafe").getDeclaredField("theUnsafe");
        unsafe.setAccessible(true);
        java.lang.reflect.Method bare = Class.forName("sun.misc.Unsafe").getMethod("allocateInstance", Class.class);
        Object left = bare.invoke(unsafe.get(null), beta.type("C_64041439"));
        Object stays = bare.invoke(unsafe.get(null), beta.type("C_64041439"));
        Map<Object, Object> work = (Map<Object, Object>) game.loadClass("KeepsWorlds").getField("work").get(null);
        game.loadClass("KeepsLater").getField("work").set(null, new java.util.HashMap<Object, Object>());
        Map<Object, Object> later = (Map<Object, Object>) game.loadClass("KeepsLater").getField("work").get(null);
        for (Map<Object, Object> map : Arrays.asList(work, later)) {
            map.put(left, "waiting");
            map.put(stays, "waiting");
            map.put("no world", 1);
        }
        Class<?> events = game.loadClass("lazuria.mods.bridge125.api.era.ForgeEvents");
        Object retired = new Object();
        Object other = new Object();
        work.put(retired, "old player");
        work.put(other, "still playing");
        events.getMethod("playerLeft", Object.class).invoke(null, retired);
        if (work.containsKey(retired) || !work.containsKey(other) || !work.containsKey(left)) {
            throw new AssertionError("a respawn retires only that player");
        }
        work.remove(other);
        events.getMethod("worldLeft", Object.class).invoke(null, left);
        for (Map<Object, Object> map : Arrays.asList(work, later)) {
            if (map.containsKey(left) || !map.containsKey(stays) || map.size() != 2) {
                throw new AssertionError("only the world that was left goes: " + map.size());
            }
        }
    }

    /** Each class of the bridge starts where no mod refers to 1.2.5's: what it looks up as it loads is there for all. */
    public static void testTheBridgeLoadsWhereNoModRefersTo125() throws Exception {
        ClassLoader game = Bridge125Tests.client(Collections.<String, byte[]>emptyMap());
        TreeSet<String> stopped = new TreeSet<>();
        int loaded = 0;
        for (String name : api().keySet()) {
            try {
                Class.forName(name.replace(".class", "").replace('/', '.'), true, game);
                loaded++;
            } catch (LinkageError | ClassNotFoundException error) { // the windowless client has no item table, no window
                StringWriter why = new StringWriter();
                error.printStackTrace(new PrintWriter(why));
                if (why.toString().contains("the translated 1.2.5 class") && !name.equals(HOLDER)) {
                    stopped.add(name);
                }
            }
        }
        if (!stopped.isEmpty() || loaded < 100) {
            throw new AssertionError("they look up a 1.2.5 class as they load: " + stopped + "; loaded " + loaded);
        }
    }

    /** A new lookup is looked at once: who comes there where no mod refers to that class? */
    public static void testEachLookupOfA125ClassIsKnown() throws Exception {
        TreeSet<String> found = new TreeSet<>();
        for (Map.Entry<String, byte[]> e : api().entrySet()) {
            ClassNode node = new ClassNode();
            new ClassReader(e.getValue()).accept(node, ClassReader.SKIP_DEBUG);
            for (MethodNode method : node.methods) {
                for (AbstractInsnNode insn : method.instructions.toArray()) {
                    if (insn instanceof MethodInsnNode && ((MethodInsnNode) insn).owner.equals(API + "era/Vanilla")
                            && ((MethodInsnNode) insn).name.equals("type")) {
                        found.add(e.getKey().substring(API.length()).replace(".class", "") + "." + method.name.replaceAll(
                                "\\$.*", ""));
                    }
                }
            }
        }
        TreeSet<String> unknown = new TreeSet<>(found);
        unknown.removeAll(KNOWN);
        TreeSet<String> gone = new TreeSet<>(KNOWN);
        gone.removeAll(found);
        if (!unknown.isEmpty() || !gone.isEmpty()) {
            throw new AssertionError("lookups to look at: " + unknown + "; no longer there: " + gone);
        }
    }

    private static Map<String, byte[]> api() throws Exception {
        Map<String, byte[]> out = new java.util.TreeMap<>(Jars.read(Bridge125Tests.apiJar("clientOfficial")));
        out.keySet().removeIf(name -> !name.startsWith(API) || !name.endsWith(".class"));
        return out;
    }
}
