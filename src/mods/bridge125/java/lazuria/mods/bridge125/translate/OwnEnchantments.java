package lazuria.mods.bridge125.translate;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * With 1.2.5's own content kept out, a mod's table puts no enchantment of 1.2.5's on an item, only the mods' own. The
 * methods that go through all enchantments to offer some see the mods' alone ({@code api/BetaEnchantments}); one looked up
 * by its number is still found, so an item that has one keeps it. A table that sells three levels before it looks what
 * there is sells none for an item nothing can come to. In 1.2.5 names, before the class is renamed.
 */
public final class OwnEnchantments extends ClassVisitor {
    private static final String HELPER = "lazuria/mods/bridge125/api/BetaEnchantments";
    private static final String LIST = "[Ljt;";
    /** Those that offer; Industrial Craft's reader of numbers is none. */
    private static final Set<String> OFFERS = new HashSet<>(Arrays.asList("TCEnchantmentHelper.mapEnchantmentData",
            "TCEnchantmentHelper.mapEnchantmentDataAdvanced"));
    /** A method that asks for levels, what it asks and where it keeps the item. */
    private static final String SELLS = "thaumcraft/machine/TileEnchanter.onCraftMatrixChanged";
    private static final String LEVEL = "calcItemStackEnchantability";
    private static final int ITEM = 2;

    private String self;

    public OwnEnchantments(ClassVisitor next) {
        super(Opcodes.ASM9, next);
    }

    @Override
    public void visit(int version, int access, String name, String signature, String superName, String[] interfaces) {
        self = name.startsWith(Namespace125.PREFIX) ? name.substring(Namespace125.PREFIX.length()) : name;
        super.visit(version, access, name, signature, superName, interfaces);
    }

    @Override
    public MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] exceptions) {
        MethodVisitor next = super.visitMethod(access, name, desc, signature, exceptions);
        boolean offers = OFFERS.contains(self + "." + name);
        boolean sells = SELLS.equals(self + "." + name);
        if (!BetaStandIns.on || !offers && !sells) {
            return next;
        }
        return new MethodVisitor(Opcodes.ASM9, next) {
            @Override
            public void visitFieldInsn(int opcode, String owner, String field, String type) {
                super.visitFieldInsn(opcode, owner, field, type);
                if (offers && opcode == Opcodes.GETSTATIC && type.equals(LIST)) {
                    super.visitMethodInsn(Opcodes.INVOKESTATIC, HELPER, "own", "([Ljava/lang/Object;)[Ljava/lang/Object;", false);
                    super.visitTypeInsn(Opcodes.CHECKCAST, LIST);
                }
            }

            @Override
            public void visitMethodInsn(int opcode, String owner, String called, String type, boolean itf) {
                super.visitMethodInsn(opcode, owner, called, type, itf);
                if (sells && called.equals(LEVEL)) {
                    super.visitVarInsn(Opcodes.ALOAD, ITEM);
                    super.visitMethodInsn(Opcodes.INVOKESTATIC, HELPER, "level", "(ILjava/lang/Object;)I", false);
                }
            }
        };
    }
}
