package lazuria.mods.stationapi.compat.textures;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

/**
 * A classic mod's own geometry on the game's terrain and item sheets (docs/resolver/screen.md, "Textures"). Such a
 * renderer (RedPower's covers, BuildCraft's pipes) works a quad's coordinates out of a texture index, as the place in
 * a sheet of 16 by 16 sprites; StationAPI binds its atlas for both sheets, where those coordinates show a large piece
 * of unrelated sprites. Once the fourth vertex of a quad is in, its coordinates move to the atlas sprite of the index
 * they name. A quad over more than one sprite, or drawn under a mod's own file, stays.
 */
public final class SheetPlaces {
    private static final String TESSELLATOR = "net.minecraft.unmapped.C_96603444";
    private static final String STATION = "net.modificationstation.stationapi.api.client.texture.atlas.Atlases";
    private static final int QUADS = 7;
    private static final int SPRITES = 256;
    private static final MethodHandle PLACED;
    private static final MethodHandle PLAIN;
    private static final MethodHandle BUFFER;
    private static final MethodHandle INDEX;
    private static final MethodHandle COUNT;
    private static final MethodHandle MODE;
    private static final MethodHandle TEXTURED;
    private static final MethodHandle TRIANGLES;
    private static final MethodHandle ONE;
    private static final MethodHandle START;
    private static final MethodHandle DRAW;

    static {
        try {
            Class<?> type = Class.forName(TESSELLATOR, true, SheetPlaces.class.getClassLoader());
            MethodHandles.Lookup lookup = MethodHandles.lookup();
            MethodType plain = MethodType.methodType(void.class, Object.class, double.class, double.class, double.class);
            PLACED = lookup.unreflect(type.getMethod("m_75942980", double.class, double.class, double.class, double.class,
                    double.class)).asType(plain.appendParameterTypes(double.class, double.class));
            PLAIN = lookup.unreflect(type.getMethod("m_51994127", double.class, double.class, double.class)).asType(plain);
            BUFFER = getter(lookup, type, "f_96386002", int[].class);
            INDEX = getter(lookup, type, "f_42570949", int.class);
            COUNT = getter(lookup, type, "f_57931344", int.class);
            MODE = getter(lookup, type, "f_03390100", int.class);
            TEXTURED = getter(lookup, type, "f_63381300", boolean.class);
            Field triangles = type.getDeclaredField("f_45156679");
            triangles.setAccessible(true);
            TRIANGLES = lookup.unreflectGetter(triangles);
            ONE = lookup.unreflectGetter(type.getField("f_99414865"));
            MethodType done = MethodType.methodType(void.class, Object.class);
            START = lookup.unreflect(type.getMethod("m_35940071")).asType(done);
            DRAW = lookup.unreflect(type.getMethod("m_70070273")).asType(done);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("textures.sheet-places: " + error, error);
        }
    }

    /** Per sheet (terrain, items) and index, the atlas sprite's corners; asked again for each chunk. */
    private static final java.util.Map<Integer, float[]> CORNERS = new java.util.HashMap<>();
    private static final float[] NONE = new float[0];

    private SheetPlaces() {
    }

    private static MethodHandle getter(MethodHandles.Lookup lookup, Class<?> type, String name, Class<?> value)
            throws ReflectiveOperationException {
        Field field = type.getDeclaredField(name);
        field.setAccessible(true);
        return lookup.unreflectGetter(field).asType(MethodType.methodType(value, Object.class));
    }

    /** {@code tessellator.vertex(x, y, z, u, v)} of a classic mod. */
    public static void vertex(Object tessellator, double x, double y, double z, double u, double v) throws Throwable {
        PLACED.invokeExact(tessellator, x, y, z, u, v);
        place(tessellator);
    }

    /** {@code tessellator.vertex(x, y, z)} of a classic mod, its coordinates given before. */
    public static void vertex(Object tessellator, double x, double y, double z) throws Throwable {
        PLAIN.invokeExact(tessellator, x, y, z);
        place(tessellator);
    }

    /** A quad of a screen by its corners' places in a sheet: left, top, right, bottom. */
    public static void quad(int x, int y, int width, int height, float[] sheet) throws Throwable {
        Object tessellator = ONE.invoke();
        START.invokeExact(tessellator);
        vertex(tessellator, x, y + height, 0, sheet[0], sheet[3]);
        vertex(tessellator, x + width, y + height, 0, sheet[2], sheet[3]);
        vertex(tessellator, x + width, y, 0, sheet[2], sheet[1]);
        vertex(tessellator, x, y, 0, sheet[0], sheet[1]);
        DRAW.invokeExact(tessellator);
    }

    /** The atlas may have been laid out again. */
    static void forget() {
        CORNERS.clear();
    }

    private static void place(Object tessellator) throws Throwable {
        if ((int) COUNT.invokeExact(tessellator) % 4 != 0 || (int) MODE.invokeExact(tessellator) != QUADS
                || !(boolean) TEXTURED.invokeExact(tessellator) || !OwnSheets.atlas()) {
            return;
        }
        int[] buffer = (int[]) BUFFER.invokeExact(tessellator);
        int end = (int) INDEX.invokeExact(tessellator);
        int start = end - SheetQuad.VERTEX * ((boolean) TRIANGLES.invokeExact() ? 6 : 4);
        int index = SheetQuad.index(buffer, start, end);
        float[] corners = index < 0 ? NONE
                : corners(OwnSheets.image(), index < SPRITES ? OwnSheets.further() * SPRITES + index : index);
        if (corners != NONE) {
            SheetQuad.move(buffer, start, end, index, corners);
        }
    }

    private static float[] corners(int image, int index) throws ReflectiveOperationException {
        int key = index * 2 + image;
        float[] known = CORNERS.get(key);
        if (known == null) {
            Object atlas = Class.forName(STATION, true, SheetPlaces.class.getClassLoader())
                    .getMethod(image == 1 ? "getGuiItems" : "getTerrain").invoke(null);
            Method texture = atlas.getClass().getMethod("getTexture", int.class);
            Object place = texture.invoke(atlas, index);
            Object sprite = place == null ? null : place.getClass().getMethod("getSprite").invoke(place);
            known = sprite == null ? NONE : new float[] {corner(sprite, "getMinU"), corner(sprite, "getMaxU"),
                corner(sprite, "getMinV"), corner(sprite, "getMaxV")};
            CORNERS.put(key, known);
        }
        return known;
    }

    private static float corner(Object sprite, String name) throws ReflectiveOperationException {
        return (Float) sprite.getClass().getMethod(name).invoke(sprite);
    }
}
