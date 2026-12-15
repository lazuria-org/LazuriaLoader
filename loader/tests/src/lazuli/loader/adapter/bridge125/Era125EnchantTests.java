package lazuli.loader.adapter.bridge125;

import java.util.Arrays;
import java.util.Collections;
import java.util.Set;
import java.util.TreeSet;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * What 1.2.5's enchantments do on the official Beta client: Beta's player and item stack ask the bridge's
 * enchantment effects ({@link EnchantSites}).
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
}
