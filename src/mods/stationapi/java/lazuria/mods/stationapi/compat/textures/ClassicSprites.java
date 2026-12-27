package lazuria.mods.stationapi.compat.textures;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Map;
import lazuria.mods.stationapi.compat.start.LaunchFindings;

/**
 * Rule {@code textures.classic-sprites} (docs/resolver/screen.md, "Textures"): the atlas sprites of the classic
 * texture indices past the game's 256. ModLoader hands out its mods' texture indices from its own tables, which
 * InfSprites makes longer than the game's 256 sprites of each image (a classic pack's mods hold 226 classic binders
 * there); StationAPI's atlases number the sprites its mods add from 256 too, each time it builds them. When
 * StationAPI builds its atlases, before any mod adds a sprite, each atlas gets one sprite for each index of
 * ModLoader's longer table, in order, so the classic index and the sprite's index are the same number and
 * StationAPI's mods' sprites come after. The places of the game's own sheets the game leaves free, which ModLoader
 * hands out first, get sprites too: StationAPI names none there. {@link ClassicCells} gives each its picture. A
 * classic binder at such an index names that sprite
 * ({@link ClassicTextures}) and StationAPI draws it there, as a block or item of that index reads it. Read
 * through reflection: the loader does not link against StationAPI.
 */
public final class ClassicSprites {
    static final String API = "net.modificationstation.stationapi.api.";
    private static final String EVENT = API + "client.event.texture.TextureRegisterEvent";
    static final int GAME_SPRITES = 256;
    private static final String[] KINDS = {"terrain", "items"};
    private static final String[] TABLES = {"usedTerrainSprites", "usedItemSprites"};
    static ClassLoader game;

    private ClassicSprites() {
    }

    /**
     * The number of classic indices of an image (0 terrain, 1 items): one past the highest index ModLoader handed
     * out from its table of it (InfSprites makes the table far longer than the indices its mods use), at least the
     * game's 256; 256 without ModLoader.
     */
    public static int classicIndices(ClassLoader loader, int image) {
        try {
            Field field = Class.forName("ModLoader", false, loader).getDeclaredField(TABLES[image == 1 ? 1 : 0]);
            field.setAccessible(true);
            Object used = field.get(null);
            if (!(used instanceof boolean[])) {
                return GAME_SPRITES;
            }
            boolean[] handed = (boolean[]) used;
            int top = handed.length;
            while (top > GAME_SPRITES && !handed[top - 1]) {
                top--;
            }
            return Math.max(GAME_SPRITES, top);
        } catch (ReflectiveOperationException absent) {
            return GAME_SPRITES;
        }
    }

    /** Once ModLoader has started: listens first to StationAPI's texture registration to give each atlas the sprites. */
    public static void listen(ClassLoader loader) throws ReflectiveOperationException {
        game = loader;
        Class<?> event = Class.forName(EVENT, true, loader);
        Class<?> listener = Class.forName("net.mine_diver.unsafeevents.listener.Listener", true, loader);
        // a listener method of Object, with the event type given: the event bus reads no generic type from it
        Object builder = listener.getMethod("reflection").invoke(null);
        Class<?> type = builder.getClass();
        type.getMethod("eventType", Class.class).invoke(builder, event);
        type.getMethod("method", Method.class).invoke(builder, ClassicSprites.class.getMethod("registered",
                Object.class));
        type.getMethod("priority", int.class).invoke(builder, Integer.MAX_VALUE);
        Object built = type.getMethod("build").invoke(builder);
        Object bus = Class.forName(API + "StationAPI", true, loader).getField("EVENT_BUS").get(null);
        for (Method register : bus.getClass().getMethods()) {
            if (register.getName().equals("register") && register.getParameterCount() == 1
                    && register.getParameterTypes()[0].isInstance(built)) {
                register.invoke(bus, built);
                return;
            }
        }
        throw new NoSuchMethodException("StationAPI's event bus takes no listener");
    }

    /** StationAPI's texture registration, heard before its mods': the atlases get the classic sprites. */
    public static void registered(Object event) {
        reserve(game);
    }

    /**
     * Each atlas gets a sprite at each place of the game's sheet that has none and, while it still holds the game's
     * sprites only, one per classic index past them.
     */
    private static void reserve(ClassLoader loader) {
        try {
            Class<?> atlases = Class.forName(API + "client.texture.atlas.Atlases", true, loader);
            Class<?> identifier = Class.forName(API + "util.Identifier", true, loader);
            Method of = identifier.getMethod("of", String.class);
            for (int image = 0; image < 2; image++) {
                Object atlas = atlases.getMethod(image == 1 ? "getGuiItems" : "getTerrain").invoke(null);
                int free = free(atlas, image, of);
                LaunchFindings.recordFinding("textures.classic-sprites: StationAPI's " + KINDS[image] + " atlas "
                        + "names the " + free + " places the game leaves free");
                int classic = classicIndices(loader, image);
                if (classic <= GAME_SPRITES) {
                    continue;
                }
                Method add = atlas.getClass().getMethod("addTexture", identifier);
                Field size = field(atlas.getClass(), "size");
                if (size.getInt(atlas) != GAME_SPRITES) {
                    LaunchFindings.recordFinding("textures.classic-sprites: StationAPI's " + KINDS[image]
                            + " atlas holds " + size.getInt(atlas) + " sprites before its mods' textures; the classic"
                            + " indices past " + GAME_SPRITES + " get none");
                    continue;
                }
                for (int index = GAME_SPRITES; index < classic; index++) {
                    add.invoke(atlas, of.invoke(null, name(image, index)));
                }
                LaunchFindings.recordFinding("textures.classic-sprites: StationAPI's " + KINDS[image] + " atlas "
                        + "holds the classic indices " + GAME_SPRITES + " to " + (classic - 1));
            }
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("textures.classic-sprites: StationAPI's atlases unreadable: " + error,
                    error);
        }
    }

    /** A sprite at each free place of the game's sheet, in the atlas's two tables; how many. */
    @SuppressWarnings("unchecked") // StationAPI's tables, by index and by name
    private static int free(Object atlas, int image, Method of) throws ReflectiveOperationException {
        Map<Object, Object> places = (Map<Object, Object>) field(atlas.getClass(), "textures").get(atlas);
        Map<Object, Object> names = (Map<Object, Object>) field(atlas.getClass(), "idToTex").get(atlas);
        java.lang.reflect.Constructor<?> make = null;
        int free = 0;
        for (int index = 0; index < GAME_SPRITES; index++) {
            if (places.containsKey(index)) {
                make = places.get(index).getClass().getConstructors()[0];
            }
        }
        for (int index = 0; make != null && index < GAME_SPRITES; index++) {
            if (!places.containsKey(index)) {
                Object name = of.invoke(null, name(image, index));
                Object sprite = make.newInstance(atlas, name, index);
                places.put(index, sprite);
                names.put(name, sprite);
                free++;
            }
        }
        return free;
    }

    /** The name of the sprite of a classic index. */
    static String name(int image, int index) {
        return "lazuria:classic/" + KINDS[image] + "_" + index;
    }

    static Field field(Class<?> type, String name) throws NoSuchFieldException {
        for (Class<?> each = type; each != null; each = each.getSuperclass()) {
            try {
                Field field = each.getDeclaredField(name);
                field.setAccessible(true);
                return field;
            } catch (NoSuchFieldException next) {
                // a superclass declares it
            }
        }
        throw new NoSuchFieldException(name);
    }
}
