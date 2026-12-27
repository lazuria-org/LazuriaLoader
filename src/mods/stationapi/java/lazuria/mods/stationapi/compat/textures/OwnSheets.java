package lazuria.mods.stationapi.compat.textures;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;

/**
 * What a mod draws from its own texture file when StationAPI shares the game (docs/resolver/screen.md, "Textures"),
 * asked by the game through {@link SheetSites}. Forge gives blocks and items a texture file of 16 by 16 sprites, and
 * a mod's renderer binds one itself; StationAPI's renderer places each index in its atlas, so such a block showed a
 * piece of its file far from the sprite it names. While a file other than the atlas is bound the index is its place
 * in that file, as on Beta.
 */
public final class OwnSheets {
    private static final String UNMAPPED = "net.minecraft.unmapped.";
    private static final String STATION = "net.modificationstation.stationapi.";
    private static final int TEXTURE = 3553;
    /** The sprites of a file, in a row and in a column. */
    private static final int ROW = 16;
    /** Stands for the atlas before its texture is known. */
    private static final int ATLAS = -1;

    /** Whether a chunk or an item was drawn: before, mods draw while they load and StationAPI has no atlas yet. */
    private static boolean ready;
    private static int bound;
    private static int asked;
    private static int image;
    private static int further;
    private static int judged = ATLAS;
    private static boolean sheet;
    private static String file;
    private static int index;
    private static final Map<Object, Object> SPRITES = new HashMap<>();
    private static Game game;

    private OwnSheets() {
    }

    /** The texture the game or a mod binds. */
    public static void bound(int target, int texture) {
        if (target == TEXTURE) {
            bound = texture;
            image = asked;
        }
    }

    /** The image the game or a mod asks the texture manager for; StationAPI gives its atlas for both sheets. */
    public static void requested(String name) {
        asked = "/gui/items.png".equals(name) ? 1 : 0;
        if (asked == 1 || "/terrain.png".equals(name)) {
            bound = ATLAS; // asked for to be bound next, by a class that may bind it out of sight
            image = asked;
            further = 0;
        }
    }

    /** Whether the atlas is bound, for one of the game's sheets. */
    static boolean atlas() {
        return ready && !sheet();
    }

    /** The sheet the atlas stands for now: 0 the terrain, 1 the items. */
    static int image() {
        return image;
    }

    /**
     * InfSprites is asked for its sheet of the sprites from {@code 256 * number} on. The atlas stands for it too, and
     * the coordinates a classic mod gives next name sprites of that sheet, until the game draws its next block or a
     * sheet is asked for again.
     */
    public static void furtherSheet(int number) {
        further = number;
    }

    /** The sheet of 256 sprites drawn from now: 0 the game's own. */
    public static int further() {
        return further;
    }

    /** A chunk starts drawing: its list is called with the atlas bound, whatever is bound now. */
    public static void chunk() {
        ready = true;
        bound = ATLAS;
        image = 0;
        further = 0;
        SheetPlaces.forget();
    }

    /** Whether a block drawn now is drawn from a file of a mod, and keeps its place in it. */
    public static boolean sheet() {
        if (!ready) {
            return false;
        }
        try {
            if (game().elsewhere()) {
                return true;
            }
            if (bound != judged) {
                judged = bound;
                sheet = bound != ATLAS && bound != game().atlas();
            }
            return sheet;
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("textures.own-sheet: " + error, error);
        }
    }

    /** StationAPI starts drawing an item: the file it draws from, when that is not the atlas. */
    public static void item(Object item) {
        ready = true;
        try {
            file = game().file(item);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("textures.own-sheet: " + error, error);
        }
    }

    /** As {@link #item(Object)}, by id. */
    public static void item(int id) {
        item((Object) id);
    }

    /** StationAPI is done with the item. */
    public static void done() {
        file = null;
    }

    /** StationAPI bound its atlas: an item with a file of its own binds it instead. */
    public static void rebind() {
        if (file != null) {
            try {
                game().bind(file);
            } catch (ReflectiveOperationException error) {
                throw new IllegalStateException("textures.own-sheet: " + file + ": " + error, error);
            }
        }
    }

    /** The texture index StationAPI asks its atlas for. */
    public static void index(int asked) {
        index = asked;
    }

    /** The atlas sprite, or for an item with a file of its own the sprite of its index in that file. */
    public static Object sprite(Object sprite) {
        if (file == null || index < 0 || index >= ROW * ROW) {
            return sprite;
        }
        try {
            return game().place(sprite, index);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("textures.own-sheet: " + file + ": " + error, error);
        }
    }

    private static Game game() throws ReflectiveOperationException {
        if (game == null) {
            game = new Game(OwnSheets.class.getClassLoader());
        }
        return game;
    }

    /** The game's, Forge's and StationAPI's members this asks. */
    private static final class Game {
        private final Field tessellator;
        private final Field first;
        private final Field[] byId;
        private final Field stackId;
        private final Field entityStack;
        private final Class<?> provider;
        private final Method events;
        private final Method result;
        private final Object textures;
        private final Method load;
        private final Method bind;
        private final Object atlas;
        private final Method glId;
        private Constructor<?> sprite;

