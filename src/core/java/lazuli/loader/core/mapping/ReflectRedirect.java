package lazuli.loader.core.mapping;

import lazuli.loader.spi.ClassTransform;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * Sends a class's reflective lookups by name ({@code Class.forName}, {@code ClassLoader.loadClass},
 * {@code Class.getDeclaredField}, {@code getField}, {@code getDeclaredMethod}, {@code getMethod}),
 * its reads of a class's package ({@code Class.getPackage}) and of class names ({@code Class.getName},
 * {@code getSimpleName}, {@code StackTraceElement.getClassName}, {@code Field.getName}, {@code Method.getName}),
 * its writes through {@code Field.modifiers} ({@code Field.getInt}, {@code setInt}, {@code set}:
 * {@link FinalFields}), on Java 19 and later its field reads ({@code Field.get}, for {@code Thread.target}:
 * {@link ThreadTargets}), where the JDK hides either of those fields its field lists
 * ({@code Class.getDeclaredFields}, with the stand-ins) and the classes it defines at run time ({@code Unsafe.defineAnonymousClass}) to
 * {@link ReflectNames}, which translates between official and runtime names. Each call keeps its stack shape: an instance call becomes a static
 * call taking the receiver first. On Java 9 and later a collection's {@code toArray()} cast to a typed array is
 * given that type first ({@link ArrayCasts}), as Java 8 answered it.
 */
public final class ReflectRedirect implements ClassTransform {
    private static final String TARGET = "lazuli/loader/core/mapping/ReflectNames";
    private static final String[][] CALLS = {
        {"java/lang/Class", "forName", "(Ljava/lang/String;)Ljava/lang/Class;", "static"},
        {"java/lang/Class", "forName", "(Ljava/lang/String;ZLjava/lang/ClassLoader;)Ljava/lang/Class;", "static"},
        {"java/lang/ClassLoader", "loadClass", "(Ljava/lang/String;)Ljava/lang/Class;", "virtual"},
        {"java/lang/Class", "getDeclaredField", "(Ljava/lang/String;)Ljava/lang/reflect/Field;", "virtual"},
        {"java/lang/Class", "getField", "(Ljava/lang/String;)Ljava/lang/reflect/Field;", "virtual"},
        {"java/lang/Class", "getDeclaredMethod",
            "(Ljava/lang/String;[Ljava/lang/Class;)Ljava/lang/reflect/Method;", "virtual"},
        {"java/lang/Class", "getMethod", "(Ljava/lang/String;[Ljava/lang/Class;)Ljava/lang/reflect/Method;", "virtual"},
        {"java/lang/Class", "getName", "()Ljava/lang/String;", "virtual"},
        {"java/lang/Class", "getSimpleName", "()Ljava/lang/String;", "virtual"},
        {"java/lang/Class", "getPackage", "()Ljava/lang/Package;", "virtual"},
        {"java/lang/StackTraceElement", "getClassName", "()Ljava/lang/String;", "virtual"},
        {"java/lang/reflect/Field", "getName", "()Ljava/lang/String;", "virtual"},
        {"java/lang/reflect/Method", "getName", "()Ljava/lang/String;", "virtual"},
        {"java/lang/reflect/Field", "getInt", "(Ljava/lang/Object;)I", "virtual"},
        {"java/lang/reflect/Field", "setInt", "(Ljava/lang/Object;I)V", "virtual"},
        {"java/lang/reflect/Field", "set", "(Ljava/lang/Object;Ljava/lang/Object;)V", "virtual"},
        {"java/lang/reflect/Field", "get", "(Ljava/lang/Object;)Ljava/lang/Object;", "thread-target"},
        {"java/lang/Class", "getDeclaredFields", "()[Ljava/lang/reflect/Field;", "stand-ins"},
        {"sun/misc/Unsafe", "defineAnonymousClass", "(Ljava/lang/Class;[B[Ljava/lang/Object;)Ljava/lang/Class;", "object"},
    };

    @Override
    public byte[] transform(String name, byte[] bytes) {
        byte[] cast = ArrayCasts.needed() ? ArrayCasts.transform(bytes) : null;
        byte[] redirected = redirectCalls(cast != null ? cast : bytes);
        return redirected != null ? redirected : cast;
    }

    private static byte[] redirectCalls(byte[] bytes) {
        if (!mentions(new ClassReader(bytes))) {
            return null;
        }
        boolean[] changed = new boolean[1];
        ClassWriter writer = new ClassWriter(0);
        new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9, writer) {
            @Override
            public MethodVisitor visitMethod(int access, String method, String desc, String signature,
                    String[] exceptions) {
                return new MethodVisitor(Opcodes.ASM9, super.visitMethod(access, method, desc, signature, exceptions)) {
                    @Override
                    public void visitMethodInsn(int opcode, String owner, String call, String callDesc, boolean itf) {
                        String redirected = redirect(opcode, owner, call, callDesc);
                        if (redirected != null) {
                            changed[0] = true;
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, TARGET, call, redirected, false);
                        } else {
                            super.visitMethodInsn(opcode, owner, call, callDesc, itf);
                        }
                    }
                };
            }
        }, 0);
        return changed[0] ? writer.toByteArray() : null;
    }

    /** The static descriptor that replaces the call, or {@code null} when the call is not redirected. */
    static String redirect(int opcode, String owner, String name, String desc) {
        for (String[] call : CALLS) {
            if (!call[0].equals(owner) || !call[1].equals(name) || !call[2].equals(desc)) {
                continue;
            }
            if (call[3].equals("static")) {
                return opcode == Opcodes.INVOKESTATIC ? desc : null;
            }
            if (call[3].equals("thread-target") && !ThreadTargets.NEEDED
                    || call[3].equals("stand-ins") && !ReflectNames.STAND_INS) {
                return null;
            }
            String receiver = call[3].equals("object") ? "java/lang/Object" : owner;
            return opcode == Opcodes.INVOKEVIRTUAL ? "(L" + receiver + ";" + desc.substring(1) : null;
        }
        return null;
    }

    /** Whether the constant pool names any redirected method; most classes are left untouched. */
    private static boolean mentions(ClassReader reader) {
        char[] buffer = new char[reader.getMaxStringLength()];
        for (int i = 1; i < reader.getItemCount(); i++) {
            int offset = reader.getItem(i);
            if (offset == 0 || reader.readByte(offset - 1) != 12) { // CONSTANT_NameAndType
                continue;
            }
            String member = reader.readUTF8(offset, buffer);
            for (String[] call : CALLS) {
                if (call[1].equals(member)) {
                    return true;
                }
            }
        }
        return false;
    }
}
