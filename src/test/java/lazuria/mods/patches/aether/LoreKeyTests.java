package lazuria.mods.patches.aether;

import java.io.InputStream;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.analysis.Analyzer;
import org.objectweb.asm.tree.analysis.BasicVerifier;

public final class LoreKeyTests {
    public final String key_loreGain = new String("lore");
    private int dimension;
    private int book;

    public LoreKeyTests() {
        RegisterKey(this, key_loreGain, false);
    }

    private static void RegisterKey(Object mod, String key, boolean repeats) {
    }

    public void KeyboardEvent(String key) {
        if (key == key_loreGain) {
            book = dimension;
        }
    }

    public static void testALoreKeyUsesTheDimensionAtDelivery() throws Exception {
        ClassNode node = new ClassNode();
        try (InputStream in = LoreKeyTests.class.getResourceAsStream("LoreKeyTests.class")) {
            new ClassReader(in).accept(node, 0);
        }
        if (!LoreKeyPatch.route(node)) {
            throw new AssertionError("missed key");
        }
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        node.accept(writer);
        node = new ClassNode();
        new ClassReader(writer.toByteArray()).accept(node, 0);
        for (MethodNode m : node.methods) {
            new Analyzer<>(new BasicVerifier()).analyze(node.name, m);
        }
        LoreKeyTests mod = new LoreKeyTests();
        Runnable before = LoreKeyPatch.action;
        try {
            LoreKeyPatch.bind(mod, mod.key_loreGain);
            for (int d : new int[] {3, -1}) {
                mod.dimension = d;
                LoreKeyPatch.action.run();
                if (mod.book != d) {
                    throw new AssertionError("stale dimension");
                }
            }
        } finally {
            LoreKeyPatch.action = before;
        }
    }
}