        Game(ClassLoader loader) throws ReflectiveOperationException {
            Class<?> drawing = Class.forName(UNMAPPED + "C_96603444", true, loader);
            tessellator = field(drawing, "f_99414865");
            first = optional(drawing, "firstInstance");
            byId = new Field[] {field(Class.forName(UNMAPPED + "C_81592558", true, loader), "f_44428008"),
                field(Class.forName(UNMAPPED + "C_98888256", true, loader), "f_38445253")};
            stackId = field(Class.forName(UNMAPPED + "C_88708284", true, loader), "f_59294634");
            entityStack = field(Class.forName(UNMAPPED + "C_06774341", true, loader), "f_15367317");
            Class<?> forge;
            try {
                forge = Class.forName("forge.ITextureProvider", true, loader);
            } catch (ClassNotFoundException none) {
                forge = null;
            }
            provider = forge;
            events = Class.forName("lazuria.core.Hooks", true, loader).getMethod("fire", String.class,
                    Object[].class);
            result = events.getReturnType().getMethod("result");
            Object fabric = Class.forName("net.fabricmc.loader.api.FabricLoader", true, loader)
                    .getMethod("getInstance").invoke(null);
            Object minecraft = Class.forName("net.fabricmc.loader.api.FabricLoader", true, loader)
                    .getMethod("getGameInstance").invoke(fabric);
            textures = field(Class.forName("net.minecraft.client.Minecraft", true, loader), "f_45465196").get(minecraft);
            load = textures.getClass().getMethod("m_33729172", String.class);
            bind = textures.getClass().getMethod("m_72568250", int.class);
            Object models = Class.forName(STATION + "api.client.StationRenderAPI", true, loader)
                    .getMethod("getBakedModelManager").invoke(null);
            Object id = Class.forName(STATION + "api.client.texture.atlas.Atlases", true, loader)
                    .getField("GAME_ATLAS_TEXTURE").get(null);
            atlas = models.getClass().getMethod("getAtlas", id.getClass()).invoke(models, id);
            glId = atlas.getClass().getMethod("getGlId");
        }

        /** Whether Forge gave the mod's file a tessellator of its own, drawn under that file later. */
        boolean elsewhere() throws ReflectiveOperationException {
            return first != null && first.get(null) != null && tessellator.get(null) != first.get(null);
        }

        int atlas() throws ReflectiveOperationException {
            return (Integer) glId.invoke(atlas);
        }

        void bind(String name) throws ReflectiveOperationException {
            bind.invoke(textures, load.invoke(textures, name));
        }

        /** The file of an item, a stack or an item's id: Forge's, or the 1.2.5 bridge's; null for the atlas. */
        String file(Object item) throws ReflectiveOperationException {
            Object stack = entityStack.getDeclaringClass().isInstance(item) ? entityStack.get(item) : item;
            if (stack == null) {
                return null;
            }
            int id = stack instanceof Integer ? (Integer) stack : stackId.getInt(stack);
            Object thing = null;
            for (int kind = 0; kind < 2 && thing == null; kind++) {
                Object[] table = (Object[]) byId[kind].get(null);
                thing = id >= 0 && id < table.length ? table[id] : null;
            }
            String name = null;
            if (provider != null && provider.isInstance(thing)) {
                name = (String) provider.getMethod("getTextureFile").invoke(thing);
            } else if (thing != null) {
                name = (String) result.invoke(events.invoke(null, "client.texture-file", new Object[] {id}));
            }
            return "/terrain.png".equals(name) || "/gui/items.png".equals(name) ? null : name;
        }

        /** The sprite at the index of a file: StationAPI's measures of the atlas sprite, the file's coordinates. */
        Object place(Object like, int index) throws ReflectiveOperationException {
            Object contents = like.getClass().getMethod("getContents").invoke(like);
            java.util.List<Object> key = java.util.Arrays.asList(contents, index);
            Object made = SPRITES.get(key);
            if (made == null) {
                if (sprite == null) {
                    for (Class<?> type = like.getClass(); type != Object.class; type = type.getSuperclass()) {
                        sprite = type.getDeclaredConstructors()[0];
                    }
                    sprite.setAccessible(true);
                }
                int wide = (Integer) contents.getClass().getMethod("getWidth").invoke(contents);
                int high = (Integer) contents.getClass().getMethod("getHeight").invoke(contents);
                made = sprite.newInstance(like.getClass().getMethod("getAtlasId").invoke(like), contents, wide * ROW,
                        high * ROW, index % ROW * wide, index / ROW * high);
                SPRITES.put(key, made);
            }
            return made;
        }

        private static Field field(Class<?> type, String name) throws NoSuchFieldException {
            Field field = type.getDeclaredField(name);
            field.setAccessible(true);
            return field;
        }

        private static Field optional(Class<?> type, String name) {
            try {
                return field(type, name);
            } catch (NoSuchFieldException none) {
                return null;
            }
        }
    }
}
