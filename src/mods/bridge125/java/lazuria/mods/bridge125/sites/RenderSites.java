package lazuria.mods.bridge125.sites;

import java.util.Set;
import lazuria.api.ClassTransform;
import lazuria.api.Mappings;
import lazuria.mods.bridge125.translate.Api125;
import lazuria.mods.bridge125.translate.Era125Members;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * Where Forge 1.2.5's patched drawing asks its render pass and highlight handlers, Beta's asks the
 * bridge: a {@code PATCH} registered only while 1.2.5 mods are installed sends {@code RenderChunk}'s
 * read of a block's render layer to {@code api/era/Passes.layer} with the pass being compiled (and
 * ends the pass where compiling returns; a jar-mod's Forge for Beta asks its own interface whether a block
 * draws in the pass, and {@code Passes.draws} answers for a 1.2.5 block), and {@code GameRenderer}'s drawing of the mining progress
 * and outline of the block looked at to {@code api/era/ForgeEvents}. {@code EntityRenderDispatcher}
 * records the entity it starts drawing ({@code api/era/EntityModels}), which a 1.2.5 model's
 * {@code render(entity, ...)} takes. The end of {@code GameRenderer.render(partial)} ticks the mods' per-frame
 * hooks ({@code api/Callbacks.frame}).
 */
public final class RenderSites implements ClassTransform {
    private static final String U = "net/minecraft/unmapped/";
    /** Forge for Beta's hook class, whose {@code canRenderInPass(block, pass)} its {@code RenderChunk} asks. */
    private static final String FORGE = "forge/ForgeHooksClient";
    /** The local of {@code RenderChunk.compile}'s pass. */
    private static final int PASS = 11;
    private final String chunk;
    private final String compile;
    private final String block;
    private final String layer;
    private final String game;
    private final String worldRenderer;
    private final String progress;
    private final String outline;
    private final String highlightDesc;
    private final String dispatcher;
    private final String dispatch;
    private final String dispatchDesc;
    private final String frame;

    public RenderSites(Mappings mappings) {
        chunk = mappings.mapClass("intermediary", U + "C_68333747");
        compile = mappings.mapMethod("intermediary", U + "C_68333747", "m_09308913", "()V");
        block = mappings.mapClass("intermediary", U + "C_81592558");
        layer = mappings.mapMethod("intermediary", U + "C_81592558", "m_52943252", "()I");
        game = mappings.mapClass("intermediary", U + "C_03140863");
        frame = mappings.mapMethod("intermediary", U + "C_03140863", "m_08357947", "(F)V");
        worldRenderer = mappings.mapClass("intermediary", U + "C_24384787");
        String draw = "(L" + U + "C_40996800;L" + U + "C_24654288;IL" + U + "C_88708284;F)V";
        progress = mappings.mapMethod("intermediary", U + "C_24384787", "m_55621942", draw);
        outline = mappings.mapMethod("intermediary", U + "C_24384787", "m_89199588", draw);
        highlightDesc = mappings.mapDescriptor("intermediary", draw);
        dispatcher = mappings.mapClass("intermediary", U + "C_32232284");
        String entity = "(L" + U + "C_42232651;DDDFF)V";
        dispatch = mappings.mapMethod("intermediary", U + "C_32232284", "m_81887182", entity);
        dispatchDesc = mappings.mapDescriptor("intermediary", entity);
    }

    /** The runtime names of the patched classes. */
    public Set<String> targets() {
        return new java.util.HashSet<>(java.util.Arrays.asList(chunk, game, dispatcher));
    }

