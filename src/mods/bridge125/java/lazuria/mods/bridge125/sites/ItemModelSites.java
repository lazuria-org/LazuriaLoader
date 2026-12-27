package lazuria.mods.bridge125.sites;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lazuria.api.ClassTransform;
import lazuria.api.Mappings;
import lazuria.mods.bridge125.translate.Era125Members;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * Forge 1.2.5's item renderers on Beta's item drawing, as a {@code PATCH} registered only while
 * 1.2.5 mods are installed: a dropped item ({@code entity.ItemRenderer.render}), a menu slot's item
 * ({@code renderGuiItemWithEnchantmentGlint}) and a held item ({@code ItemInHandRenderer.render})
 * open with {@code if (ItemModels.<kind>(...)) return;}, so an item whose renderer takes that
 * drawing is drawn by it alone ({@code api/era/ItemModels}).
 */
public final class ItemModelSites implements ClassTransform {
    private static final String U = "net/minecraft/unmapped/";
    private static final String STACK = "L" + U + "C_88708284;";
    /** Runtime class to {method key, helper name, helper descriptor (intermediary), the locals it takes}. */
    private final Map<String, List<String[]>> sites = new HashMap<>();
    private final Mappings mappings;

    public ItemModelSites(Mappings mappings) {
        this.mappings = mappings;
        String items = U + "C_84615110";
        String renderer = "L" + items + ";";
        String entity = "(L" + U + "C_06774341;DDDFF)V";
        site(items, "m_23040289", entity, "ItemModels.entity", "(L" + U + "C_06774341;DDDF)Z", "A1 D2 D4 D6 F9");
        site(items, "m_23040289", entity, "Layers.entity", "(" + renderer + entity.substring(1, entity.length() - 1) + "Z",
                "A0 A1 D2 D4 D6 F8 F9");
        String gui = "(L" + U + "C_23014920;L" + U + "C_82920792;" + STACK + "II)V";
        site(items, "m_28591838", gui, "ItemModels.inventory", "(" + STACK + "II)Z", "A3 I4 I5");
        site(items, "m_28591838", gui, "Layers.inventory", "(" + renderer + gui.substring(1, gui.length() - 1) + "Z",
                "A0 A1 A2 A3 I4 I5");
        String hand = "(L" + U + "C_74425583;" + STACK + ")V";
        site(U + "C_35412243", "m_36303312", hand, "ItemModels.equipped", "(L" + U + "C_74425583;" + STACK + ")Z",
                "A1 A2");
        site(U + "C_35412243", "m_36303312", hand, "Layers.equipped", "(L" + U + "C_35412243;"
                + hand.substring(1, hand.length() - 1) + "Z", "A0 A1 A2");
    }

    private void site(String owner, String name, String desc, String helper, String helperDesc, String loads) {
        String type = mappings.mapClass("intermediary", owner);
        String key = mappings.mapMethod("intermediary", owner, name, desc) + mappings.mapDescriptor("intermediary", desc);
        sites.computeIfAbsent(type, t -> new ArrayList<>()).add(new String[] {key, helper,
            mappings.mapDescriptor("intermediary", helperDesc), loads});
    }

    /** The runtime names of the patched classes. */
    public Set<String> targets() {
        return sites.keySet();
    }

    @Override
    public byte[] transform(String name, byte[] bytes) {
        List<String[]> here = sites.get(name);
        if (here == null) {
            return bytes;
        }
        ClassReader reader = new ClassReader(bytes);
        int version = reader.readInt(4) & 0xFFFF;
        ClassWriter writer = new ClassWriter(0);
        reader.accept(new ClassVisitor(Opcodes.ASM9, writer) {
            @Override
            public MethodVisitor visitMethod(int access, String n, String d, String sig, String[] ex) {
                MethodVisitor next = super.visitMethod(access, n, d, sig, ex);
                for (String[] site : here) { // in order: the first site's guard runs first
                    if (site[0].equals(n + d)) {
                        next = guard(next, site[1], site[2], site[3], version);
                    }
                }
                return next;
            }
        }, 0);
        return writer.toByteArray();
    }

    /** Opens the method with {@code if (<helper>(loads)) return;}. */
    private static MethodVisitor guard(MethodVisitor next, String helper, String desc, String loads, int version) {
        return new MethodVisitor(Opcodes.ASM9, next) {
            @Override
            public void visitCode() {
                super.visitCode();
                Label beta = new Label();
                for (String load : loads.split(" ")) {
                    int local = Integer.parseInt(load.substring(1));
                    switch (load.charAt(0)) {
                        case 'A':
                            super.visitVarInsn(Opcodes.ALOAD, local);
                            break;
                        case 'D':
                            super.visitVarInsn(Opcodes.DLOAD, local);
                            break;
                        case 'F':
                            super.visitVarInsn(Opcodes.FLOAD, local);
                            break;
                        default:
                            super.visitVarInsn(Opcodes.ILOAD, local);
                    }
                }
                int dot = helper.indexOf('.');
                super.visitMethodInsn(Opcodes.INVOKESTATIC, Era125Members.HELPERS + helper.substring(0, dot),
                        helper.substring(dot + 1), desc, false);
                super.visitJumpInsn(Opcodes.IFEQ, beta);
                super.visitInsn(Opcodes.RETURN);
                super.visitLabel(beta);
                if (version >= Opcodes.V1_6) {
                    super.visitFrame(Opcodes.F_SAME, 0, null, 0, null);
                }
                super.visitInsn(Opcodes.NOP); // the method's own first frame, if any, follows
            }

            @Override
            public void visitMaxs(int stackSize, int locals) {
                super.visitMaxs(Math.max(stackSize, 10), locals);
            }
        };
    }
}
