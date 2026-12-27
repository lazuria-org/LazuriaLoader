package lazuria.mods.stationapi.compat.textures;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Who answers a classic resource path StationAPI cannot name (docs/resolver/screen.md, "Textures"): the
 * texture pack, as without StationAPI. StationAPI asks its resource manager first for each texture pack
 * resource, and its manager refuses a path that is no resource name ({@code orange juice.png}: a space)
 * with an exception, where a path it does not hold falls through to the texture pack. A path StationAPI
 * cannot name is no resource of its packs, so here it is asked as one it does not hold.
 */
public final class ResourceNames {
    /** The texture packs (official {@code i}, {@code vp}) in intermediary names. */
    public static final Set<String> PACKS = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
            "net/minecraft/unmapped/C_74530968", "net/minecraft/unmapped/C_55615542")));
    private static final String HANDLER = "stationapi_getFromResourceManager";
    private static final String SELF = ResourceNames.class.getName().replace('.', '/');
    /** A path StationAPI can name and no pack holds. */
    static final String UNNAMED = "/lazuria/unnamed-classic-resource";
    private static volatile Method split;

    private ResourceNames() {
    }

    /** StationAPI's handler call gets {@link #named} on its path; null when the class has no such call. */
    public static byte[] patch(byte[] bytes) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        int calls = 0;
        for (MethodNode method : node.methods) {
            for (AbstractInsnNode insn : method.instructions.toArray()) {
                if (insn instanceof MethodInsnNode && ((MethodInsnNode) insn).name.endsWith(HANDLER)
                        && ((MethodInsnNode) insn).desc.startsWith("(Ljava/lang/String;L")) {
                    InsnList path = new InsnList();
                    path.add(new InsnNode(Opcodes.SWAP));
                    path.add(new MethodInsnNode(Opcodes.INVOKESTATIC, SELF, "named",
                            "(Ljava/lang/String;)Ljava/lang/String;", false));
                    path.add(new InsnNode(Opcodes.SWAP));
                    method.instructions.insertBefore(insn, path);
                    calls++;
                }
            }
        }
        if (calls == 0) {
            return null;
        }
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        node.accept(writer);
        return writer.toByteArray();
    }

    /** The path when StationAPI can name it; else {@link #UNNAMED}, which its packs do not hold. */
    public static String named(String path) {
        if (path == null || !path.startsWith("/")) {
            return path;
        }
        try {
            Method each = split;
            if (each == null) {
                Class<?> util = Class.forName("net.modificationstation.stationapi.api.util.PathUtil", true,
                        ResourceNames.class.getClassLoader());
                each = util.getMethod("split", String.class);
                split = each;
            }
            Object result = each.invoke(null, path.substring(1));
            Object error = each.getReturnType().getMethod("error").invoke(result);
            return ((java.util.Optional<?>) error).isPresent() ? UNNAMED : path;
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("StationAPI's resource names unreadable: " + error, error);
        }
    }
}
