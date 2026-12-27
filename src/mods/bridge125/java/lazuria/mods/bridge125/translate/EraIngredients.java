package lazuria.mods.bridge125.translate;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * Machines whose recipes take Beta's ingredients too ({@code api/BetaIngredients} does so for the crafting table): where
 * these methods read one of 1.2.5's own items, they read a Beta one. Only machines whose recipes use such an item up are
 * here: in a crusher or a smelter the item in its place would come out again as more of itself. In 1.2.5 names, before
 * the class is renamed.
 */
public final class EraIngredients extends ClassVisitor {
    private static final Set<String> METHODS = new HashSet<>(java.util.Arrays.asList(
            "forestry/factory/MachineCarpenter.initialize", "thaumcraft/Config.initInfusing"));
    private static final Map<String, String> SWAPS = new HashMap<>();
    /** Set by the adapter from {@code bridge125.beta-ingredients}. */
    public static boolean on = true;

    static {
        SWAPS.put("yr.bn", "n"); // an ender pearl: a diamond
        SWAPS.put("yr.bq", "p"); // a gold nugget: a gold ingot
        SWAPS.put("pb.bq", "M"); // a glass pane: glass
    }

    private String self;

    EraIngredients(ClassVisitor next) {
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
        return !on || !METHODS.contains(self + "." + name) ? next : new MethodVisitor(Opcodes.ASM9, next) {
            @Override
            public void visitFieldInsn(int opcode, String owner, String field, String type) {
                String beta = opcode == Opcodes.GETSTATIC ? SWAPS.get(owner + "." + field) : null;
                super.visitFieldInsn(opcode, owner, beta == null ? field : beta, type);
            }
        };
    }
}
