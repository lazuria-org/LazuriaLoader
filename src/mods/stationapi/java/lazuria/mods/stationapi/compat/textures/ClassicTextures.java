package lazuria.mods.stationapi.compat.textures;

import java.lang.reflect.Method;
import lazuria.mods.stationapi.compat.start.LaunchFindings;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Who owns the terrain and item textures when classic mods and StationAPI share the game
 * (docs/resolver/screen.md, "Textures"): StationAPI's atlas. StationAPI answers {@code /terrain.png} and
 * {@code /gui/items.png} with its atlas and draws only the texture binders that name an atlas sprite; a
 * classic binder (ModLoader's overrides and animations, a mod's own) would measure the atlas as the
 * terrain image and be drawn over the atlas's corner. Here each classic binder names the atlas sprite of
 * its index ({@code StaticReferenceProvider}), so StationAPI draws it where that index's texture is, and
 * reads that sprite's size where it measured the bound texture, as it measured a texture pack's terrain.
 */
public final class ClassicTextures {
    /** The game's texture binder (Feather {@code TextureBinder}, official {@code aw}). */
    public static final String BINDER = "net/minecraft/unmapped/C_54686545";
    /** The game's texture manager (Feather {@code TextureManager}) and its {@code addTextureBinder}. */
    public static final String MANAGER = "net/minecraft/unmapped/C_82920792";
    private static final String ADD = "m_15195964";
    private static final String MARK = "lazuria$classicBinder";
    private static final String INDEX = "f_82653629";
    private static final String IMAGE = "f_07634447";
    private static final String PROVIDER = "net/modificationstation/stationapi/api/client/texture/binder/"
            + "StaticReferenceProvider";
    private static final String SPRITE = "net/modificationstation/stationapi/api/client/texture/atlas/Atlas$Sprite";
    private static final String SELF = ClassicTextures.class.getName().replace('.', '/');
    private static final int WIDTH = 4096;
    private static final int HEIGHT = 4097;

    private ClassicTextures() {
    }

    /** Whether a class extends the game's texture binder directly; read without parsing the class. */
    public static boolean applies(byte[] bytes) {
        return BINDER.equals(new ClassReader(bytes).getSuperName());
    }

