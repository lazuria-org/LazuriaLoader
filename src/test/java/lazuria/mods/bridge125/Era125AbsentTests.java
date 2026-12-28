package lazuria.mods.bridge125;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.Arrays;
import java.util.Collections;
import java.util.Map;
import java.util.TreeSet;
import lazuria.core.archive.Jars;
import org.objectweb.asm.ClassReader;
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
