package lazuli.loader.modpatch;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Map;
import lazuli.loader.core.Hooks;
import lazuli.loader.spi.Adapter;
import lazuli.loader.spi.AdapterContext;
import lazuli.loader.spi.Archive;
import lazuli.loader.spi.Claim;
import lazuli.loader.spi.Diagnostics;
import lazuli.loader.spi.Environment;
import lazuli.loader.spi.Severity;
import lazuli.loader.spi.Side;

/**
 * A per-mod patch for a hosted world: code of one mod version that its own tick hook runs only for
 * the local player, run again for each guest at the guest's own tick ({@code hosting.guest-tick},
 * with the player context on that guest). A patch names the classes of the version it targets by
 * SHA-256; any other bytes (or a missing class) leave it off, the first a warning. A patch that
 * throws is turned off and reported; the game goes on.
 */
public abstract class GuestTickPatch implements Adapter {
    Diagnostics diagnostics;
    private int state;

    /** Class resource name ({@code mod_Foo.class}) to the SHA-256 of the targeted version's bytes. */
    protected abstract Map<String, String> targets();

    /** The targeted mod version, as its release names it. */
    protected abstract String version();

    /** Resolves the mod's members by reflection once the targets matched. */
    protected abstract void bind(ClassLoader game) throws ReflectiveOperationException;

    /** The mod's player part, for one guest's player at that guest's tick. */
    protected abstract void guestTick(Object player, Object minecraft) throws ReflectiveOperationException;

    @Override
    public int priority() {
        return 900;
    }

    @Override
    public Claim classify(Archive archive, Environment environment) {
        return Claim.none();
    }

    @Override
    public void configure(AdapterContext context) {
        if (context.environment().side() != Side.CLIENT) {
            return;
        }
        diagnostics = context.diagnostics();
        context.events().on("hosting.guest-tick", 0, e -> run(e.arg(0), e.arg(1), Hooks.gameLoader()));
    }

    /** One guest's tick: the targets are checked against the game's class loader the first time. */
    void run(Object player, Object minecraft, ClassLoader game) {
        if (state == 0) {
            state = matches(game) ? 1 : -1;
        }
        if (state != 1) {
            return;
        }
        try {
            guestTick(player, minecraft);
        } catch (ReflectiveOperationException | RuntimeException error) {
            state = -1;
            diagnostics.report(Severity.ERROR, "mod-patch.failed", id(), "turned off: " + error);
        }
    }

    private boolean matches(ClassLoader game) {
        for (Map.Entry<String, String> t : targets().entrySet()) {
            String found = sha256(game, t.getKey());
            if (found == null) {
                return false;
            }
            if (!found.equals(t.getValue())) {
                diagnostics.report(Severity.WARNING, "mod-patch.version", id(), t.getKey() + " is not " + version()
                        + " (sha256 " + found + "); patch not applied");
                return false;
            }
        }
        try {
            bind(game);
        } catch (ReflectiveOperationException error) {
            diagnostics.report(Severity.ERROR, "mod-patch.bind", id(), error.toString());
            return false;
        }
        diagnostics.log(Severity.INFO, "applies to " + version() + " for each guest");
        return true;
    }

    private static String sha256(ClassLoader game, String resource) {
        try (InputStream in = game.getResourceAsStream(resource)) {
            if (in == null) {
                return null;
            }
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            for (int n = in.read(buffer); n >= 0; n = in.read(buffer)) {
                bytes.write(buffer, 0, n);
            }
            StringBuilder hex = new StringBuilder();
            for (byte b : MessageDigest.getInstance("SHA-256").digest(bytes.toByteArray())) {
                hex.append(String.format("%02x", b));
            }
            return hex.toString();
        } catch (IOException | NoSuchAlgorithmException error) {
            return null;
        }
    }

    /** A declared field of {@code owner} or a superclass, made accessible. */
    protected static Field field(Class<?> owner, String name) throws NoSuchFieldException {
        for (Class<?> c = owner; c != null; c = c.getSuperclass()) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (NoSuchFieldException next) {
                // a superclass may declare it
            }
        }
        throw new NoSuchFieldException(owner.getName() + "." + name);
    }

    /** The only public method of {@code owner} with that name and parameter count. */
    protected static Method method(Class<?> owner, String name, int parameters) throws NoSuchMethodException {
        for (Method m : owner.getMethods()) {
            if (m.getName().equals(name) && m.getParameterCount() == parameters) {
                return m;
            }
        }
        throw new NoSuchMethodException(owner.getName() + "." + name);
    }
}
