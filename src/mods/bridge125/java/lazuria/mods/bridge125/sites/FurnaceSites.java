package lazuria.mods.bridge125.sites;

import java.util.Arrays;
import java.util.Collections;
import java.util.Set;
import lazuria.api.ClassTransform;
import lazuria.api.Mappings;
import lazuria.mods.bridge125.translate.Era125Members;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * Where Forge 1.2.5's furnace asks the smelting result of the stack it cooks ({@code getSmeltingResult},
 * which knows Forge's recipes by metadata), Beta's asks the bridge: a {@code PATCH} registered only while
 * 1.2.5 mods are installed sends {@code FurnaceBlockEntity}'s reads of the result by item id to
 * {@code api/era/Smelting.cooking} with the furnace, whose input stack's metadata picks a Forge recipe
 * first. And Forge's furnace is an {@code ISidedInventory}: its fuel from below, what it smelts from above, what it
 * made at its sides. Mods' tubes and pipes ask it so; where Beta's was none, a RedPower transposer at the side of a
 * furnace took its coal away before it burned.
 */
public final class FurnaceSites implements ClassTransform {
    private static final String U = "net/minecraft/unmapped/";
    private static final String SIDED = "lazuria/mods/bridge125/api/forge/ISidedInventory";
    private static final String START = "getStartInventorySide";
    private final String furnace;
    private final String manager;
    private final String result;
    private final String stack;

    public FurnaceSites(Mappings mappings) {
        furnace = mappings.mapClass("intermediary", U + "C_53504297");
        manager = mappings.mapClass("intermediary", U + "C_13858042");
        stack = mappings.mapClass("intermediary", U + "C_88708284");
        result = mappings.mapMethod("intermediary", U + "C_13858042", "m_22042144", "(I)L" + U + "C_88708284;");
    }

    /** The runtime names of the patched classes. */
    public Set<String> targets() {
        return Collections.singleton(furnace);
    }

    @Override
    public byte[] transform(String name, byte[] bytes) {
        if (!name.equals(furnace)) {
            return bytes;
        }
        ClassWriter writer = new ClassWriter(0);
        new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9, writer) {
            private boolean sided; // a jar-mod's Forge for Beta gives its furnace the same two answers

            @Override
            public void visit(int version, int access, String n, String sig, String parent, String[] interfaces) {
                String[] more = Arrays.copyOf(interfaces, interfaces.length + 1);
                more[interfaces.length] = SIDED;
                super.visit(version, access, n, null, parent, more);
            }

            @Override
            public void visitEnd() {
                if (!sided) {
                    sides(cv);
                }
                super.visitEnd();
            }

            @Override
            public MethodVisitor visitMethod(int access, String n, String d, String sig, String[] ex) {
                sided |= n.equals(START) && d.equals("(I)I");
                return (access & Opcodes.ACC_STATIC) != 0 ? super.visitMethod(access, n, d, sig, ex)
                        : results(super.visitMethod(access, n, d, sig, ex));
            }
        }, 0);
        return writer.toByteArray();
    }

    /** Forge's {@code getStartInventorySide(side)}: 1 below, 0 above, else 2; and {@code getSizeInventorySide}: 1. */
    private static void sides(ClassVisitor furnace) {
        MethodVisitor start = furnace.visitMethod(Opcodes.ACC_PUBLIC, START, "(I)I", null, null);
        start.visitCode();
        start.visitVarInsn(Opcodes.ILOAD, 1);
        start.visitMethodInsn(Opcodes.INVOKESTATIC, Era125Members.HELPERS + "Smelting", "slotAt", "(I)I", false);
        start.visitInsn(Opcodes.IRETURN);
        start.visitMaxs(1, 2);
        start.visitEnd();
        MethodVisitor size = furnace.visitMethod(Opcodes.ACC_PUBLIC, "getSizeInventorySide", "(I)I", null, null);
        size.visitCode();
        size.visitInsn(Opcodes.ICONST_1);
        size.visitInsn(Opcodes.IRETURN);
        size.visitMaxs(1, 2);
        size.visitEnd();
    }

    /** {@code manager.getResult(id)} becomes {@code Smelting.cooking(manager, id, this)}. */
    private MethodVisitor results(MethodVisitor next) {
        return new MethodVisitor(Opcodes.ASM9, next) {
            @Override
            public void visitMethodInsn(int opcode, String owner, String n, String d, boolean itf) {
                if (opcode == Opcodes.INVOKEVIRTUAL && owner.equals(manager) && n.equals(result)
                        && d.equals("(I)L" + stack + ";")) {
                    super.visitVarInsn(Opcodes.ALOAD, 0);
                    super.visitMethodInsn(Opcodes.INVOKESTATIC, Era125Members.HELPERS + "Smelting", "cooking",
                            "(L" + manager + ";IL" + furnace + ";)L" + stack + ";", false);
                } else {
                    super.visitMethodInsn(opcode, owner, n, d, itf);
                }
            }

            @Override
            public void visitMaxs(int stackSize, int maxLocals) {
                super.visitMaxs(stackSize + 1, maxLocals);
            }
        };
    }
}
