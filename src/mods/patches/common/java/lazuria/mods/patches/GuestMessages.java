package lazuria.mods.patches;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import lazuria.api.AdapterContext;
import lazuria.api.Side;
import lazuria.core.Hooks;

/**
 * The messages of one 1.2.5 mod's channel that a guest's client sends for the mod's server build to read. A Lazuria
 * host runs the client build, whose reader takes them for a server's and fails, or does nothing with them: the mod's
 * patch reads them here, before the bridge hands them on, and the bridge's {@code GuestActs} does what they ask as
 * that guest.
 */
public final class GuestMessages {
    private static final String BRIDGE = "lazuria.mods.bridge125.api.guests.GuestActs";

    private GuestMessages() {
    }

    /** What one message asks. */
    public interface Reader {
        void read(Object player, DataInputStream in) throws IOException;
    }

    /** Whether the archive with that SHA-256 plays here, on a client: a host is one. */
    public static boolean plays(AdapterContext context, String sha256) {
        return context.environment().side() == Side.CLIENT
                && context.archives().stream().anyMatch(a -> a.sha256().equals(sha256));
    }

    /** Reads each message a guest sends on the channel, in the mod's place. */
    public static void on(AdapterContext context, String channel, Reader reader) {
        context.events().on("hosting.payload", -10, e -> {
            if (e.arg(1) != null && channel.equals(e.arg(2))) {
                try {
                    reader.read(e.arg(1), new DataInputStream(new ByteArrayInputStream((byte[]) e.arg(3))));
                } catch (IOException error) {
                    throw new IllegalStateException("a guest's message on channel " + channel, error);
                }
                e.result(Boolean.TRUE);
            }
        });
    }

    /** Whether one message asks what a guest may, of the mod's own reader. */
    public interface Judge {
        boolean may(Object player, DataInputStream in) throws IOException;
    }

    /** Hands the mod's own reader on the channel those of a guest's messages that ask what a guest may, and no other. */
    public static void let(AdapterContext context, String channel, Judge judge) {
        context.events().on("hosting.payload", -10, e -> {
            if (e.arg(1) != null && channel.equals(e.arg(2))) {
                byte[] data = (byte[]) e.arg(3);
                e.result(Boolean.TRUE);
                try {
                    if (judge.may(e.arg(1), new DataInputStream(new ByteArrayInputStream(data)))) {
                        act("handOn", e.arg(0), channel, data);
                    }
                } catch (IOException error) {
                    throw new IllegalStateException("a guest's message on channel " + channel, error);
                }
            }
        });
    }

    /** Calls the bridge's act of that name; what it answers. */
    public static Object act(String name, Object... arguments) {
        try {
            for (Method method : Class.forName(BRIDGE, true, Hooks.gameLoader()).getMethods()) {
                if (method.getName().equals(name)) {
                    return method.invoke(null, arguments);
                }
            }
            throw new NoSuchMethodException(BRIDGE + "." + name);
        } catch (InvocationTargetException error) {
            throw error.getCause() instanceof RuntimeException ? (RuntimeException) error.getCause()
                    : new IllegalStateException(error.getCause());
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException(error);
        }
    }

    /** A class of the mod, which moves under {@code era125/} when a Beta mod has one of that name. */
    public static Class<?> type(String name) {
        try {
            return Class.forName(name, true, Hooks.gameLoader());
        } catch (ClassNotFoundException moved) {
            try {
                return Class.forName("era125." + name, true, Hooks.gameLoader());
            } catch (ClassNotFoundException none) {
                throw new IllegalStateException(name, moved);
            }
        }
    }
}
