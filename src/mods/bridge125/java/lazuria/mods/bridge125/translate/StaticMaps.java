package lazuria.mods.bridge125.translate;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

/**
 * Rule {@code worlds.left-forgotten}: a 1.2.5 class with a static map tells the bridge of itself once it is initialized
 * ({@code api/era/worlds/LeftWorlds}). A mod keeps what it knows of a world, or of a player, in such a map by the world itself,
 * and never takes it out: every world a client left stayed in its memory. Rewritten in 1.2.5 names, before the class is
 * renamed.
 */
final class StaticMaps extends ClassVisitor {
    private static final String KEEPER = Api125.ROOT + "era/worlds/LeftWorlds";
    private static final Set<String> MAPS = new HashSet<>(Arrays.asList("Ljava/util/Map;", "Ljava/util/HashMap;",
            "Ljava/util/WeakHashMap;", "Ljava/util/IdentityHashMap;", "Ljava/util/LinkedHashMap;", "Ljava/util/TreeMap;",
            "Ljava/util/Hashtable;", "Ljava/util/concurrent/ConcurrentHashMap;"));
    private String self;
    private boolean maps;
    private boolean told;

    StaticMaps(ClassVisitor next) {
        super(Opcodes.ASM9, next);
    }

    @Override
    public void visit(int version, int access, String name, String signature, String superName, String[] interfaces) {
        // a class constant needs Java 5's class files; an interface's maps are constants nobody adds a world to
        self = (version & 0xffff) >= Opcodes.V1_5 && (access & Opcodes.ACC_INTERFACE) == 0 ? name : null;
        super.visit(version, access, name, signature, superName, interfaces);
    }

    @Override
    public org.objectweb.asm.FieldVisitor visitField(int access, String name, String desc, String signature, Object value) {
        maps |= self != null && (access & Opcodes.ACC_STATIC) != 0 && MAPS.contains(desc);
        return super.visitField(access, name, desc, signature, value);
    }

    @Override
    public MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] exceptions) {
        MethodVisitor out = super.visitMethod(access, name, desc, signature, exceptions);
        if (!maps || !name.equals("<clinit>")) {
            return out;
        }
        told = true;
        return new MethodVisitor(Opcodes.ASM9, out) {
            @Override
            public void visitInsn(int opcode) {
                if (opcode == Opcodes.RETURN) {
                    tell(mv);
                }
                super.visitInsn(opcode);
            }

            @Override
            public void visitMaxs(int stack, int locals) {
                super.visitMaxs(stack + 1, locals);
            }
        };
    }

    @Override
    public void visitEnd() {
        if (maps && !told) {
            MethodVisitor out = super.visitMethod(Opcodes.ACC_STATIC, "<clinit>", "()V", null, null);
            out.visitCode();
            tell(out);
            out.visitInsn(Opcodes.RETURN);
            out.visitMaxs(1, 0);
            out.visitEnd();
        }
        super.visitEnd();
    }

    private void tell(MethodVisitor out) {
        out.visitLdcInsn(Type.getObjectType(self));
        out.visitMethodInsn(Opcodes.INVOKESTATIC, KEEPER, "holds", "(Ljava/lang/Class;)V", false);
    }
}
