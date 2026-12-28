package lazuria.mods.patches.drawing;

import java.io.InputStream;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import lazuria.api.Diagnostics;

/** A mod's code that throws in a click of a network game's player leaves the player in its game. */
public final class InputFaultsTests {
    private InputFaultsTests() {
    }

    /** Stands for a mod's block. */
    public static class Ship {
        public static boolean start(boolean fails) {
            if (fails) {
                throw new ClassCastException("no seal");
            }
            return true;
        }
    }

    /** Stands for what the client's clicks go through. */
    public static class Manager {
        public boolean use(boolean fails, double x) {
            return Ship.start(fails);
        }

        public Object click(int slot) {
            return Ship.start(slot < 0) ? "stack" : null;
        }

        public float reach() {
            return 4.0F;
        }

        public void own() {
            throw new IllegalStateException("the game's own");
        }
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    public static void testAModsErrorInAClickLeavesThePlayerInItsGame() throws Exception {
        List<String> log = new ArrayList<>();
        Diagnostics diagnostics = (Diagnostics) Proxy.newProxyInstance(InputFaultsTests.class.getClassLoader(),
                new Class<?>[] {Diagnostics.class}, (proxy, method, args) -> {
                    log.add(String.valueOf(args[args.length - 1]));
                    return null;
                });
        InputFaultsPatch.using(type -> !type.equals(Ship.class.getName()), new FaultLines(diagnostics));
        String name = Manager.class.getName();
        java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
        try (InputStream in = Manager.class.getResourceAsStream("InputFaultsTests$Manager.class")) {
            byte[] part = new byte[4096];
            for (int n = in.read(part); n > 0; n = in.read(part)) {
                bytes.write(part, 0, n);
            }
        }
        byte[] guarded = InputFaultsPatch.guard(bytes.toByteArray());
        Class<?> type = new ClassLoader(InputFaultsTests.class.getClassLoader()) {
            @Override
            protected Class<?> loadClass(String asked, boolean resolve) throws ClassNotFoundException {
                return asked.equals(name) ? type() : super.loadClass(asked, resolve);
            }

            private Class<?> type() {
                Class<?> known = findLoadedClass(name);
                return known == null ? defineClass(name, guarded, 0, guarded.length) : known;
            }
        }.loadClass(name);
        Object manager = type.getConstructor().newInstance();
        java.lang.reflect.Method use = type.getMethod("use", boolean.class, double.class);
        check(Boolean.TRUE.equals(use.invoke(manager, false, 1.0)), "a use that works answers as before");
        check(Boolean.FALSE.equals(use.invoke(manager, true, 1.0)) && Boolean.FALSE.equals(use.invoke(manager, true, 1.0)),
                "one that throws did nothing");
        check("stack".equals(type.getMethod("click", int.class).invoke(manager, 1))
                && type.getMethod("click", int.class).invoke(manager, -1) == null, "nor did a click");
        check(Float.valueOf(4.0F).equals(type.getMethod("reach").invoke(manager)), "the rest is as it was");
        check(log.size() == 1 && log.get(0).startsWith(Ship.class.getName() + InputFaultsPatch.MARK)
                && log.get(0).contains("\n\tat "), "told once, with the mod and the stack: " + log);
        try {
            type.getMethod("own").invoke(manager);
            check(false, "the game's own still throws");
        } catch (InvocationTargetException thrown) {
            check(thrown.getCause() instanceof IllegalStateException, "as it was: " + thrown.getCause());
        }
    }
}
