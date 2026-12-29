package lazuria.mods.patches.drawing;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import org.objectweb.asm.Type;

/** Boxes that a mod's own thread marks reach the game's list on the game's thread. */
public final class RedrawMarksTests extends ClassLoader {
    private RedrawMarksTests() {
        super(RedrawMarksTests.class.getClassLoader());
    }

    /** Stands for the world's picture. */
    public static class Picture {
        public final List<String> list = new ArrayList<>();

        public void mark(int x1, int y1, int z1, int x2, int y2, int z2) {
            list.add(x1 + " " + z2 + " " + Thread.currentThread().getName());
        }

        public boolean draw(Object camera, boolean all) {
            return !list.isEmpty();
        }
    }

    public static void testAnotherThreadsMarksWaitForTheGame() throws Exception {
        byte[] bytes;
        try (InputStream in = Picture.class.getResourceAsStream("RedrawMarksTests$Picture.class")) {
            java.io.ByteArrayOutputStream all = new java.io.ByteArrayOutputStream();
            byte[] part = new byte[4096];
            for (int n = in.read(part); n > 0; n = in.read(part)) {
                all.write(part, 0, n);
            }
            bytes = RedrawMarksPatch.guard(all.toByteArray(), "mark", "draw", "(Ljava/lang/Object;Z)Z");
        }
        check(RedrawMarksPatch.guard(bytes, "mark", "none", "()V") == null, "a class without both stays as it is");
        Class<?> type = new RedrawMarksTests().defineClass(null, bytes, 0, bytes.length);
        Object picture = type.getConstructor().newInstance();
        java.lang.reflect.Method mark = type.getMethod("mark", int.class, int.class, int.class, int.class, int.class, int.class);
        java.lang.reflect.Method draw = type.getMethod("draw", Object.class, boolean.class);
        List<?> list = (List<?>) type.getField("list").get(picture);
        draw.invoke(picture, null, false); // from here on this thread is the game's
        mark.invoke(picture, 1, 0, 0, 0, 0, 1);
        check(list.size() == 1, "the game's own mark is there at once");
        List<Throwable> threw = new ArrayList<>();
        Thread[] mods = new Thread[4];
        for (int i = 0; i < mods.length; i++) {
            mods[i] = new Thread(() -> {
                try {
                    for (int n = 0; n < 500; n++) {
                        mark.invoke(picture, 2, 0, 0, 0, 0, 2);
                    }
                } catch (ReflectiveOperationException error) {
                    threw.add(error);
                }
            }, "a mod's");
            mods[i].start();
        }
        for (Thread each : mods) {
            each.join();
        }
        check(threw.isEmpty() && list.size() == 1, "the others' marks wait: " + list.size() + " " + threw);
        draw.invoke(picture, null, false);
        String here = Thread.currentThread().getName();
        check(list.size() == 2001 && list.stream().allMatch(each -> String.valueOf(each).endsWith(here)),
                "all came in on the game's thread: " + list.size());
        check(type.getInterfaces()[0].getName().equals(Type.getObjectType("lazuria/mods/patches/drawing/RedrawMarksPatch$Picture")
                .getClassName()), "it is asked by its own name");
    }

    private static void check(boolean holds, String what) {
        if (!holds) {
            throw new AssertionError(what);
        }
    }
}
