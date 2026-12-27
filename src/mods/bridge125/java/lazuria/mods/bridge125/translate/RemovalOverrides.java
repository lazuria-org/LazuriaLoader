package lazuria.mods.bridge125.translate;

import java.util.Collections;
import java.util.Set;
import lazuria.api.ClassTransform;
import lazuria.api.Mappings;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * Forge 1.2.5's chunk removes the block entity of a block it replaces, once it told the block ({@code
 * onBlockRemoval}), whatever the block's own method did. Beta's chunk only tells the block, and other mods bring
 * chunks of their own (StationAPI's), so the block's method does it: a 1.2.5 block's override moves to
 * {@code <name>$era125} and the class gets the method under its own name, which calls it and then
 * {@code api/era/Blocks.replaced}; Beta's {@code Block.onRemoved}, as a {@code PATCH}, does so for a block with none.
 */
public final class RemovalOverrides implements ClassTransform {
    private static final String U = "net/minecraft/unmapped/";
    private static final String BLOCK = U + "C_81592558";
    private static final String WORLD = U + "C_64041439";
    private final String block;
    private final String[] removed;

    public RemovalOverrides(Mappings m) {
        String desc = "(L" + WORLD + ";III)V";
        block = m.mapClass("intermediary", BLOCK);
        removed = new String[] {block, m.mapMethod("intermediary", BLOCK, "m_13356966", desc),
            m.mapDescriptor("intermediary", desc)};
    }

    public Set<String> targets() {
        return Collections.singleton(block);
    }

    @Override
    public byte[] transform(String name, byte[] bytes) {
        ClassWriter writer = new ClassWriter(0);
        new ClassReader(bytes).accept(told(removed, block, writer), 0);
        return writer.toByteArray();
    }

    /** Wraps the remapped class's writer when the class is a block that overrides {@code onBlockRemoval}. */
    static ClassVisitor wrap(Era125Names names, byte[] bytes, ClassVisitor next) {
        String self = new ClassReader(bytes).getClassName();
        return Era125Members.descends(names, self, "pb", 0) && RuntimeMembers.declares(bytes, "b_", "(Lxd;III)V", true)
                ? told(names.runtime(names.resolve(self, "b_", "(Lxd;III)V", true), true), names.runtimeClass("pb"), next)
                : next;
    }

    private static ClassVisitor told(String[] target, String block, ClassVisitor next) {
        return new ClassVisitor(Opcodes.ASM9, next) {
            private String owner;
            private int access = -1;

            @Override
            public void visit(int version, int acc, String name, String sig, String superName, String[] itfs) {
                owner = name;
                super.visit(version, acc, name, sig, superName, itfs);
            }

            @Override
            public MethodVisitor visitMethod(int acc, String name, String desc, String signature, String[] ex) {
                if (name.equals(target[1]) && desc.equals(target[2])
                        && (acc & (Opcodes.ACC_STATIC | Opcodes.ACC_ABSTRACT)) == 0) {
                    access = acc;
                    return super.visitMethod(acc, name + SubtypeOverrides.SUFFIX, desc, signature, ex);
                }
                return super.visitMethod(acc, name, desc, signature, ex);
            }

            @Override
            public void visitEnd() {
                if (access >= 0) {
                    MethodVisitor m = super.visitMethod(access, target[1], target[2], null, null);
                    m.visitCode();
                    arguments(m);
                    // its own, not a subclass's: that one may be calling this as its super
                    m.visitMethodInsn(Opcodes.INVOKESPECIAL, owner, target[1] + SubtypeOverrides.SUFFIX, target[2], false);
                    arguments(m);
                    m.visitLdcInsn(owner);
                    m.visitLdcInsn(target[1]);
                    m.visitMethodInsn(Opcodes.INVOKESTATIC, Era125Members.HELPERS + "Blocks", "replaced", "(L" + block
                            + ";" + target[2].substring(1, target[2].indexOf(')')) + "Ljava/lang/String;Ljava/lang/String;)V",
                            false);
                    m.visitInsn(Opcodes.RETURN);
                    m.visitMaxs(7, 5);
                    m.visitEnd();
                }
                super.visitEnd();
            }

            private void arguments(MethodVisitor m) {
                m.visitVarInsn(Opcodes.ALOAD, 0);
                m.visitVarInsn(Opcodes.ALOAD, 1);
                for (int local = 2; local <= 4; local++) {
                    m.visitVarInsn(Opcodes.ILOAD, local);
                }
            }
        };
    }
}
