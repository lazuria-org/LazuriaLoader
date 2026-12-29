package lazuria.mods.patches.hmi;

import java.util.Arrays;
import lazuria.api.Adapter;
import lazuria.api.AdapterContext;
import lazuria.api.Archive;
import lazuria.api.Claim;
import lazuria.api.ClassTransform;
import lazuria.api.Environment;
import lazuria.api.Mappings;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * How Many Items tells the kinds of an item apart, names them and finds them by Beta's translated name, and an item of
 * a 1.2.5 mod may name each of its stacks itself ({@code getItemDisplayName}), all under one key: Thaumcraft's
 * nitor was in no list, for quicksilver has its key, and its vis conduit stood there as "tcbappfragile". Beside such
 * mods its list, its tooltip and its search ask the item, and the list holds each kind the mods' own lists have
 * ({@link Era125Kinds}). Without the 1.2.5 bridge it goes on as before.
 */
public final class HmiNamesPatch implements Adapter {
    private static final String STACK = "net/minecraft/unmapped/C_88708284";
    private static final String LANGUAGE = "net/minecraft/unmapped/C_16154270";
    private static final String KINDS = "lazuria/mods/patches/hmi/Era125Kinds";

    @Override
    public String id() {
        return "mod-patch.hmi-names";
    }

    @Override
    public int priority() {
        return 901;
    }

    @Override
    public Claim classify(Archive archive, Environment environment) {
        return Claim.none();
    }

    @Override
    public void configure(AdapterContext context) {
        Mappings m = context.mappings();
        context.transforms().register("hmi-names", ClassTransform.Phase.PATCH, 1, ClassTransform.Scope.MOD,
                Arrays.asList("hmi/Utils", "hmi/GuiOverlay", "hmi/tabs/Tab"),
                (name, bytes) -> patch(bytes, m));
    }

    /** The class asking {@link Era125Kinds} for a stack's name, and for the kinds its list lacks. */
    public static byte[] patch(byte[] bytes, Mappings m) {
        String stack = m.mapClass("intermediary", STACK);
        String key = m.mapMethod("intermediary", STACK, "m_27822537", "()Ljava/lang/String;");
        String language = m.mapClass("intermediary", LANGUAGE);
        String translate = m.mapMethod("intermediary", LANGUAGE, "m_36441695", "(Ljava/lang/String;)Ljava/lang/String;");
        ClassReader reader = new ClassReader(bytes);
        ClassWriter writer = new ClassWriter(reader, 0);
        reader.accept(new ClassVisitor(Opcodes.ASM9, writer) {
            @Override
            public MethodVisitor visitMethod(int access, String n, String d, String sig, String[] ex) {
                boolean list = n.equals("itemList");
                return new MethodVisitor(Opcodes.ASM9, super.visitMethod(access, n, d, sig, ex)) {
                    @Override
                    public void visitMethodInsn(int opcode, String owner, String name, String desc, boolean itf) {
                        if (owner.equals(stack) && name.equals(key) && desc.equals("()Ljava/lang/String;")) {
                            super.visitInsn(Opcodes.DUP); // the key alone goes on to be translated
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, KINDS, "noted", "(Ljava/lang/Object;)V", false);
                        }
                        super.visitMethodInsn(opcode, owner, name, desc, itf);
                        if (owner.equals(language) && name.equals(translate)
                                && desc.equals("(Ljava/lang/String;)Ljava/lang/String;")) {
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, KINDS, "named", "(Ljava/lang/String;)Ljava/lang/String;", false);
                        }
                    }

                    @Override
                    public void visitInsn(int opcode) {
                        if (list && opcode == Opcodes.ARETURN) {
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, KINDS, "listed",
                                    "(Ljava/util/ArrayList;)Ljava/util/ArrayList;", false);
                        }
                        super.visitInsn(opcode);
                    }

                    @Override
                    public void visitMaxs(int stack, int locals) {
                        super.visitMaxs(stack + 1, locals);
                    }
                };
            }
        }, 0);
        return writer.toByteArray();
    }
}
