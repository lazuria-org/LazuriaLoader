package lazuria.mods.bridge125.sites;

import java.util.Arrays;
import java.util.HashSet;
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
 * Where 1.2.5's menus call their own {@code retrySlotClick} and their screens their own {@code handleMouseClick},
 * Beta's call {@code api/era/Menus}, as a {@code PATCH} registered only while 1.2.5 mods are installed:
 * {@code InventoryMenu.onClickSlot}'s shift-click going round again goes through {@code Menus.retry}, and
 * {@code InventoryMenuScreen.mouseClicked}'s click on a slot through {@code Menus.screenClick}, with the slot. A menu
 * screen that goes tells its menu through {@code Menus.closed}.
 */
public final class MenuSites implements ClassTransform {
    private static final String U = "net/minecraft/unmapped/";
    /** The local of {@code InventoryMenuScreen.mouseClicked}'s slot under the mouse. */
    private static final int SLOT = 4;
    private final String menu;
    private final String screen;
    private final String click;
    private final String clickDesc;
    private final String mouse;
    private final String send;
    private final String sendDesc;
    private final String gone;
    private final String close;
    private final String closeDesc;
    private final String manager;
    private final String player;
    private final String stack;
    private final String slot;

    public MenuSites(Mappings m) {
        menu = m.mapClass("intermediary", U + "C_46053237");
        screen = m.mapClass("intermediary", U + "C_87711245");
        manager = m.mapClass("intermediary", U + "C_34267874");
        player = m.mapClass("intermediary", U + "C_40996800");
        stack = m.mapClass("intermediary", U + "C_88708284");
        slot = m.mapClass("intermediary", U + "C_12356698");
        String clickIntermediary = "(IIZL" + U + "C_40996800;)L" + U + "C_88708284;";
        click = m.mapMethod("intermediary", U + "C_46053237", "m_52631380", clickIntermediary);
        clickDesc = m.mapDescriptor("intermediary", clickIntermediary);
        mouse = m.mapMethod("intermediary", U + "C_85740840", "m_23755539", "(III)V") + "(III)V";
        String sendIntermediary = "(IIIZL" + U + "C_40996800;)L" + U + "C_88708284;";
        send = m.mapMethod("intermediary", U + "C_34267874", "m_01117962", sendIntermediary);
        sendDesc = m.mapDescriptor("intermediary", sendIntermediary);
        gone = m.mapMethod("intermediary", U + "C_85740840", "m_47002234", "()V") + "()V";
        String closeIntermediary = "(IL" + U + "C_40996800;)V";
        close = m.mapMethod("intermediary", U + "C_34267874", "m_98843393", closeIntermediary);
        closeDesc = m.mapDescriptor("intermediary", closeIntermediary);
    }

    public Set<String> targets() {
        return new HashSet<>(Arrays.asList(menu, screen));
    }

    @Override
    public byte[] transform(String name, byte[] bytes) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9, writer) {
            @Override
            public MethodVisitor visitMethod(int access, String n, String d, String sig, String[] ex) {
                MethodVisitor next = super.visitMethod(access, n, d, sig, ex);
                if (name.equals(menu) && n.equals(click) && d.equals(clickDesc)) {
                    return around(next, click, clickDesc, "retry", "(L" + menu + ";IIZL" + player + ";)L" + stack + ";",
                            new int[0]);
                } else if (name.equals(screen) && (n + d).equals(mouse)) {
                    return around(next, send, sendDesc, "screenClick", "(L" + manager + ";IIIZL" + player + ";L" + screen
                            + ";L" + slot + ";)L" + stack + ";", new int[] {0, SLOT});
                } else if (name.equals(screen) && (n + d).equals(gone)) {
                    return around(next, close, closeDesc, "closed", "(L" + manager + ";IL" + player + ";L" + screen + ";)V",
                            new int[] {0});
                }
                return next;
            }
        }, 0);
        return writer.toByteArray();
    }

    /** The call of {@code member desc} becomes {@code Menus.helper}, which also takes the locals {@code more}. */
    private MethodVisitor around(MethodVisitor next, String member, String desc, String helper, String helperDesc,
            int[] more) {
        return new MethodVisitor(Opcodes.ASM9, next) {
            @Override
            public void visitMethodInsn(int opcode, String owner, String n, String d, boolean itf) {
                if (opcode != Opcodes.INVOKEVIRTUAL || !n.equals(member) || !d.equals(desc)) {
                    super.visitMethodInsn(opcode, owner, n, d, itf);
                    return;
                }
                for (int local : more) {
                    super.visitVarInsn(Opcodes.ALOAD, local);
                }
                super.visitMethodInsn(Opcodes.INVOKESTATIC, Era125Members.HELPERS + "Menus", helper, helperDesc, false);
            }
        };
    }
}
