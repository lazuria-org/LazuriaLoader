package lazuria.mods.patches.buildcraft;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import lazuria.api.Mappings;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodNode;

public final class PathMarkerTests implements Opcodes {
    private PathMarkerTests() {
    }

    public static void testBothPathMarkerLinksHaveSavedCoordinates() {
        ClassNode n = new ClassNode();
        MethodNode save = new MethodNode(ACC_PUBLIC, "b", "(Lnu;)V", null, null);
        n.methods.add(save);
        for (int index : new int[] {ICONST_0, ICONST_1}) {
            for (String key : Arrays.asList("x0", "y0", "z0")) {
                save.visitLdcInsn(key);
                save.visitVarInsn(ALOAD, 0);
                save.visitFieldInsn(GETFIELD, "Marker", "links", "[LMarker;");
                save.visitInsn(index);
                save.visitInsn(AALOAD);
            }
        }
        Mappings names = (Mappings) Proxy.newProxyInstance(PathMarkerTests.class.getClassLoader(),
                new Class<?>[] {Mappings.class}, (p, m, a) -> a.length == 4 ? a[2] : a[1]);
        if (!PathMarkerPatch.links(n, names)) {
            throw new AssertionError("save method missed");
        }
        List<Object> keys = new ArrayList<>();
        for (AbstractInsnNode i : save.instructions) {
            if (i instanceof LdcInsnNode) {
                keys.add(((LdcInsnNode) i).cst);
            }
        }
        if (!keys.equals(Arrays.asList("x0", "y0", "z0", "x1", "y1", "z1"))) {
            throw new AssertionError(keys);
        }
    }
}
