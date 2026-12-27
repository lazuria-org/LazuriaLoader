package lazuria.mods.bridge125.sites;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import lazuria.api.ClassTransform;
import lazuria.api.Mappings;
import lazuria.mods.bridge125.translate.Api125;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * The block class of a jar-mod's own Forge for Beta, where a 1.2.5 block is mined. That Forge gives the game's block
 * {@code blockStrength} and {@code canHarvestBlock}, which its interaction managers ask, single player's and a guest's
 * alike, and answers by its own table of tools: it never heard of a 1.2.5 mod's block, so a machine took several times
 * as long to mine beside such a pack. The three methods answer a 1.2.5 block by the bridge's table first
 * ({@code api/Digs}); a mod class's own override and each other block are as they were. A {@code PATCH},
 * registered only while 1.2.5 mods are installed; Beta's own block class has none of the methods.
 */
public final class JarModForge implements ClassTransform {
    private static final String U = "net/minecraft/unmapped/";
    private final String block;
    /** Each method's name and descriptor to the bridge's. */
    private final Map<String, String> asked = new HashMap<>();

    public JarModForge(Mappings mappings) {
        block = mappings.mapClass("intermediary", U + "C_81592558");
        String player = "L" + mappings.mapClass("intermediary", U + "C_40996800") + ";";
        String world = "L" + mappings.mapClass("intermediary", U + "C_64041439") + ";";
        asked.put("blockStrength(" + world + player + "III)F", "(L" + block + ";" + world + player + "III)F");
        asked.put("blockStrength(" + player + "I)F", "(L" + block + ";" + player + "I)F");
        asked.put("canHarvestBlock(" + player + "I)Z", "(L" + block + ";" + player + "I)I");
    }

    /** The runtime names of the patched classes. */
    public Set<String> targets() {
        return Collections.singleton(block);
    }

    @Override
    public byte[] transform(String name, byte[] bytes) {
        ClassReader reader = new ClassReader(bytes);
        int version = reader.readInt(4) & 0xFFFF;
        ClassWriter writer = new ClassWriter(0);
        reader.accept(new ClassVisitor(Opcodes.ASM9, writer) {
            @Override
            public MethodVisitor visitMethod(int access, String n, String d, String sig, String[] ex) {
                MethodVisitor next = super.visitMethod(access, n, d, sig, ex);
                return asked.containsKey(n + d) ? bridgeFirst(next, n, asked.get(n + d), version) : next;
            }
        }, 0);
        return writer.toByteArray();
    }

    /** Opens with {@code answer = Digs.jarMod...(this, arguments); if (answer >= 0) return answer;}. */
    private static MethodVisitor bridgeFirst(MethodVisitor next, String method, String desc, int version) {
        boolean strength = method.equals("blockStrength");
        return new MethodVisitor(Opcodes.ASM9, next) {
            @Override
            public void visitCode() {
                super.visitCode();
                super.visitVarInsn(Opcodes.ALOAD, 0);
                int local = 1;
                for (org.objectweb.asm.Type type : java.util.Arrays.asList(org.objectweb.asm.Type.getArgumentTypes(desc))
                        .subList(1, org.objectweb.asm.Type.getArgumentTypes(desc).length)) {
                    super.visitVarInsn(type.getOpcode(Opcodes.ILOAD), local++);
                }
                super.visitMethodInsn(Opcodes.INVOKESTATIC, Api125.ROOT + "Digs",
                        strength ? "jarModStrength" : "jarModHarvest", desc, false);
                super.visitInsn(Opcodes.DUP);
                Label own = new Label();
                if (strength) {
                    super.visitInsn(Opcodes.FCONST_0);
                    super.visitInsn(Opcodes.FCMPL);
                }
                super.visitJumpInsn(Opcodes.IFLT, own);
                super.visitInsn(strength ? Opcodes.FRETURN : Opcodes.IRETURN);
                super.visitLabel(own);
                if (version >= Opcodes.V1_6) {
                    super.visitFrame(Opcodes.F_SAME1, 0, null, 1, new Object[] {strength ? Opcodes.FLOAT
                            : Opcodes.INTEGER});
                }
                super.visitInsn(Opcodes.POP);
            }

            @Override
            public void visitMaxs(int stackSize, int locals) {
                super.visitMaxs(Math.max(stackSize, 6), locals);
            }
        };
    }
}
