package lazuria.mods.patches.zeppelin;

import java.util.Arrays;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import lazuria.api.Adapter;
import lazuria.api.AdapterContext;
import lazuria.api.Archive;
import lazuria.api.Claim;
import lazuria.api.ClassTransform;
import lazuria.api.Environment;
import lazuria.api.Mappings;
import lazuria.api.Severity;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Zeppelin takes a ship's machines aboard in two ways that a 1.2.5 mod's do not bear.
 *
 * <ul>
 *   <li>It puts an empty one, new from its class, in the world in each one's place, and asks how much that holds. A
 *       Forestry engine or machine has its inner one only once it ran in a world, and the question ended the game.
 *       {@code CraftTileEntity.isSupportedTile} says yes to everything; it says no to a class whose new one cannot
 *       answer. Zeppelin then takes the block aboard as a block, and what it held falls to the ground.
 *   <li>The ship's small world ({@code BlockGrid}) has no chunks, and the machine runs on in it. One that looks for
 *       entities about it, as Railcraft's item unloader does for carts, ended the game. That world has none.
 * </ul>
 */
public final class ZeppelinCargoPatch implements Adapter {
    private static final String TILE = "Zeppelin/CraftTileEntity";
    private static final String GRID = "Zeppelin/BlockGrid";
    private static final String SELF = "lazuria/mods/patches/zeppelin/ZeppelinCargoPatch";
    private static final Map<Class<?>, Boolean> ANSWERS = new ConcurrentHashMap<>();
    /** The runtime names of a store's size and of its look at a slot. */
    private static volatile String size;
    private static volatile String slot;

    @Override
    public String id() {
        return "mod-patch.zeppelin-cargo";
    }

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
        Mappings names = context.mappings();
        size = names.mapMethod("official", "lw", "a", "()I");
        slot = names.mapMethod("official", "lw", "f_", "(I)Liz;");
        String tile = names.mapDescriptor("official", "(Low;)Z");
        String found = names.mapMethod("official", "fd", "a", "(Ljava/lang/Class;Leq;)Ljava/util/List;");
        String finds = names.mapDescriptor("official", "(Ljava/lang/Class;Leq;)Ljava/util/List;");
        context.transforms().register("zeppelin-cargo", ClassTransform.Phase.PATCH, 0, ClassTransform.Scope.MOD,
                Arrays.asList(TILE, GRID), (name, bytes) -> {
                    byte[] out = name.equals(TILE) ? supports(bytes, tile) : empty(bytes, found, finds);
                    context.diagnostics().log(out == null ? Severity.WARNING : Severity.INFO, name + ": "
                            + (out == null ? "Zeppelin's way with machines aboard not found; left as it is"
                            : "a machine Zeppelin cannot copy goes aboard as a block, and none looks for chunks there"));
                    return out;
                });
    }

    /** Whether a new one of the machine's class can say how much it holds. */
    public static boolean supported(Object machine) {
        return machine != null && ANSWERS.computeIfAbsent(machine.getClass(), type -> copies(type, size, slot));
    }

    static boolean copies(Class<?> type, String size, String slot) {
        try {
            Object fresh = type.newInstance();
            java.lang.reflect.Method holds;
            try {
                holds = type.getMethod(size);
            } catch (NoSuchMethodException none) {
                return true; // no store: nothing is asked of it
            }
            holds.setAccessible(true);
            java.lang.reflect.Method lies = type.getMethod(slot, int.class);
            lies.setAccessible(true);
            for (int i = 0; i < (Integer) holds.invoke(fresh); i++) {
                lies.invoke(fresh, i);
            }
            return true;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError fails) {
            return false;
        }
    }

    /** The class with {@code isSupportedTile} asking {@link #supported}, or null when it has none. */
    public static byte[] supports(byte[] bytes, String desc) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        MethodNode asked = null;
        for (MethodNode method : node.methods) {
            asked = method.name.equals("isSupportedTile") && method.desc.equals(desc) ? method : asked;
        }
        if (asked == null || (asked.access & Opcodes.ACC_STATIC) == 0) {
            return null;
        }
        node.methods.remove(asked);
        MethodVisitor m = node.visitMethod(asked.access, asked.name, asked.desc, null, null);
        m.visitCode();
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitMethodInsn(Opcodes.INVOKESTATIC, SELF, "supported", "(Ljava/lang/Object;)Z", false);
        m.visitInsn(Opcodes.IRETURN);
        m.visitMaxs(1, 1);
        m.visitEnd();
        return written(node);
    }

    /** The class with the world's search for entities of a class in a box finding none, or null when it has its own. */
    public static byte[] empty(byte[] bytes, String name, String desc) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        for (MethodNode method : node.methods) {
            if (method.name.equals(name) && method.desc.equals(desc)) {
                return null;
            }
        }
        MethodVisitor m = node.visitMethod(Opcodes.ACC_PUBLIC, name, desc, null, null);
        m.visitCode();
        m.visitTypeInsn(Opcodes.NEW, "java/util/ArrayList");
        m.visitInsn(Opcodes.DUP);
        m.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/util/ArrayList", "<init>", "()V", false);
        m.visitInsn(Opcodes.ARETURN);
        m.visitMaxs(2, 3);
        m.visitEnd();
        return written(node);
    }

    private static byte[] written(ClassNode node) {
        ClassWriter writer = new ClassWriter(0);
        node.accept(writer);
        return writer.toByteArray();
    }
}
