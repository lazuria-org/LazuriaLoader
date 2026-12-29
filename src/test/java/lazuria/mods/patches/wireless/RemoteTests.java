package lazuria.mods.patches.wireless;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.tree.ClassNode;

public final class RemoteTests extends ClassLoader {
    public static final RemoteTests GAME = new RemoteTests();
    public static final List<String> EVENTS = new ArrayList<>();
    public String current = "host";

    private RemoteTests() {
        super(RemoteTests.class.getClassLoader());
    }

    public static RemoteTests game() {
        return GAME;
    }

    public void off(String world, int frequency) {
        EVENTS.add(world + frequency);
    }

    public static final class Button implements Runnable {
        public String world;
        public int frequency;

        @Override
        public void run() {
            if (world != null) {
                int tuned = frequency;
                EVENTS.add(game().current);
                EVENTS.add(game().current);
                try {
                    Thread.sleep(1000);
                } catch (InterruptedException error) {
                    throw new AssertionError(error);
                }
                game().off(game().current, tuned);
            }
        }
    }

    public static void testTwoPulsesEndInTheWorldAndOnTheFrequencyThatStartedThem() throws Exception {
        ClassNode node = new ClassNode();
        try (InputStream in = Button.class.getResourceAsStream("RemoteTests$Button.class")) {
            new ClassReader(in).accept(node, 0);
        }
        if (!RemotePatch.pulse(node)) {
            throw new AssertionError("no split");
        }
        ClassWriter out = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        node.accept(out);
        byte[] bytes = out.toByteArray();
        Class<?> button = new RemoteTests().defineClass(null, bytes, 0, bytes.length);
        EVENTS.clear();
        for (int i = 0; i < 2; i++) {
            Runnable task = (Runnable) button.getConstructor().newInstance();
            button.getField("world").set(task, i == 0 ? "a" : "b");
            button.getField("frequency").set(task, i);
            task.run();
            button.getField("frequency").set(task, 7);
            RemotePatch.advance();
        }
        for (int i = 2; i < 20; i++) {
            RemotePatch.advance();
        }
        if (!EVENTS.equals(Arrays.asList("a", "a", "b", "b", "a0"))) {
            throw new AssertionError(EVENTS);
        }
        RemotePatch.advance();
        if (!EVENTS.get(5).equals("b1")) {
            throw new AssertionError(EVENTS);
        }
    }
}
