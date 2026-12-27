package lazuria.mods.bridge125.sites;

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
 * A block entity whose block is gone has no renderer, as a {@code PATCH} of the client's dispatcher. A chunk keeps drawing
 * its block entities until it is built anew, a frame or more after a block was broken; a mod's renderer that asks its
 * block there (Equivalent Exchange's pedestal) found none, and the game stopped.
 */
public final class GoneEntitySite implements ClassTransform {
    private static final String U = "net/minecraft/unmapped/";
    private final String dispatcher;
    private final String entity;
    private final String renderer;
    private final String find;

    public GoneEntitySite(Mappings m) {
        String desc = "(L" + U + "C_40735137;)L" + U + "C_62577213;";
        dispatcher = m.mapClass("intermediary", U + "C_73390696");
        entity = m.mapClass("intermediary", U + "C_40735137");
        renderer = m.mapClass("intermediary", U + "C_62577213");
        find = m.mapMethod("intermediary", U + "C_73390696", "m_35890212", desc) + m.mapDescriptor("intermediary", desc);
    }

    public Set<String> targets() {
        return Collections.singleton(dispatcher);
    }

    @Override
    public byte[] transform(String name, byte[] bytes) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9, writer) {
            @Override
            public MethodVisitor visitMethod(int access, String n, String d, String sig, String[] ex) {
                MethodVisitor next = super.visitMethod(access, n, d, sig, ex);
                return !(n + d).equals(find) ? next : new MethodVisitor(Opcodes.ASM9, next) {
                    @Override
                    public void visitInsn(int opcode) {
                        if (opcode == Opcodes.ARETURN) {
                            super.visitVarInsn(Opcodes.ALOAD, 1);
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, Era125Members.HELPERS + "RenderFields", "unlessGone",
                                    "(L" + renderer + ";L" + entity + ";)L" + renderer + ";", false);
                        }
                        super.visitInsn(opcode);
                    }
                };
            }
        }, 0);
        return writer.toByteArray();
    }
}
