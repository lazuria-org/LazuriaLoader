package lazuria.mods.patches.commands;

import java.io.File;
import java.io.InputStream;
import java.util.HashMap;
import lazuria.multiplayer.modcode.PlayerOwnFiles;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.tree.ClassNode;

public final class CommandFilesTests extends ClassLoader {
    private CommandFilesTests() {
        super(CommandFilesTests.class.getClassLoader());
    }

    public static final class Commands {
        public String ep;
        public static HashMap<String, Integer> WAYPOINTS;

        public Commands(String name) {
            ep = name;
            WAYPOINTS = new HashMap<>();
        }

        public File saveSettings(File world) {
            return new File(world, "settings");
        }

        public Integer place(int value) {
            return WAYPOINTS.put("mine", value);
        }
    }

    public static void testAnotherLoginLeavesTheFirstWaypointAlone() throws Exception {
        ClassNode node = new ClassNode();
        try (InputStream in = Commands.class.getResourceAsStream("CommandFilesTests$Commands.class")) {
            new ClassReader(in).accept(node, 0);
        }
        if (!CommandFilesPatch.separate(node)) {
            throw new AssertionError("no file patch");
        }
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        node.accept(w);
        byte[] code = w.toByteArray();
        Class<?> type = new CommandFilesTests().defineClass(null, code, 0, code.length);
        Object first = type.getConstructor(String.class).newInstance("one");
        type.getMethod("place", int.class).invoke(first, 10);
        Object other = type.getConstructor(String.class).newInstance("two");
        type.getMethod("place", int.class).invoke(other, 20);
        if (!Integer.valueOf(10).equals(type.getMethod("place", int.class).invoke(first, 11))) {
            throw new AssertionError("shared waypoint");
        }
        java.util.function.BiFunction<Object, File, File> before = PlayerOwnFiles.own;
        try {
            PlayerOwnFiles.own = (p, f) -> new File((String) p, f.getName());
            if (!new File("one", "settings").equals(type.getMethod("saveSettings", File.class)
                    .invoke(first, new File("world")))) {
                throw new AssertionError("shared settings");
            }
        } finally {
            PlayerOwnFiles.own = before;
        }
    }
}
