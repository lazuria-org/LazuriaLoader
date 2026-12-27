package lazuria.mods.bridge125.sites;

import java.util.HashMap;
import java.util.Map;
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
 * Where Beta's light updates read a block's light ({@code Block.LIGHT[id]}), Forge 1.2.5's ask the
 * block's {@code getLightValue(world, x, y, z)}: a {@code PATCH} registered only while 1.2.5 mods
 * are installed sends each such read in {@code LightUpdate.run} and
 * {@code World.updateLightIfOtherThan} to {@code api/era/Lights.emission} with the world and the
 * place the method is at.
 */
public final class LightSites implements ClassTransform {
    private static final String U = "net/minecraft/unmapped/";
    private final String light;
    private final String world;
    /** Runtime class to {method name and descriptor, the locals of world, x, y and z}. */
    private final Map<String, Object[]> sites = new HashMap<>();

    public LightSites(Mappings mappings) {
        light = mappings.mapField("intermediary", U + "C_81592558", "f_31279291", "[I");
        world = mappings.mapClass("intermediary", U + "C_64041439");
        String run = "(L" + U + "C_64041439;)V";
        sites.put(mappings.mapClass("intermediary", U + "C_17594944"), new Object[] {
            mappings.mapMethod("intermediary", U + "C_17594944", "m_60654935", run)
                    + mappings.mapDescriptor("intermediary", run), new int[] {1, 10, 15, 11}});
        String update = "(L" + U + "C_92766678;IIII)V";
        sites.put(world, new Object[] {mappings.mapMethod("intermediary", U + "C_64041439", "m_38484538", update)
                + mappings.mapDescriptor("intermediary", update), new int[] {0, 2, 3, 4}});
    }

    /** The runtime names of the patched classes. */
    public Set<String> targets() {
        return sites.keySet();
    }

    @Override
    public byte[] transform(String name, byte[] bytes) {
        Object[] site = sites.get(name);
        if (site == null) {
            return bytes;
        }
        ClassWriter writer = new ClassWriter(0);
        new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9, writer) {
            @Override
            public MethodVisitor visitMethod(int access, String n, String d, String sig, String[] ex) {
                MethodVisitor next = super.visitMethod(access, n, d, sig, ex);
                return (n + d).equals(site[0]) ? reads(next, (int[]) site[1]) : next;
            }
        }, 0);
        return writer.toByteArray();
    }

    /** {@code Block.LIGHT[id]} becomes {@code Lights.emission(Block.LIGHT, id, world, x, y, z)}. */
    private MethodVisitor reads(MethodVisitor next, int[] locals) {
        return new MethodVisitor(Opcodes.ASM9, next) {
            private boolean table;

            @Override
            public void visitFieldInsn(int opcode, String owner, String field, String desc) {
                table = opcode == Opcodes.GETSTATIC && field.equals(light) && desc.equals("[I");
                super.visitFieldInsn(opcode, owner, field, desc);
            }

            @Override
            public void visitInsn(int opcode) {
                if (table && opcode == Opcodes.IALOAD) {
                    super.visitVarInsn(Opcodes.ALOAD, locals[0]);
                    for (int i = 1; i < locals.length; i++) {
                        super.visitVarInsn(Opcodes.ILOAD, locals[i]);
                    }
                    super.visitMethodInsn(Opcodes.INVOKESTATIC, Era125Members.HELPERS + "Lights", "emission",
                            "([IIL" + world + ";III)I", false);
                } else {
                    super.visitInsn(opcode);
                }
                table = false;
            }

            @Override
            public void visitMaxs(int stackSize, int maxLocals) {
                super.visitMaxs(stackSize + 4, maxLocals);
            }
        };
    }
}
