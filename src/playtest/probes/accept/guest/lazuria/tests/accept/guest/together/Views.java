package lazuria.tests.accept.guest.together;

import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import lazuria.tests.accept.guest.scenario.Game;

/**
 * What one client shows of a box, written as the oracle's traces are: the case driver's own recorder, which only that
 * package may name. Its sources are part of each original trace's key, so it stays as it is and is reached from here.
 */
final class Views {
    private final Object recorder;

    Views(Game game, String file, int[] origin, int[] box, boolean player) {
        try {
            Class<?> type = Class.forName("lazuria.tests.accept.guest.scenario.Recorder", true,
                    Views.class.getClassLoader());
            Constructor<?> make = type.getDeclaredConstructor(Game.class, int[].class, boolean.class,
                    String.class);
            make.setAccessible(true);
            recorder = make.newInstance(game, box, player, file);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException(error);
        }
        call("origin", int[].class, origin);
    }

    void sample(int tick) {
        call("sample", int.class, tick);
    }

    void close() {
        call("close", null, null);
    }

    private void call(String name, Class<?> type, Object argument) {
        try {
            Method method = type == null ? recorder.getClass().getDeclaredMethod(name)
                    : recorder.getClass().getDeclaredMethod(name, type);
            method.setAccessible(true);
            if (type == null) {
                method.invoke(recorder);
            } else {
                method.invoke(recorder, argument);
            }
        } catch (InvocationTargetException error) {
            throw error.getCause() instanceof RuntimeException ? (RuntimeException) error.getCause()
                    : new IllegalStateException(error.getCause());
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException(error);
        }
    }
}
