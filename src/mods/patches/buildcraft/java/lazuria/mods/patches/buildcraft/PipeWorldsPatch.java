package lazuria.mods.patches.buildcraft;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import lazuria.api.AdapterContext;
import lazuria.api.Mappings;
import lazuria.mods.patches.HostedMod;
import org.objectweb.asm.Label;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

/** The client proxy's world number is always zero. A pipe at the same place in another world is a different pipe. */
public final class PipeWorldsPatch extends HostedMod implements Opcodes {
    private static final String SHA = "37baebd2a66fa06c387401dc2582975ddc9bce02d1a6688d21988e346f164e9c";
    private static final String INDEX = "buildcraft/core/PersistentWorld";

    @Override
    public String id() {
        return "mod-patch.pipe-worlds";
    }

    @Override
    public void configure(AdapterContext context) {
        inWorld(context, SHA, 1, n -> separate(n, context.mappings()), INDEX, "era125/" + INDEX);
    }

    /** Use the existing table so the bridge can release its world keys. The last-number shortcut cannot stay. */
    static boolean separate(ClassNode n, Mappings names) {
        String map = "java/util/HashMap";
        if (n.fields.stream().noneMatch(f -> f.name.equals("worlds") && f.desc.equals("L" + map + ";"))) {
            return false;
        }
        for (MethodNode m : n.methods) {
            if (!m.name.equals("getWorld") || (m.access & ACC_STATIC) == 0 || !m.desc.endsWith(")L" + n.name + ";")) {
                continue;
            }
            m.instructions.clear();
            m.tryCatchBlocks.clear();
            m.localVariables = null;
            m.visitVarInsn(ALOAD, 0);
            m.visitLdcInsn(Type.getObjectType(names.mapClass("official", "fd")));
            m.visitMethodInsn(INVOKESTATIC, Type.getInternalName(PipeWorldsPatch.class), "owner",
                    "(Ljava/lang/Object;Ljava/lang/Class;)Ljava/lang/Object;", false);
            m.visitVarInsn(ASTORE, 1);
            m.visitFieldInsn(GETSTATIC, n.name, "worlds", "L" + map + ";");
            m.visitVarInsn(ALOAD, 1);
            m.visitMethodInsn(INVOKEVIRTUAL, map, "get", "(Ljava/lang/Object;)Ljava/lang/Object;", false);
            m.visitTypeInsn(CHECKCAST, n.name);
            m.visitInsn(DUP);
            Label found = new Label();
            m.visitJumpInsn(IFNONNULL, found);
            m.visitInsn(POP);
            m.visitTypeInsn(NEW, n.name);
            m.visitInsn(DUP);
            m.visitMethodInsn(INVOKESPECIAL, n.name, "<init>", "()V", false);
            m.visitVarInsn(ALOAD, 1);
            m.visitJumpInsn(IFNULL, found);
            m.visitInsn(DUP);
            m.visitFieldInsn(GETSTATIC, n.name, "worlds", "L" + map + ";");
            m.visitInsn(SWAP);
            m.visitVarInsn(ALOAD, 1);
            m.visitInsn(SWAP);
            m.visitMethodInsn(INVOKEVIRTUAL, map, "put", "(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;", false);
            m.visitInsn(POP);
            m.visitLabel(found);
            if ((n.version & 0xffff) >= V1_6) {
                m.visitFrame(F_SAME1, 0, null, 1, new Object[] {n.name});
            }
            m.visitInsn(ARETURN);
            return true;
        }
        return false;
    }

    /** Chunk rendering asks through a region. Never retain an unfamiliar view or give it another world's pipes. */
    public static Object owner(Object view, Class<?> world) {
        if (view == null || world.isInstance(view)) {
            return view;
        }
        for (Class<?> type = view.getClass(); type != null; type = type.getSuperclass()) {
            for (Field f : type.getDeclaredFields()) {
                if (!Modifier.isStatic(f.getModifiers()) && world.isAssignableFrom(f.getType())) {
                    try {
                        f.setAccessible(true);
                        return f.get(view);
                    } catch (IllegalAccessException | SecurityException unavailable) {
                        return null;
                    }
                }
            }
        }
        return null;
    }
}
