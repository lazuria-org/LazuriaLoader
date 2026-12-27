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
 * Forge 1.2.5's entity data ({@code getEntityData()}) saved with Beta's entities, as a {@code PATCH}
 * registered only while 1.2.5 mods are installed: the end of {@code Entity.writeNbtWithoutId} and of
 * {@code readNbt} call {@code api/era/EntityData.written} and {@code read}; and Forge's riding test, whose
 * {@code isRiding()} answer {@code api/era/EntityData.sits} also asks the vehicle's {@code shouldRiderSit()}.
 */
public final class EntitySites implements ClassTransform {
    private static final String U = "net/minecraft/unmapped/";
    private static final String ENTITY = U + "C_42232651";
    private final String entity;
    private final String compound;
    private final String write;
    private final String read;
    private final String riding;

    public EntitySites(Mappings mappings) {
        entity = mappings.mapClass("intermediary", ENTITY);
        compound = mappings.mapClass("intermediary", U + "C_74087615");
        String desc = "(L" + U + "C_74087615;)V";
        write = mappings.mapMethod("intermediary", ENTITY, "m_41340873", desc) + mappings.mapDescriptor("intermediary",
                desc);
        read = mappings.mapMethod("intermediary", ENTITY, "m_74481061", desc) + mappings.mapDescriptor("intermediary",
                desc);
        riding = mappings.mapMethod("intermediary", ENTITY, "m_38054694", "()Z") + "()Z";
    }

    public Set<String> targets() {
        return Collections.singleton(entity);
    }

    @Override
    public byte[] transform(String name, byte[] bytes) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9, writer) {
            @Override
            public MethodVisitor visitMethod(int access, String n, String d, String sig, String[] ex) {
                MethodVisitor next = super.visitMethod(access, n, d, sig, ex);
                String key = n + d;
                String helper = key.equals(write) ? "written" : key.equals(read) ? "read" : null;
                if (key.equals(riding)) {
                    return new MethodVisitor(Opcodes.ASM9, next) {
                        @Override
                        public void visitInsn(int opcode) {
                            if (opcode == Opcodes.IRETURN) {
                                super.visitVarInsn(Opcodes.ALOAD, 0);
                                super.visitMethodInsn(Opcodes.INVOKESTATIC, Era125Members.HELPERS + "EntityData", "sits",
                                        "(ZL" + entity + ";)Z", false);
                            }
                            super.visitInsn(opcode);
                        }
                    };
                }
                return helper == null ? next : new MethodVisitor(Opcodes.ASM9, next) {
                    @Override
                    public void visitInsn(int opcode) {
                        if (opcode == Opcodes.RETURN) {
                            super.visitVarInsn(Opcodes.ALOAD, 0);
                            super.visitVarInsn(Opcodes.ALOAD, 1);
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, Era125Members.HELPERS + "EntityData", helper,
                                    "(L" + entity + ";L" + compound + ";)V", false);
                        }
                        super.visitInsn(opcode);
                    }
                };
            }
        }, 0);
        return writer.toByteArray();
    }
}
