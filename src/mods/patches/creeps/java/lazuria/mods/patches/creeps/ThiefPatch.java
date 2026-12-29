package lazuria.mods.patches.creeps;

import lazuria.api.AdapterContext;
import lazuria.api.Mappings;
import lazuria.mods.patches.HostedMod;
import org.objectweb.asm.Label;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodNode;

/** A thief may have taken only part of a stack. The rest still belongs to the player. */
public final class ThiefPatch extends HostedMod implements Opcodes {
    private static final String SHA = "7dbbd628da562f49bb7370c696978ef9db37e9338e3b9661264462d2742075b6";
    private static final String KEY = "LazuriaStolen";
    private static final String STACK = "stolengood";
    private static final String AMOUNT = "stolenamount";

    @Override
    public String id() {
        return "mod-patch.thief-stack";
    }

    @Override
    public void configure(AdapterContext context) {
        inWorld(context, SHA, 1, node -> keep(node, context.mappings()), "CREEPSEntityThief");
    }

    static boolean keep(ClassNode node, Mappings names) {
        String stack = names.mapDescriptor("official", "Liz;");
        String tag = names.mapClass("official", "nu");
        String desc = "(L" + tag + ";)V";
        int changed = 0;
        for (MethodNode m : node.methods) {
            if (m.desc.equals(desc)) {
                boolean save = m.name.equals(names.mapMethod("official", "sn", "b", "(Lnu;)V"));
                if (save || m.name.equals(names.mapMethod("official", "sn", "a", "(Lnu;)V"))) {
                    MethodNode code = new MethodNode();
                    if (save) {
                        write(code, names, node.name, stack, tag);
                    } else {
                        read(code, names, node.name, stack, tag);
                    }
                    m.instructions.insert(code.instructions);
                    changed++;
                }
            }
            for (AbstractInsnNode i : m.instructions.toArray()) {
                if (!(i instanceof FieldInsnNode) || !node.name.equals(((FieldInsnNode) i).owner)) {
                    continue;
                }
                FieldInsnNode field = (FieldInsnNode) i;
                if (i.getOpcode() == GETFIELD && field.name.equals("tempDamage") && m.desc.endsWith(";)V")) {
                    // The damaged-tool branch already drops a copy with its metadata and tags intact.
                    field.name = AMOUNT;
                    changed++;
                }
                if (i.getOpcode() == PUTFIELD && field.name.equals("stolen") && m.desc.equals("()V")
                        && i.getPrevious().getOpcode() == ICONST_1) {
                    MethodNode code = new MethodNode();
                    code.visitVarInsn(ALOAD, 0);
                    code.visitVarInsn(ALOAD, 0);
                    code.visitFieldInsn(GETFIELD, node.name, STACK, stack);
                    call(code, names, "iz", "k", "()Liz;");
                    code.visitInsn(DUP);
                    code.visitVarInsn(ALOAD, 0);
                    code.visitFieldInsn(GETFIELD, node.name, AMOUNT, "I");
                    code.visitFieldInsn(PUTFIELD, names.mapClass("official", "iz"),
                            names.mapField("official", "iz", "a", "I"), "I");
                    code.visitFieldInsn(PUTFIELD, node.name, STACK, stack);
                    m.instructions.insert(i, code.instructions);
                    changed++;
                }
            }
        }
        return changed == 4;
    }

    private static void write(MethodNode m, Mappings names, String owner, String stack, String tag) {
        Label end = new Label();
        m.visitVarInsn(ALOAD, 0);
        m.visitFieldInsn(GETFIELD, owner, STACK, stack);
        m.visitJumpInsn(IFNULL, end);
        m.visitVarInsn(ALOAD, 1);
        m.visitLdcInsn(KEY);
        m.visitVarInsn(ALOAD, 0);
        m.visitFieldInsn(GETFIELD, owner, STACK, stack);
        make(m, tag);
        m.visitMethodInsn(INVOKESPECIAL, tag, "<init>", "()V", false);
        call(m, names, "iz", "a", "(Lnu;)Lnu;");
        call(m, names, "nu", "a", "(Ljava/lang/String;Lnu;)V");
        end(m, end);
    }

    private static void read(MethodNode m, Mappings names, String owner, String stack, String tag) {
        Label end = new Label();
        m.visitVarInsn(ALOAD, 1);
        m.visitLdcInsn(KEY);
        call(m, names, "nu", "b", "(Ljava/lang/String;)Z");
        m.visitJumpInsn(IFEQ, end);
        m.visitVarInsn(ALOAD, 0);
        String item = names.mapClass("official", "iz");
        make(m, item);
        m.visitVarInsn(ALOAD, 1);
        m.visitLdcInsn(KEY);
        call(m, names, "nu", "k", "(Ljava/lang/String;)Lnu;");
        m.visitMethodInsn(INVOKESPECIAL, item, "<init>", "(L" + tag + ";)V", false);
        m.visitFieldInsn(PUTFIELD, owner, STACK, stack);
        m.visitVarInsn(ALOAD, 0);
        m.visitVarInsn(ALOAD, 0);
        m.visitFieldInsn(GETFIELD, owner, STACK, stack);
        m.visitFieldInsn(GETFIELD, item, names.mapField("official", "iz", "a", "I"), "I");
        m.visitFieldInsn(PUTFIELD, owner, AMOUNT, "I");
        m.visitVarInsn(ALOAD, 0);
        m.visitInsn(ICONST_1);
        m.visitFieldInsn(PUTFIELD, owner, "stolen", "Z");
        end(m, end);
    }

    private static void make(MethodNode m, String type) {
        m.visitTypeInsn(NEW, type);
        m.visitInsn(DUP);
    }

    private static void end(MethodNode m, Label end) {
        m.visitLabel(end);
        m.visitFrame(F_SAME, 0, null, 0, null);
    }

    private static void call(MethodNode m, Mappings names, String type, String name, String desc) {
        m.visitMethodInsn(INVOKEVIRTUAL, names.mapClass("official", type), names.mapMethod("official", type, name, desc),
                names.mapDescriptor("official", desc), false);
    }
}
