package lazuria.mods.stationapi.compat.textures;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Rule {@code textures.classic-cells} (docs/resolver/screen.md, "Textures"): the pictures of the classic indices'
 * sprites ({@link ClassicSprites}) in StationAPI's atlas. StationAPI draws a sprite none of its sources answers at
 * the place of its missing texture, one for all, where the classic binders drew over each other and each such
 * block or item showed the picture drawn last. Its atlas reader gets a source more, the game's two sheets cut into
 * their 256 places as StationAPI cuts them, so a place the game leaves free keeps what a jar-mod's or a texture
 * pack's sheet has there, and a blank sprite for each index past them, for its binder to draw into.
 */
public final class ClassicCells {
    /** StationAPI's reader of an atlas's sprites: made with its sources, its {@code loadSources} answers the sprites. */
    public static final String LOADER = "net/modificationstation/stationapi/api/client/texture/atlas/AtlasLoader";
    private static final String LIST = "Ljava/util/List;";
    private static final String[] SHEETS = {"/terrain.png", "/gui/items.png"};
    private static final int SIDE = 16;

    private ClassicCells() {
    }

    /** The atlas reader with the two calls; null when it has not both places. */
    public static byte[] patch(byte[] bytes) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        boolean sources = false;
        boolean sprites = false;
        for (MethodNode method : node.methods) {
            for (AbstractInsnNode insn : method.instructions.toArray()) {
                if (method.name.equals("<init>") && insn.getOpcode() == Opcodes.PUTFIELD
                        && ((FieldInsnNode) insn).desc.equals(LIST)) {
                    method.instructions.insertBefore(insn, call("sheetSources"));
                    sources = true;
                } else if (method.name.equals("loadSources") && insn.getOpcode() == Opcodes.ARETURN) {
                    method.instructions.insertBefore(insn, call("placedSprites"));
                    sprites = true;
                }
            }
        }
        if (!sources || !sprites) {
            return null;
        }
        ClassWriter writer = new ClassWriter(0);
        node.accept(writer);
        return writer.toByteArray();
    }

    private static MethodInsnNode call(String name) {
        return new MethodInsnNode(Opcodes.INVOKESTATIC, ClassicCells.class.getName().replace('.', '/'), name,
                "(" + LIST + ")" + LIST, false);
    }

    /** The atlas's sources, then the game's two sheets cut into their places under the classic names. */
    public static List<Object> sheetSources(List<Object> sources) {
        ClassLoader game = ClassicSprites.game;
        if (game == null) {
            return sources;
        }
        List<Object> out = new ArrayList<>(sources);
        try {
            Class<?> cut = type(game, "client.texture.atlas.UnstitchAtlasSource");
            Class<?> region = type(game, "client.texture.atlas.UnstitchAtlasSource$Region");
            for (int image = 0; image < 2; image++) {
                List<Object> places = new ArrayList<>();
                for (int index = 0; index < ClassicSprites.GAME_SPRITES; index++) {
                    places.add(region.getConstructors()[0].newInstance(identifier(game, ClassicSprites.name(image, index)),
                            (double) (index % SIDE), (double) (index / SIDE), 1.0, 1.0));
                }
                out.add(cut.getConstructors()[0].newInstance(identifier(game, SHEETS[image]), places, (double) SIDE,
                        (double) SIDE));
            }
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("textures.classic-cells: the game's sheets not cut: " + error, error);
        }
        return out;
    }

    /** The sprites StationAPI places in its atlas, then a blank one for each classic index past the game's. */
    public static List<Object> placedSprites(List<Object> sprites) {
        ClassLoader game = ClassicSprites.game;
        if (game == null) {
            return sprites;
        }
        List<Object> out = new ArrayList<>(sprites);
        for (int image = 0; image < 2; image++) {
            for (int index = ClassicSprites.GAME_SPRITES; index < ClassicSprites.classicIndices(game, image); index++) {
                String name = ClassicSprites.name(image, index);
                Supplier<Object> made = () -> blank(game, name);
                out.add(made);
            }
        }
        return out;
    }

    /** A sprite of that name, with the picture of StationAPI's missing texture until the index's binder draws it. */
    private static Object blank(ClassLoader game, String name) {
        try {
            Object sprite = type(game, "client.texture.MissingSprite").getMethod("createSpriteContents").invoke(null);
            ClassicSprites.field(sprite.getClass(), "id").set(sprite, identifier(game, name));
            return sprite;
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("textures.classic-cells: no sprite " + name + ": " + error, error);
        }
    }

    private static Class<?> type(ClassLoader game, String name) throws ClassNotFoundException {
        return Class.forName(ClassicSprites.API + name, true, game);
    }

    private static Object identifier(ClassLoader game, String name) throws ReflectiveOperationException {
        return type(game, "util.Identifier").getMethod("of", String.class).invoke(null, name);
    }
}
