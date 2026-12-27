package lazuria.mods.bridge125.sites;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import lazuria.api.ClassTransform;
import lazuria.api.Mappings;
import lazuria.mods.bridge125.translate.Era125Members;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * Forge 1.2.5's texture files ({@code getTextureFile}, {@code ITextureProvider}) on Beta's renderers,
 * as a {@code PATCH}: where the held item, a dropped item or an inventory slot binds
 * {@code /terrain.png} or {@code /gui/items.png}, the name goes through {@code api/era/Textures},
 * which gives the block's or item's own file; a chunk tesselates each block through
 * {@code Textures.tesselate}, which draws a block with its own file under that texture.
 */
public final class TextureSites implements ClassTransform {
    private static final String U = "net/minecraft/unmapped/";
    private static final String HELPERS = Era125Members.HELPERS + "Textures";
    private final Mappings mappings;
    /** Runtime class name to {@code {intermediary class, method key, subject load}}. */
    private final Map<String, String[][]> sites = new HashMap<>();
    private final String blockRenderer;
    private final String tesselate;

    public TextureSites(Mappings mappings) {
        this.mappings = mappings;
        site("C_35412243", "m_36303312", "(L" + U + "C_74425583;L" + U + "C_88708284;)V", "stack 2");
        site("C_84615110", "m_23040289", "(L" + U + "C_06774341;DDDFF)V", "entity 1");
        site("C_84615110", "m_88764363", "(L" + U + "C_23014920;L" + U + "C_82920792;IIIII)V", "id 3");
        site("C_68333747", "m_09308913", "()V", "chunk");
        blockRenderer = mappings.mapClass("intermediary", U + "C_03670941");
        tesselate = mappings.mapMethod("intermediary", U + "C_03670941", "m_99270071", "(L" + U + "C_81592558;III)Z")
                + mappings.mapDescriptor("intermediary", "(L" + U + "C_81592558;III)Z");
    }

    private void site(String owner, String name, String desc, String subject) {
        String type = mappings.mapClass("intermediary", U + owner);
        String key = mappings.mapMethod("intermediary", U + owner, name, desc) + mappings.mapDescriptor("intermediary", desc);
        String[][] old = sites.getOrDefault(type, new String[0][]);
        String[][] all = Arrays.copyOf(old, old.length + 1);
        all[old.length] = new String[] {key, subject};
        sites.put(type, all);
    }

    /** The runtime names of the patched renderer classes. */
    public java.util.Set<String> targets() {
        return sites.keySet();
    }

    @Override
    public byte[] transform(String name, byte[] bytes) {
        String[][] here = sites.get(name);
        if (here == null) {
            return bytes;
        }
        String stack = "L" + mappings.mapClass("intermediary", U + "C_88708284") + ";";
        String entity = "L" + mappings.mapClass("intermediary", U + "C_06774341") + ";";
        String block = "L" + mappings.mapClass("intermediary", U + "C_81592558") + ";";
        ClassWriter writer = new ClassWriter(0);
        new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9, writer) {
            @Override
            public MethodVisitor visitMethod(int access, String n, String d, String sig, String[] ex) {
                MethodVisitor next = super.visitMethod(access, n, d, sig, ex);
                for (String[] site : here) {
                    if (site[0].equals(n + d)) {
                        return site[1].equals("chunk") ? chunk(next, block) : named(next, site[1], stack, entity);
                    }
                }
                return next;
            }
        }, 0);
        return writer.toByteArray();
    }

    /** After each texture name the method binds, the helper picks the subject's own file. */
    private static MethodVisitor named(MethodVisitor next, String subject, String stack, String entity) {
        String[] s = subject.split(" ");
        int local = Integer.parseInt(s[1]);
        return new MethodVisitor(Opcodes.ASM9, next) {
            @Override
            public void visitLdcInsn(Object value) {
                super.visitLdcInsn(value);
                if ("/terrain.png".equals(value) || "/gui/items.png".equals(value)) {
                    if (s[0].equals("id")) {
                        super.visitVarInsn(Opcodes.ILOAD, local);
                        super.visitMethodInsn(Opcodes.INVOKESTATIC, HELPERS, "file", "(Ljava/lang/String;I)Ljava/lang/String;",
                                false);
                    } else {
                        String type = s[0].equals("stack") ? stack : entity;
                        super.visitVarInsn(Opcodes.ALOAD, local);
                        super.visitMethodInsn(Opcodes.INVOKESTATIC, HELPERS, "file",
                                "(Ljava/lang/String;" + type + ")Ljava/lang/String;", false);
                    }
                }
            }

            @Override
            public void visitMaxs(int maxStack, int maxLocals) {
                super.visitMaxs(maxStack + 1, maxLocals);
            }
        };
    }

    /** The chunk's block tesselation call goes to the helper, which takes the renderer first. */
    private MethodVisitor chunk(MethodVisitor next, String block) {
        return new MethodVisitor(Opcodes.ASM9, next) {
            @Override
            public void visitMethodInsn(int opcode, String owner, String n, String d, boolean itf) {
                if (opcode == Opcodes.INVOKEVIRTUAL && owner.equals(blockRenderer) && (n + d).equals(tesselate)) {
                    super.visitMethodInsn(Opcodes.INVOKESTATIC, HELPERS, "tesselate",
                            "(L" + blockRenderer + ";" + block + "III)Z", false);
                } else {
                    super.visitMethodInsn(opcode, owner, n, d, itf);
                }
            }
        };
    }
}
