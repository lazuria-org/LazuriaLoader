package lazuria.mods.stationapi.compat.textures;

import java.lang.reflect.Method;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * The texture binders that draw into an image of their own (docs/resolver/screen.md, "Textures"): a class that
 * replaces the binder's {@code bind(textureManager)} binds its mod's own sheet (Forestry's and Railcraft's liquids,
 * MineFactory Reloaded's and BuildCraft's frames), and its index is a place in that sheet, not a terrain index. With
 * StationAPI the binder's tick never binds, as each binder is to name an atlas sprite: such a binder would be drawn
 * over the atlas sprite of the same number (Forestry's liquids over stone, dirt, gravel and glass). Here it binds its
 * sheet and is drawn there, as on Beta, and the atlas is bound again for the next binder that names a sprite.
 */
public final class OwnImages {
    private static final String BIND = "m_84964034";
    private static final String HANDLER = "stationapi_tick_preventBindingTextureAndCheckCustomBinder";
    private static final String PROVIDER = "net/modificationstation/stationapi/api/client/texture/binder/"
            + "StaticReferenceProvider";
    private static final String SELF = OwnImages.class.getName().replace('.', '/');
    private static final int TEXTURE = 3553;
    private static final int BOUND = 32873;
    /** Per binder class, its own {@code bind}; {@link #GAMES} for a class that keeps the game's. */
    private static final Map<Class<?>, Object> BINDS = new ConcurrentHashMap<>();
    private static final Object GAMES = new Object();
    private static Method bindTexture;
    private static Method getInteger;
    private static int atlas;

    private OwnImages() {
    }

    /** Whether the class replaces the binder's {@code bind}: it draws into an image of its own. */
    public static boolean replacesBind(ClassNode node) {
        for (MethodNode method : node.methods) {
            if (method.name.equals(BIND) && method.desc.equals("(L" + ClassicTextures.MANAGER + ";)V")) {
                return true;
            }
        }
        return false;
    }

    /** The texture manager with StationAPI's binder check asking here first; null without that check. */
    public static byte[] patch(byte[] bytes) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        for (MethodNode method : node.methods) {
            if (!method.name.endsWith(HANDLER)) {
                continue;
            }
            for (AbstractInsnNode insn : method.instructions.toArray()) {
                if (insn.getOpcode() == Opcodes.INSTANCEOF && ((TypeInsnNode) insn).desc.equals(PROVIDER)) {
                    method.instructions.set(insn, new MethodInsnNode(Opcodes.INVOKESTATIC, SELF, "provides",
                            "(Ljava/lang/Object;)Z", false));
                }
            }
            InsnList head = new InsnList();
            head.add(new VarInsnNode(Opcodes.ALOAD, 1));
            head.add(new VarInsnNode(Opcodes.ALOAD, 2));
            head.add(new MethodInsnNode(Opcodes.INVOKESTATIC, SELF, "bind", "(Ljava/lang/Object;Ljava/lang/Object;)V",
                    false));
            method.instructions.insert(head);
            ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
            node.accept(writer);
            return writer.toByteArray();
        }
        return null;
    }

    /** Before a binder is drawn: a binder with its own image binds it, any other finds the atlas bound. */
    public static void bind(Object binder, Object manager) {
        Object own = own(binder.getClass());
        try {
            if (own != GAMES) {
                if (atlas == 0) {
                    atlas = (Integer) gl().invoke(null, BOUND);
                }
                ((Method) own).invoke(binder, manager);
            } else if (atlas != 0) {
                gl();
                bindTexture.invoke(null, TEXTURE, atlas);
                atlas = 0;
            }
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("textures.own-image: " + binder.getClass().getName() + ": " + error, error);
        }
    }

    /** Whether the binder names an atlas sprite, and draws into no image of its own. */
    public static boolean provides(Object binder) {
        if (own(binder.getClass()) != GAMES) {
            return false;
        }
        try {
            return Class.forName(PROVIDER.replace('/', '.'), false, OwnImages.class.getClassLoader()).isInstance(binder);
        } catch (ClassNotFoundException error) {
            throw new IllegalStateException("textures.own-image: " + error, error);
        }
    }

    /** The {@code bind} a binder's class or a superclass of its mod declares; {@link #GAMES} for the game's. */
    static Object own(Class<?> binder) {
        return BINDS.computeIfAbsent(binder, type -> {
            for (Class<?> each = type; each != null && !each.getName().equals(ClassicTextures.BINDER.replace('/', '.'));
                    each = each.getSuperclass()) {
                if (each.getName().startsWith("net.modificationstation.")) {
                    return GAMES;
                }
                for (Method method : each.getDeclaredMethods()) {
                    if (method.getName().equals(BIND) && method.getParameterCount() == 1) {
                        method.setAccessible(true);
                        return method;
                    }
                }
            }
            return GAMES;
        });
    }

    private static Method gl() throws ReflectiveOperationException {
        if (getInteger == null) {
            Class<?> gl = Class.forName("org.lwjgl.opengl.GL11", true, OwnImages.class.getClassLoader());
            bindTexture = gl.getMethod("glBindTexture", int.class, int.class);
            getInteger = gl.getMethod("glGetInteger", int.class);
        }
        return getInteger;
    }
}