    /** The binder naming its sprite and measuring it; null when the class already names one. */
    public static byte[] patch(byte[] bytes) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        if (!BINDER.equals(node.superName) || node.interfaces.contains(PROVIDER) || OwnImages.replacesBind(node)) {
            return null;
        }
        for (MethodNode method : node.methods) {
            if (method.name.equals("getStaticReference")) {
                return null;
            }
        }
        for (MethodNode method : node.methods) {
            measure(method);
        }
        node.interfaces.add(PROVIDER);
        node.methods.add(reference());
        node.fields.add(new FieldNode(Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC | Opcodes.ACC_FINAL
                | Opcodes.ACC_SYNTHETIC, MARK, "Z", null, 1));
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        node.accept(writer);
        return writer.toByteArray();
    }

    /** {@code GL11.glGetTexLevelParameteri(t, l, WIDTH|HEIGHT)} becomes {@link #level} with the binder. */
    private static void measure(MethodNode method) {
        for (AbstractInsnNode insn : method.instructions.toArray()) {
            if (!(insn instanceof MethodInsnNode)) {
                continue;
            }
            MethodInsnNode call = (MethodInsnNode) insn;
            AbstractInsnNode pname = call.getPrevious();
            boolean size = pname instanceof IntInsnNode && pname.getOpcode() == Opcodes.SIPUSH
                    && (((IntInsnNode) pname).operand == WIDTH || ((IntInsnNode) pname).operand == HEIGHT);
            if (call.owner.equals("org/lwjgl/opengl/GL11") && call.name.equals("glGetTexLevelParameteri")
                    && call.desc.equals("(III)I") && size && (method.access & Opcodes.ACC_STATIC) == 0) {
                method.instructions.insertBefore(call, new VarInsnNode(Opcodes.ALOAD, 0));
                method.instructions.set(call, new MethodInsnNode(Opcodes.INVOKESTATIC, SELF, "level",
                        "(IIILjava/lang/Object;)I", false));
            }
        }
    }

    /** {@code Atlas.Sprite getStaticReference() { return (Atlas.Sprite) ClassicTextures.sprite(this); }} */
    private static MethodNode reference() {
        MethodNode method = new MethodNode(Opcodes.ACC_PUBLIC, "getStaticReference", "()L" + SPRITE + ";", null,
                null);
        InsnList code = method.instructions;
        code.add(new VarInsnNode(Opcodes.ALOAD, 0));
        code.add(new MethodInsnNode(Opcodes.INVOKESTATIC, SELF, "sprite", "(Ljava/lang/Object;)Ljava/lang/Object;",
                false));
        code.add(new TypeInsnNode(Opcodes.CHECKCAST, SPRITE));
        code.add(new InsnNode(Opcodes.ARETURN));
        return method;
    }

    /** {@code addTextureBinder(binder)} first asks {@link #placed}: an unplaced classic binder is not added. */
    public static byte[] patchManager(byte[] bytes) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        for (MethodNode method : node.methods) {
            if (method.name.equals(ADD) && method.desc.equals("(L" + BINDER + ";)V")) {
                InsnList head = new InsnList();
                LabelNode placed = new LabelNode();
                head.add(new VarInsnNode(Opcodes.ALOAD, 1));
                head.add(new MethodInsnNode(Opcodes.INVOKESTATIC, SELF, "placed", "(Ljava/lang/Object;)Z", false));
                head.add(new JumpInsnNode(Opcodes.IFNE, placed));
                head.add(new InsnNode(Opcodes.RETURN));
                head.add(placed);
                method.instructions.insert(head);
                ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
                node.accept(writer);
                return writer.toByteArray();
            }
        }
        return null;
    }

    /**
     * Whether a binder may be added: any but a classic binder whose index is outside the classic indices of its
     * image, which StationAPI's atlas holds: the game's 256 sprites, and past them the ones ModLoader's longer
     * tables hand out (InfSprites), which get atlas sprites of their own numbers ({@link ClassicSprites}). A binder
     * outside is named and left undrawn, never drawn into another sprite. Decided by number, as mods add binders
     * before StationAPI's atlas is built.
     */
    public static boolean placed(Object binder) {
        if (!classic(binder.getClass()) || OwnImages.own(binder.getClass()) instanceof Method) {
            return true;
        }
        try {
            int index = field(binder.getClass(), INDEX).getInt(binder);
            int image = field(binder.getClass(), IMAGE).getInt(binder);
            if (index >= 0 && index < ClassicSprites.classicIndices(binder.getClass().getClassLoader(), image)) {
                return true;
            }
            LaunchFindings.recordFinding("textures.owner " + binder.getClass().getName() + " left undrawn: "
                    + (image == 1 ? "items" : "terrain") + " index " + index + " has no sprite in StationAPI's atlas");
            return false;
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("textures.owner: a binder's index unreadable: " + error, error);
        }
    }

    /** The atlas sprite of a classic binder's index: the terrain's, or the items' when its image is 1. */
    public static Object sprite(Object binder) {
        try {
            return atlasSprite(binder);
        } catch (IllegalArgumentException outside) {
            throw new IllegalStateException("textures.owner: " + binder.getClass().getName() + " has no sprite: "
                    + outside.getMessage(), outside);
        }
    }

    private static Object atlasSprite(Object binder) {
        try {
            Class<?> type = binder.getClass();
            int index = field(type, INDEX).getInt(binder);
            int image = field(type, IMAGE).getInt(binder);
            ClassLoader loader = ClassicTextures.class.getClassLoader();
            Class<?> atlases = Class.forName("net.modificationstation.stationapi.api.client.texture.atlas.Atlases",
                    true, loader);
            Object atlas = atlases.getMethod(image == 1 ? "getGuiItems" : "getTerrain").invoke(null);
            if (atlas == null) {
                throw new IllegalArgumentException("StationAPI's atlas is not built yet");
            }
            Object sprite = atlas.getClass().getMethod("getTexture", int.class).invoke(atlas, index);
            if (sprite == null) {
                throw new IllegalArgumentException("index " + index + " of " + (image == 1 ? "items" : "terrain"));
            }
            return sprite;
        } catch (java.lang.reflect.InvocationTargetException error) {
            if (error.getCause() instanceof IllegalArgumentException) {
                throw (IllegalArgumentException) error.getCause();
            }
            throw new IllegalStateException("textures.owner: StationAPI's atlas unreadable: " + error, error);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("textures.owner: StationAPI's atlas unreadable: " + error, error);
        }
    }

    /** Whether the class or a superclass carries the mark {@link #patch} leaves. */
    private static boolean classic(Class<?> type) {
        for (Class<?> each = type; each != null; each = each.getSuperclass()) {
            for (java.lang.reflect.Field field : each.getDeclaredFields()) {
                if (field.getName().equals(MARK)) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * What a classic binder measures as the bound terrain image: 16 tiles of its sprite's size; the game's
     * 256 pixels for an index with no sprite, which {@link #placed} keeps from being drawn.
     */
    public static int level(int target, int level, int pname, Object binder) {
        try {
            Object sprite;
            try {
                sprite = atlasSprite(binder);
            } catch (IllegalArgumentException outside) {
                return 256;
            }
            Method size = sprite.getClass().getMethod(pname == WIDTH ? "getWidth" : "getHeight");
            return 16 * (Integer) size.invoke(sprite);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("textures.owner: StationAPI's sprite unreadable: " + error, error);
        }
    }

    private static java.lang.reflect.Field field(Class<?> type, String name) throws NoSuchFieldException {
        for (Class<?> each = type; each != null; each = each.getSuperclass()) {
            try {
                java.lang.reflect.Field field = each.getDeclaredField(name);
                field.setAccessible(true);
                return field;
            } catch (NoSuchFieldException next) {
                // a superclass declares it
            }
        }
        throw new NoSuchFieldException(name);
    }
}
