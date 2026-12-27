package lazuria.mods.patches.gravisuite;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lazuria.api.AdapterContext;
import lazuria.mods.patches.GuestMessages;
import lazuria.mods.patches.GuestTickPatch;
import lazuria.mods.patches.KeyQuestions;

/**
 * GraviSuite 1.2 for Minecraft 1.2.5 on a host. Its client build looks after its own player's chestplate and leaves the
 * others' to its server build: a guest's engine used no energy and broke no fall. Each guest gets a turn of the mod's
 * tick, with the mod's few notes about its player kept apart for each. A guest's client tells on channel {@code
 * gravisuite}, by name: {@code keyState} the keys it holds (boost, jump, sneak), {@code keyFLY} the flight key; its
 * {@code worldLoad} asks for what the guest's first turn does. What the mod says in chat the guest's client says itself.
 */
public final class GraviSuiteGuestsPatch extends GuestTickPatch {
    private static final String SHA256 = "15da7b228a13a7bd845c8367373fbd344f6895d71727f1acce926e5bfcd30624";
    private static final String CHANNEL = "gravisuite";
    private static final String API = "lazuria.mods.bridge125.api.";
    /** What the mod notes about its player, and what each note is before the player's first tick. */
    private static final String[] NOTES = {"isFlyActiveByMod", "isFirstLoad", "isLastUndressed", "isLastCreativeState"};
    private static final Object[] FIRST = {false, true, false, false};
    private static final int CHEST = 2;
    private final Map<Object, Object[]> kept = Collections.synchronizedMap(new java.util.WeakHashMap<>());
    private final Map<String, Field> notes = new HashMap<>();
    private Object mod;
    private Method tick;
    private Object kinds;

    @Override
    public String id() {
        return "mod-patch.gravisuite-guests";
    }

    @Override
    protected Map<String, String> targets() {
        return Collections.emptyMap(); // the archive is matched whole, before its translation
    }

    @Override
    protected String version() {
        return "GraviSuite 1.2";
    }

    @Override
    public void configure(AdapterContext context) {
        if (!GuestMessages.plays(context, SHA256)) {
            return;
        }
        super.configure(context);
        KeyQuestions.answer(context, "gravisuite-guest-keys", "gravisuite/keyboard", CHANNEL, "isBoostKeyDown",
                "isJumpKeyDown", "isSneakKeyDown");
        KeyQuestions.leave(context, "gravisuite-guest-chat", "mod_GraviSuite", "sendPlayerMessage");
        GuestMessages.on(context, CHANNEL, (player, in) -> {
            String name = in.readUTF();
            int value = in.readInt();
            if (name.equals("keyState")) {
                GuestMessages.act("keys", player, CHANNEL, value);
            } else if (name.equals("keyFLY") && mod != null) {
                turn(player, () -> GuestMessages.act("worn", player, CHEST, "switchFlyMode"));
            }
        });
    }

    @Override
    protected void bind(ClassLoader game) throws ReflectiveOperationException {
        for (Object loaded : (List<?>) Class.forName(API + "ModLoader", true, game).getMethod("getLoadedMods").invoke(null)) {
            mod = loaded.getClass().getSimpleName().equals("mod_GraviSuite") ? loaded : mod;
        }
        if (mod == null) {
            throw new ClassNotFoundException("mod_GraviSuite is not among the loaded mods");
        }
        for (String note : NOTES) {
            notes.put(note, field(mod.getClass(), note));
        }
        tick = method(mod.getClass(), "tickStart", 2);
        kinds = world(Class.forName(API + "fml.common.TickType", true, game));
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Object world(Class<?> type) {
        return EnumSet.of(Enum.valueOf((Class) type, "WORLD"));
    }

    @Override
    protected void guestTick(Object player, Object minecraft) throws ReflectiveOperationException {
        turn(player, () -> {
            try {
                tick.invoke(mod, kinds, new Object[] {0.0f, null, null});
            } catch (InvocationTargetException error) {
                throw new IllegalStateException(error.getCause());
            } catch (IllegalAccessException error) {
                throw new IllegalStateException(error);
            }
        });
    }

    /** Runs the mod's code with its notes about that guest, and keeps them for the guest's next turn. */
    private void turn(Object player, Runnable action) {
        try {
            Object[] own = swap(kept.getOrDefault(player, FIRST));
            try {
                action.run();
            } finally {
                kept.put(player, swap(own));
            }
        } catch (IllegalAccessException error) {
            throw new IllegalStateException(error);
        }
    }

    private Object[] swap(Object[] to) throws IllegalAccessException {
        Object[] before = new Object[NOTES.length];
        for (int i = 0; i < NOTES.length; i++) {
            Field note = notes.get(NOTES[i]);
            before[i] = note.get(null);
            note.set(null, to[i]);
        }
        return before;
    }
}