    @Override
    public byte[] transform(String name, byte[] bytes) {
        boolean compiling = name.equals(chunk);
        if (name.equals(dispatcher)) {
            return entities(bytes);
        }
        if (!compiling && !name.equals(game)) {
            return bytes;
        }
        boolean forge = compiling && asksForge(bytes);
        ClassWriter writer = new ClassWriter(0);
        new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9, writer) {
            @Override
            public MethodVisitor visitMethod(int access, String n, String d, String sig, String[] ex) {
                MethodVisitor next = super.visitMethod(access, n, d, sig, ex);
                if (compiling) {
                    return n.equals(compile) && d.equals("()V") ? passes(next, forge) : next;
                }
                return n.equals(frame) && d.equals("(F)V") ? frames(highlights(next)) : highlights(next);
            }
        }, 0);
        return writer.toByteArray();
    }

    /** {@code render(entity, x, y, z, yaw, partial)} first records the entity ({@code EntityModels.drawing}). */
    private byte[] entities(byte[] bytes) {
        ClassWriter writer = new ClassWriter(0);
        new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9, writer) {
            @Override
            public MethodVisitor visitMethod(int access, String n, String d, String sig, String[] ex) {
                MethodVisitor next = super.visitMethod(access, n, d, sig, ex);
                return !n.equals(dispatch) || !d.equals(dispatchDesc) ? next : new MethodVisitor(Opcodes.ASM9, next) {
                    @Override
                    public void visitCode() {
                        super.visitCode();
                        super.visitVarInsn(Opcodes.ALOAD, 1);
                        super.visitMethodInsn(Opcodes.INVOKESTATIC, Era125Members.HELPERS + "EntityModels", "drawing",
                                "(" + org.objectweb.asm.Type.getArgumentTypes(dispatchDesc)[0].getDescriptor() + ")V",
                                false);
                    }
                };
            }
        }, 0);
        return writer.toByteArray();
    }

    /** A frame's start and end tick the mods' per-frame hooks ({@code api/Callbacks.frameStart} and {@code frame}). */
    private static MethodVisitor frames(MethodVisitor next) {
        return new MethodVisitor(Opcodes.ASM9, next) {
            @Override
            public void visitCode() {
                super.visitCode();
                super.visitVarInsn(Opcodes.FLOAD, 1);
                super.visitMethodInsn(Opcodes.INVOKESTATIC, Api125.ROOT + "Callbacks", "frameStart", "(F)V", false);
            }

            @Override
            public void visitInsn(int opcode) {
                if (opcode == Opcodes.RETURN) {
                    super.visitVarInsn(Opcodes.FLOAD, 1);
                    super.visitMethodInsn(Opcodes.INVOKESTATIC, Api125.ROOT + "Callbacks", "frame", "(F)V", false);
                }
                super.visitInsn(opcode);
            }
        };
    }

    /** Whether the chunk's compiling is Forge for Beta's, which asks its hook for each block and pass. */
    private static boolean asksForge(byte[] bytes) {
        boolean[] asks = new boolean[1];
        new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public MethodVisitor visitMethod(int access, String n, String d, String sig, String[] ex) {
                return new MethodVisitor(Opcodes.ASM9) {
                    @Override
                    public void visitMethodInsn(int opcode, String owner, String call, String desc, boolean itf) {
                        asks[0] |= owner.equals(FORGE) && call.equals("canRenderInPass");
                    }
                };
            }
        }, ClassReader.SKIP_DEBUG);
        return asks[0];
    }

    /**
     * {@code block.getRenderLayer()} becomes {@code Passes.layer(block, pass)}, Forge for Beta's answer whether the
     * block draws in the pass goes through {@code Passes.draws}; returns end the pass.
     */
    private MethodVisitor passes(MethodVisitor next, boolean forge) {
        return new MethodVisitor(Opcodes.ASM9, next) {
            @Override
            public void visitMethodInsn(int opcode, String owner, String n, String d, boolean itf) {
                if (opcode == Opcodes.INVOKEVIRTUAL && owner.equals(block) && n.equals(layer) && d.equals("()I")) {
                    super.visitVarInsn(Opcodes.ILOAD, PASS);
                    super.visitMethodInsn(Opcodes.INVOKESTATIC, Era125Members.HELPERS + "Passes",
                            forge ? "ownLayer" : "layer", "(L" + block + ";I)I", false);
                } else if (owner.equals(FORGE) && n.equals("canRenderInPass") && d.equals("(L" + block + ";I)Z")) {
                    super.visitInsn(Opcodes.DUP2);
                    super.visitMethodInsn(opcode, owner, n, d, itf);
                    super.visitMethodInsn(Opcodes.INVOKESTATIC, Era125Members.HELPERS + "Passes", "draws",
                            "(L" + block + ";IZ)Z", false);
                } else {
                    super.visitMethodInsn(opcode, owner, n, d, itf);
                }
            }

            @Override
            public void visitInsn(int opcode) {
                if (opcode == Opcodes.RETURN) {
                    super.visitMethodInsn(Opcodes.INVOKESTATIC, Era125Members.HELPERS + "Passes", "end", "()V", false);
                }
                super.visitInsn(opcode);
            }

            @Override
            public void visitMaxs(int stackSize, int maxLocals) {
                super.visitMaxs(stackSize + 2, maxLocals);
            }
        };
    }

    /** The mining progress and outline calls go to {@code ForgeEvents}, receiver first. */
    private MethodVisitor highlights(MethodVisitor next) {
        return new MethodVisitor(Opcodes.ASM9, next) {
            @Override
            public void visitMethodInsn(int opcode, String owner, String n, String d, boolean itf) {
                boolean site = opcode == Opcodes.INVOKEVIRTUAL && owner.equals(worldRenderer) && d.equals(highlightDesc);
                if (site && (n.equals(progress) || n.equals(outline))) {
                    super.visitMethodInsn(Opcodes.INVOKESTATIC, Era125Members.HELPERS + "ForgeEvents",
                            n.equals(progress) ? "miningProgress" : "outline", "(L" + owner + ";" + d.substring(1), false);
                } else {
                    super.visitMethodInsn(opcode, owner, n, d, itf);
                }
            }
        };
    }
}
