package lazuria.mods.bridge125.sites;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * 1.2.5's {@code OpenGlHelper} holds the numbers of the colour and light texture units, and 1.2.5's game sets
 * them at its start, through the class's one static method without arguments; Beta has neither, so a 1.2.5 mod
 * that draws (TubeStuff's black hole chest) asked OpenGL for the texture unit 0, which is no unit. A driver that
 * notes the unit before it refuses the call (Mesa's threaded one) then reads and writes outside its own memory
 * at the next push of the texture matrix, and the game dies. The translated class runs that method as it loads,
 * at its first use, which is while something is drawn.
 */
public final class TextureUnits {
    /** {@code OpenGlHelper} in 1.2.5's client names. */
    static final String HELPER = "es";

    private TextureUnits() {
    }

    /** A 1.2.5 class's bytes, {@link #HELPER}'s with its start at the end of its static initialiser. */
    public static byte[] begun(String name, byte[] bytes) {
        if (!name.equals(HELPER)) {
            return bytes;
        }
        String[] start = new String[1];
        ClassReader reader = new ClassReader(bytes);
        reader.accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public MethodVisitor visitMethod(int access, String method, String desc, String signature, String[] thrown) {
                if ((access & Opcodes.ACC_STATIC) != 0 && desc.equals("()V") && !method.startsWith("<")) {
                    start[0] = method;
                }
                return null;
            }
        }, ClassReader.SKIP_CODE);
        ClassWriter writer = new ClassWriter(reader, 0);
        reader.accept(new ClassVisitor(Opcodes.ASM9, writer) {
            @Override
            public MethodVisitor visitMethod(int access, String method, String desc, String signature, String[] thrown) {
                MethodVisitor next = super.visitMethod(access, method, desc, signature, thrown);
                return !method.equals("<clinit>") || start[0] == null ? next : new MethodVisitor(Opcodes.ASM9, next) {
                    @Override
                    public void visitInsn(int opcode) {
                        if (opcode == Opcodes.RETURN) {
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, name, start[0], "()V", false);
                        }
                        super.visitInsn(opcode);
                    }
                };
            }
        }, 0);
        return writer.toByteArray();
    }
}
