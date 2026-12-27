package lazuria.mods.bridge125.translate;

import java.util.ArrayDeque;
import java.util.Collection;
import java.util.Deque;
import java.util.SortedSet;
import java.util.TreeSet;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.commons.Remapper;

/**
 * The 1.2.5-only game classes and constant holders a set of mod classes reaches, directly or through
 * each other: what the bridge translates out of the player's 1.2.5 JAR beside the mods. The closure
 * follows every class a class file names and every 1.2.5-only constant it reads.
 */
final class Reach125 {
    /**
     * A reached class whose effects the bridge applies with another 1.2.5 class: enchantments ({@code jt}) with
     * 1.2.5's {@code EnchantmentHelper} ({@code ais}, asked by {@code api/era/EnchantEffects}).
     */
    private static final java.util.Map<String, String> COMPANIONS = java.util.Collections.singletonMap("jt", "ais");

    private Reach125() {
    }

    /** The reached classes, in 1.2.5 names (holders by their {@link Content125} names). */
    static SortedSet<String> closure(Era125Names names, Collection<byte[]> classes) {
        SortedSet<String> reached = new TreeSet<>();
        Deque<String> queue = new ArrayDeque<>();
        for (byte[] bytes : classes) {
            scan(names, bytes, queue);
        }
        while (!queue.isEmpty()) {
            String name = queue.poll();
            if (reached.add(name)) {
                scan(names, names.archiveBytes(name), queue);
                String companion = COMPANIONS.get(name);
                if (companion != null && names.isTranslated(companion)) {
                    queue.add(companion);
                }
            }
        }
        return reached;
    }

    private static void scan(Era125Names names, byte[] bytes, Deque<String> queue) {
        Remapper recorder = new Remapper(Opcodes.ASM9) {
            @Override
            public String map(String internalName) {
                if (names.isTranslated(internalName)) {
                    queue.add(internalName);
                }
                return internalName;
            }
        };
        ClassVisitor reads = new ClassVisitor(Opcodes.ASM9) {
            @Override
            public MethodVisitor visitMethod(int access, String name, String desc, String signature,
                    String[] exceptions) {
                return new MethodVisitor(Opcodes.ASM9) {
                    @Override
                    public void visitFieldInsn(int opcode, String owner, String field, String fieldDesc) {
                        String holder = opcode == Opcodes.GETSTATIC && !names.isTranslated(owner)
                                ? names.holder(owner, field, fieldDesc) : null;
                        if (holder != null) {
                            queue.add(holder);
                        }
                    }
                };
            }
        };
        new ClassReader(bytes).accept(new ClassRemapper(reads, recorder), ClassReader.SKIP_FRAMES);
    }
}
