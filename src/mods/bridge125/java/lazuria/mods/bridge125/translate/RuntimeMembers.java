package lazuria.mods.bridge125.translate;

import java.util.function.Function;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.FieldVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/** Which members the classes a translated mod runs against declare: the game's, the bridge API's and the platform's. */
final class RuntimeMembers {
    private final Function<String, byte[]> game;
    private final Function<String, byte[]> api;
    private final PlatformClasses platform = new PlatformClasses();

    RuntimeMembers(Function<String, byte[]> game, Function<String, byte[]> api) {
        this.game = game;
        this.api = api;
    }

    /** A platform class's bytes (JDK, LWJGL and the game's other libraries), or {@code null}. */
    byte[] platform(String name) {
        return platform.bytes(name);
    }

    /** Whether a runtime class (game, API or JDK) or one of its parents declares the member. */
    boolean has(String owner, String name, String desc, boolean method, int depth) {
        byte[] bytes = bytes(owner);
        if (bytes == null || depth > 64) {
            return false;
        }
        if (declares(bytes, name, desc, method)) {
            return true;
        }
        ClassReader reader = new ClassReader(bytes);
        if (reader.getSuperName() != null && has(reader.getSuperName(), name, desc, method, depth + 1)) {
            return true;
        }
        for (String parent : reader.getInterfaces()) {
            if (has(parent, name, desc, method, depth + 1)) {
                return true;
            }
        }
        return false;
    }

    /** Whether the member a runtime class finds (itself or through its parents) is private there. */
    boolean isPrivate(String owner, String name, String desc, boolean method, int depth) {
        byte[] bytes = bytes(owner);
        if (bytes == null || depth > 64) {
            return false;
        }
        int[] access = {-1};
        new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public FieldVisitor visitField(int flags, String n, String d, String s, Object v) {
                access[0] = !method && n.equals(name) && d.equals(desc) ? flags : access[0];
                return null;
            }

            @Override
            public MethodVisitor visitMethod(int flags, String n, String d, String s, String[] e) {
                access[0] = method && n.equals(name) && d.equals(desc) ? flags : access[0];
                return null;
            }
        }, ClassReader.SKIP_CODE);
        if (access[0] >= 0) {
            return (access[0] & Opcodes.ACC_PRIVATE) != 0;
        }
        String parent = new ClassReader(bytes).getSuperName();
        return parent != null && isPrivate(parent, name, desc, method, depth + 1);
    }

    byte[] bytes(String runtimeName) {
        byte[] bytes = game.apply(runtimeName);
        if (bytes == null) {
            bytes = api.apply(runtimeName);
        }
        return bytes == null ? platform.bytes(runtimeName) : bytes;
    }

    static boolean declares(byte[] bytes, String name, String desc, boolean method) {
        if (bytes == null) {
            return false;
        }
        boolean[] found = new boolean[1];
        new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public FieldVisitor visitField(int access, String n, String d, String s, Object v) {
                found[0] |= !method && n.equals(name) && d.equals(desc);
                return null;
            }

            @Override
            public MethodVisitor visitMethod(int access, String n, String d, String s, String[] e) {
                found[0] |= method && n.equals(name) && d.equals(desc);
                return null;
            }
        }, ClassReader.SKIP_CODE);
        return found[0];
    }
}
