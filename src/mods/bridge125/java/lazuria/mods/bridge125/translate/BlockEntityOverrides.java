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
 * Forge 1.2.5's chunk keeps a block's block entity itself, whatever the block's own methods do: it makes a missing one
 * once it told the block it was added ({@code onBlockAdded}), and removes it once it told the block it was replaced
 * ({@code onBlockRemoval}). Beta's chunk only tells the block, and other mods bring chunks of their own (StationAPI's),
 * so the block's methods do it: a 1.2.5 block's override moves to {@code <name>$era125} and the class gets the method
 * under its own name, which calls it and then {@code api/era/chunks/BlockEntityKeeper.added} or {@code replaced}; Beta's {@code Block}
 * gets the same, as a {@code PATCH}, for a block with no override.
 */
public final class BlockEntityOverrides implements ClassTransform {
    private static final String U = "net/minecraft/unmapped/";
    private static final String BLOCK = U + "C_81592558";
    private static final String WORLD = U + "C_64041439";
    /** {1.2.5 name, Beta's intermediary name, helper of {@code Blocks}}, each {@code (world, x, y, z)}. */
    private static final String[][] ROWS = {{"a", "m_69334720", "added"}, {"b_", "m_13356966", "replaced"}};
    private final String block;
    private final String[][] told = new String[ROWS.length][];

    public BlockEntityOverrides(Mappings m) {
        String desc = "(L" + WORLD + ";III)V";
        block = m.mapClass("intermediary", BLOCK);
        for (int i = 0; i < ROWS.length; i++) {
            told[i] = new String[] {block, m.mapMethod("intermediary", BLOCK, ROWS[i][1], desc),
                m.mapDescriptor("intermediary", desc)};
        }
    }

    public Set<String> targets() {
        return Collections.singleton(block);
    }

    @Override
    public byte[] transform(String name, byte[] bytes) {
        ClassWriter writer = new ClassWriter(0);
        ClassVisitor out = writer;
        for (int i = 0; i < ROWS.length; i++) {
            out = then(told[i], ROWS[i][2], block, out);
        }
        new ClassReader(bytes).accept(out, 0);
        return writer.toByteArray();
    }

    /** Wraps the remapped class's writer when the class is a block that overrides one of them. */
    static ClassVisitor wrap(Era125Names names, byte[] bytes, ClassVisitor next) {
        String self = new ClassReader(bytes).getClassName();
        ClassVisitor out = next;
        if (Era125Members.descends(names, self, "pb", 0)) {
            for (String[] row : ROWS) {
                if (RuntimeMembers.declares(bytes, row[0], "(Lxd;III)V", true)) {
                    out = then(names.runtime(names.resolve(self, row[0], "(Lxd;III)V", true), true), row[2],
                            names.runtimeClass("pb"), out);
                }
            }
        }
        return out;
    }

    private static ClassVisitor then(String[] target, String helper, String block, ClassVisitor next) {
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
                    m.visitMethodInsn(Opcodes.INVOKESTATIC, Era125Members.HELPERS + "chunks/BlockEntityKeeper", helper, "(L" + block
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
