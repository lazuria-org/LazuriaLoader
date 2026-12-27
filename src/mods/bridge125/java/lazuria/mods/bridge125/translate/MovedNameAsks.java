package lazuria.mods.bridge125.translate;

import java.util.HashMap;
import java.util.Map;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * Rule {@code classes.era125-asked}: with several ecosystems, a 1.2.5 class that looks a class up by name, or asks a
 * class its simple name, asks the bridge's {@code MovedNames}, which knows the classes {@link Namespace125} moved.
 */
final class MovedNameAsks extends ClassVisitor {
    private static final String NAMES = Api125.ROOT + "MovedNames";
    /** Each call to its helper's name and descriptor: the receiver first when there is one. */
    private static final Map<String, String[]> ASKS = new HashMap<>();

    static {
        String type = "Ljava/lang/Class;";
        ASKS.put("java/lang/Class.forName(Ljava/lang/String;)" + type, new String[] {"forName", "(Ljava/lang/String;)" + type});
        ASKS.put("java/lang/Class.forName(Ljava/lang/String;ZLjava/lang/ClassLoader;)" + type, new String[] {"forName",
            "(Ljava/lang/String;ZLjava/lang/ClassLoader;)" + type});
        ASKS.put("java/lang/ClassLoader.loadClass(Ljava/lang/String;)" + type, new String[] {"loadClass",
            "(Ljava/lang/ClassLoader;Ljava/lang/String;)" + type});
        ASKS.put("java/lang/Class.getSimpleName()Ljava/lang/String;", new String[] {"simpleName", "(" + type + ")Ljava/lang/String;"});
    }

    MovedNameAsks(ClassVisitor next) {
        super(Opcodes.ASM9, next);
    }

    @Override
    public MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] exceptions) {
        return new MethodVisitor(Opcodes.ASM9, super.visitMethod(access, name, desc, signature, exceptions)) {
            @Override
            public void visitMethodInsn(int opcode, String owner, String n, String d, boolean itf) {
                String[] helper = ASKS.get(owner + "." + n + d);
                if (helper == null) {
                    super.visitMethodInsn(opcode, owner, n, d, itf);
                } else {
                    super.visitMethodInsn(Opcodes.INVOKESTATIC, NAMES, helper[0], helper[1], false);
                }
            }
        };
    }
}
