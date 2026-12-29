package lazuria.mods.patches.buildcraft;

import java.io.InputStream;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.tree.ClassNode;

public final class BlueprintTests extends ClassLoader {
    private BlueprintTests() {
        super(BlueprintTests.class.getClassLoader());
    }

    public static final BlueprintTests GAME = new BlueprintTests();
    public String player;

    public static BlueprintTests game() {
        return GAME;
    }

    public static String getPlayerIndex(String player) {
        return player + ".list";
    }

    public static String getPlayerIndex(String player, long page) {
        return player + page;
    }

    public static final class Paged {
        public int progressIn;
        public String file;

        public void put(int slot, Object stack) {
            progressIn = 1;
        }

        public void finish() {
            file = getPlayerIndex(game().player, 1L);
        }
    }

    public static void testAnIndexWithAnotherArgumentIsLeftAlone() throws Exception {
        ClassNode node = new ClassNode();
        try (InputStream in = Paged.class.getResourceAsStream("BlueprintTests$Paged.class")) {
            new ClassReader(in).accept(node, 0);
        }
        if (BlueprintPatch.remember(node)) {
            throw new AssertionError("another index signature cannot use the saved player alone");
        }
    }

    public static final class Library {
        public int progressIn;
        public String file;

        public void put(int slot, Object stack) {
            if (slot == 0) {
                if (stack != null) {
                    progressIn = 1;
                } else {
                    progressIn = 0;
                }
            }
        }

        public void finish() {
            file = getPlayerIndex(game().player);
        }
    }

    public static void testBlueprintGoesToTheDepositorAfterTheyLeave() throws Exception {
        ClassNode node = new ClassNode();
        try (InputStream in = Library.class.getResourceAsStream("BlueprintTests$Library.class")) {
            new ClassReader(in).accept(node, 0);
        }
        if (!BlueprintPatch.remember(node)) {
            throw new AssertionError("no depositor");
        }
        if (BlueprintPatch.remember(node)) {
            throw new AssertionError("the same library acquired a second depositor field");
        }
        ClassWriter out = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        node.accept(out);
        byte[] bytes = out.toByteArray();
        Class<?> lib = new BlueprintTests().defineClass(null, bytes, 0, bytes.length);
        Object tile = lib.getConstructor().newInstance();
        for (String name : new String[] {"first", "second"}) {
            GAME.player = name;
            lib.getMethod("put", int.class, Object.class).invoke(tile, 0, new Object());
            GAME.player = "visitor";
            lib.getMethod("put", int.class, Object.class).invoke(tile, 0, null);
            lib.getMethod("finish").invoke(tile);
            if (!(name + ".list").equals(lib.getField("file").get(tile))) {
                throw new AssertionError("wrong library");
            }
        }
    }
}
