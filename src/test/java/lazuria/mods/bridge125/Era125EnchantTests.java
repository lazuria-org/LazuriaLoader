package lazuria.mods.bridge125;

import java.util.Arrays;
import java.util.Collections;
import java.util.Set;
import java.util.TreeSet;
import lazuria.mods.bridge125.sites.EnchantSites;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * What 1.2.5's enchantments and experience do on the official Beta client: Beta's player and item stack ask the
 * bridge's enchantment effects ({@link EnchantSites}), and a player's experience is saved and read with it.
 */
public final class Era125EnchantTests {
    private Era125EnchantTests() {
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    public static void testBetasCombatAndWearAskTheEnchantmentEffects() throws Exception {
        EnchantSites sites = new EnchantSites(Bridge125Tests.mappings("clientOfficial"));
        Set<String> asked = new TreeSet<>();
        for (String target : sites.targets()) {
            byte[] patched = sites.transform(target, Bridge125Tests.game("clientOfficial").get(target));
            ClassNode node = Bridge125Tests.fullNode(patched);
            for (MethodNode m : node.methods) {
                new org.objectweb.asm.tree.analysis.Analyzer<>(new org.objectweb.asm.tree.analysis.BasicVerifier())
                        .analyze(node.name, m); // the patched method verifies
                for (AbstractInsnNode insn : m.instructions) {
                    if (insn instanceof MethodInsnNode && ((MethodInsnNode) insn).owner.endsWith("/EnchantEffects")) {
                        asked.add(((MethodInsnNode) insn).name);
                    }
                }
            }
        }
        check(asked.equals(new TreeSet<>(Arrays.asList("attackDamage", "hit", "attacker", "protect", "spared"))),
                "Beta's attack, damage and wear ask the enchantment effects: " + asked);
        ClassLoader game = Bridge125Tests.client(Collections.<String, byte[]>emptyMap());
        for (String target : sites.targets()) {
            Class.forName(target.replace('/', '.'), true, game); // the patched class loads
        }
    }

    /** A player with experience saves it under 1.2.5's keys and reads it back; one without saves no key. */
    public static void testAPlayersExperienceIsSavedAndRead() throws Exception {
        ClassLoader game = Bridge125Tests.client(Collections.<String, byte[]>emptyMap());
        Bridge125Tests.Game beta = new Bridge125Tests.Game(Bridge125Tests.mappings("clientOfficial"), game);
        Class<?> experience = game.loadClass("lazuria.mods.bridge125.api.era.Experience");
        Class<?> player = beta.type("C_40996800");
        Class<?> compound = beta.type("C_74087615");
        Object none = compound.getConstructor().newInstance();
        experience.getMethod("written", player, compound).invoke(null, null, none);
        check(none.toString().equals(compound.getConstructor().newInstance().toString()),
                "no experience, no key: " + none);
        experience.getMethod("add", player, int.class).invoke(null, null, 10);
        Object saved = compound.getConstructor().newInstance();
        experience.getMethod("written", player, compound).invoke(null, null, saved);
        experience.getMethod("level", player, int.class).invoke(null, null, 0);
        experience.getMethod("read", player, compound).invoke(null, null, saved);
        int level = (Integer) experience.getMethod("level", player).invoke(null, (Object) null);
        int total = (Integer) experience.getMethod("total", player).invoke(null, (Object) null);
        check(level == 1 && total == 10, "read back level 1 and 10 points: " + level + " " + total);
    }
}
