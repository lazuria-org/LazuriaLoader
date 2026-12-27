package lazuria.mods.bridge125.translate;

import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * Rewrites, in 1.2.5 names and before the class is renamed, each reference to a member the bridge
 * redirects ({@link Era125Members}) into a static call of its helper, receiver first. The reference
 * check has already proven the helper exists.
 */
final class Redirects extends ClassVisitor {
    /** 1.2.5's network client world, {@code WorldClient}. */
    private static final String NETWORK_WORLD = "je";
    /** Forge 1.2.5's {@code ITextureProvider}, which its {@code Block} and {@code Item} implement. */
    private static final String TEXTURE_PROVIDER = "forge/ITextureProvider";
    private final Era125Names names;

    Redirects(Era125Names names, ClassVisitor next) {
        super(Opcodes.ASM9, next);
        this.names = names;
    }

    private String self;
    private String parent;
    private int version;

    @Override
    public void visit(int version, int access, String name, String signature, String superName, String[] interfaces) {
        this.self = name;
        this.parent = superName;
        this.version = version;
        super.visit(version, access, name, signature, Era125Members.PART.equals(superName) ? Era125Members.PIECE
                : superName, interfaces);
    }

    @Override
    public MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] exceptions) {
        boolean guard = name.equals(Era125Members.TICK) && desc.equals("()V") && (access & Opcodes.ACC_STATIC) == 0
                && Era125Members.descends(names, self, Era125Members.TILE_ENTITY, 0)
                && Era125Members.answersCanUpdate(names, self, 0);
        boolean builds = name.equals("<init>") && parent != null && !names.inArchive(parent)
                && Era125Members.descends(names, self, Era125Members.MOB, 0);
        return new MethodVisitor(Opcodes.ASM9, super.visitMethod(access, name, desc, signature, exceptions)) {
            /** Whether a constructor call was shaped ({@link Ctors}), which may take two more stack slots. */
            private boolean shaped;
            /** A mob's constructor whose game parent's constructor call is still ahead ({@code Mobs.startHealth}). */
            private boolean mob = builds;

            @Override
            public void visitMaxs(int maxStack, int maxLocals) {
                // the tick guard loads the tile entity: one slot even over an empty updateEntity()
                super.visitMaxs(Math.max((shaped ? maxStack + 2 : maxStack) + (builds ? 1 : 0), guard ? 1 : 0),
                        maxLocals);
            }

            /** Forge's tick rule: {@code updateEntity()} does nothing while {@code canUpdate()} is false. */
            @Override
            public void visitCode() {
                super.visitCode();
                if (guard) {
                    org.objectweb.asm.Label ticks = new org.objectweb.asm.Label();
                    super.visitVarInsn(Opcodes.ALOAD, 0);
                    super.visitMethodInsn(Opcodes.INVOKEVIRTUAL, self, "canUpdate", "()Z", false);
                    super.visitJumpInsn(Opcodes.IFNE, ticks);
                    super.visitInsn(Opcodes.RETURN);
                    super.visitLabel(ticks);
                    if ((version & 0xFFFF) >= Opcodes.V1_6) {
                        super.visitFrame(Opcodes.F_SAME, 0, null, 0, null);
                    }
                    super.visitInsn(Opcodes.NOP);
                }
            }

            /**
             * A 1.2.5 model part is built as the bridge's ({@link Era125Members#PIECE}); a test of 1.2.5's
             * network client world ({@code WorldClient}) asks {@code Worlds.networkCopy}.
             */
            /** Objects {@code new} made whose constructor is still to run, by type: theirs leaves a copy on the stack. */
            private final java.util.Map<String, Integer> fresh = new java.util.HashMap<>();

            @Override
            public void visitTypeInsn(int opcode, String type) {
                if (opcode == Opcodes.NEW) {
                    fresh.merge(type, 1, Integer::sum);
                }
                if ((opcode == Opcodes.INSTANCEOF || opcode == Opcodes.CHECKCAST) && type.equals(TEXTURE_PROVIDER)) {
                    // Forge's blocks and items are texture providers, Beta's are not: a cast lets them through
                    super.visitMethodInsn(Opcodes.INVOKESTATIC, Era125Members.HELPERS + "Textures", opcode
                            == Opcodes.INSTANCEOF ? "isProvider" : "asProvider", opcode == Opcodes.INSTANCEOF
                            ? "(Ljava/lang/Object;)Z" : "(Ljava/lang/Object;)Ljava/lang/Object;", false);
                    return;
                }
                if (opcode == Opcodes.INSTANCEOF && type.equals(NETWORK_WORLD)) {
                    super.visitMethodInsn(Opcodes.INVOKESTATIC, Era125Members.HELPERS + "Worlds", "networkCopy",
                            "(Ljava/lang/Object;)Z", false);
                    return;
                }
                super.visitTypeInsn(opcode, opcode == Opcodes.NEW && type.equals(Era125Members.PART)
                        ? Era125Members.PIECE : type);
            }

            @Override
            public void visitMethodInsn(int opcode, String owner, String member, String methodDesc, boolean itf) {
                String[] helper = name(opcode, owner, member, methodDesc);
                if (member.equals("<init>") && owner.equals(Era125Members.PART)) {
                    super.visitMethodInsn(opcode, Era125Members.PIECE, member, methodDesc, itf);
                } else if (member.equals("<init>") && Ctors.shaped(owner, methodDesc)) {
                    shaped = true;
                    boolean made = fresh.getOrDefault(owner, 0) > 0; // else a constructor's super(...) call
                    fresh.computeIfPresent(owner, (type, count) -> count - 1);
                    super.visitMethodInsn(opcode, owner, member, Ctors.emit(mv, owner, methodDesc), itf);
                    Ctors.after(mv, owner, methodDesc, made);
                } else if (Fml.GET_METHOD.equals(owner + "." + member + methodDesc)) { // Forge's added methods
                    super.visitMethodInsn(Opcodes.INVOKESTATIC, Api125.ROOT + "era/ForgeMethods", member,
                            "(Ljava/lang/Class;" + methodDesc.substring(1), false);
                } else if (Fml.CODE_SOURCE.equals(owner + "." + member + methodDesc)) { // the installed archive
                    super.visitMethodInsn(Opcodes.INVOKESTATIC, Api125.ROOT + "era/CodeSources", member,
                            "(Ljava/lang/Class;" + methodDesc.substring(1), false);
                } else if (Fml.JDK_REFLECTION.contains(owner + "." + member + methodDesc)) { // by the 1.2.5 table
                    super.visitMethodInsn(Opcodes.INVOKESTATIC, Api125.ROOT + "fml/common/PrivateFields", member,
                            "(Ljava/lang/Class;" + methodDesc.substring(1), false);
                } else if (helper == null) {
                    super.visitMethodInsn(opcode, owner, member, methodDesc, itf);
                } else {
                    String desc = Era125Members.helperDesc(names, helper[2], methodDesc, opcode);
                    super.visitMethodInsn(Opcodes.INVOKESTATIC, helper[0], helper[1], desc, false);
                    castBack(desc, methodDesc);
                }
                if (mob && opcode == Opcodes.INVOKESPECIAL && member.equals("<init>")
                        && (owner.equals(parent) || owner.equals(self))) {
                    if (owner.equals(parent)) { // the game parent built it: 1.2.5's EntityLiving starts its health
                        super.visitVarInsn(Opcodes.ALOAD, 0);
                        super.visitMethodInsn(Opcodes.INVOKESTATIC, Era125Members.HELPERS + "Mobs", "startHealth",
                                "(L" + Era125Members.MOB + ";)V", false);
                    }
                    mob = false;
                }
            }

            /** A translated class the helper returns as its Beta parent is cast back to itself. */
            private void castBack(String helperDesc, String desc) {
                String back = org.objectweb.asm.Type.getReturnType(desc.startsWith("(") ? desc : "()" + desc)
                        .getDescriptor();
                if (!org.objectweb.asm.Type.getReturnType(helperDesc).getDescriptor().equals(back)) {
                    super.visitTypeInsn(Opcodes.CHECKCAST, org.objectweb.asm.Type.getType(back).getInternalName());
                }
            }

            @Override
            public void visitFieldInsn(int opcode, String owner, String member, String fieldDesc) {
                String[] helper = name(opcode, owner, member, fieldDesc);
                if (helper == null) {
                    super.visitFieldInsn(opcode, owner, member, fieldDesc);
                } else {
                    // a constant holder returns the 1.2.5 class it builds, not a Beta parent
                    String desc = helper[0].startsWith(Content125.PREFIX) ? "()" + fieldDesc
                            : Era125Members.helperDesc(names, helper[2], fieldDesc, opcode);
                    super.visitMethodInsn(Opcodes.INVOKESTATIC, helper[0], helper[1], desc, false);
                    if (opcode == Opcodes.GETFIELD || opcode == Opcodes.GETSTATIC) {
                        castBack(desc, fieldDesc);
                    }
                }
            }
        };
    }

    /** The helper of a reference to a game member Beta lacks, or {@code null}. */
    private String[] name(int opcode, String owner, String member, String desc) {
        if (member.startsWith("<") || owner.startsWith("[")) {
            return null;
        }
        String[] helper = Era125Members.redirect(names, opcode, owner, member, desc);
        String holder = helper == null && opcode == Opcodes.GETSTATIC ? names.holder(owner, member, desc) : null;
        return holder == null ? helper : new String[] {holder, "get", null};
    }
}
