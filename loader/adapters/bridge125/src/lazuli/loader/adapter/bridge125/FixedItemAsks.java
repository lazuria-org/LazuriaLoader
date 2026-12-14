package lazuli.loader.adapter.bridge125;

import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * Rule {@code ids.era125-fixed} (loader/docs/RESOLVER.md, "Ids"): with several ecosystems, a 1.2.5 item class's
 * constructor that hands its number to a game item's one-number constructor (1.2.5's {@code Item(int)}) first
 * asks the bridge's {@code FixedIds.fixedItem(asked, class)}, which gives a fixed ask another ecosystem's item holds the
 * number the plan gives it. Rewritten in 1.2.5 names, before the class is renamed.
 */
final class FixedItemAsks extends ClassVisitor {
    private static final String ITEM = "yr";
    private static final String FIXED = Api125.ROOT + "FixedIds";
    private final Era125Names names;
    private String self;

    FixedItemAsks(Era125Names names, ClassVisitor next) {
        super(Opcodes.ASM9, next);
        this.names = names;
    }

    @Override
    public void visit(int version, int access, String name, String signature, String superName, String[] interfaces) {
        self = name;
        super.visit(version, access, name, signature, superName, interfaces);
    }

    @Override
    public MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] exceptions) {
        MethodVisitor out = super.visitMethod(access, name, desc, signature, exceptions);
        if (!name.equals("<init>")) {
            return out;
        }
        return new MethodVisitor(Opcodes.ASM9, out) {
            private boolean asked;

            @Override
            public void visitMethodInsn(int opcode, String owner, String n, String d, boolean itf) {
                if (opcode == Opcodes.INVOKESPECIAL && n.equals("<init>") && d.equals("(I)V")
                        && !names.inArchive(owner) && Era125Members.descends(names, owner, ITEM, 0)) {
                    super.visitLdcInsn(self);
                    super.visitMethodInsn(Opcodes.INVOKESTATIC, FIXED, "fixedItem", "(ILjava/lang/String;)I", false);
                    asked = true;
                }
                super.visitMethodInsn(opcode, owner, n, d, itf);
            }

            @Override
            public void visitMaxs(int maxStack, int maxLocals) {
                super.visitMaxs(asked ? maxStack + 1 : maxStack, maxLocals);
            }
        };
    }
}
