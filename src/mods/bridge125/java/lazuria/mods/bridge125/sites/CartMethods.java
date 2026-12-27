package lazuria.mods.bridge125.sites;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.IincInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;
import org.objectweb.asm.tree.analysis.Analyzer;
import org.objectweb.asm.tree.analysis.AnalyzerException;
import org.objectweb.asm.tree.analysis.BasicInterpreter;
import org.objectweb.asm.tree.analysis.BasicValue;
import org.objectweb.asm.tree.analysis.Frame;

/**
 * The sites of one method of Beta's minecart ({@link CartSites}): which ones depend on the method, the
 * tick's locals (the rail's place in 1, 2 and 3) and its constants (the 0.4 speed limit, the 0.997 and
 * 0.96 rail drag, the 0.95 air drag).
 */
final class CartMethods {
    private static final String U = "net/minecraft/unmapped/";
    private final CartSites names;
    private final MethodNode method;
    private final String cart;
    private final int site;
    private final boolean tick;
    /** The save ({@code writeCustomNbt}), not the load. */
    private final boolean write;
    /** The {@code type} tests the tick read so far: Beta's drag first, its push along the rail second. */
    private int typeTests;

    CartMethods(CartSites names, MethodNode method, String key) {
        this.names = names;
        this.method = method;
        this.cart = names.cart();
        String entity = "L" + U + "C_42232651;";
        tick = key.equals(names.entityMethod("m_24884718", "()V"));
        write = key.equals(names.entityMethod("m_61937125", "(L" + U + "C_74087615;)V"));
        if (tick) {
            site = 0;
        } else if (key.equals(names.entityMethod("m_18370723", "(L" + U + "C_40996800;)Z"))) {
            site = 1;
        } else if (key.equals(names.entityMethod("m_40469716", "(" + entity + "I)Z"))) {
            site = 2;
        } else if (key.equals(names.entityMethod("m_43697435", "(" + entity + ")V"))) {
            site = 3;
        } else if (key.equals(names.entityMethod("m_61937125", "(L" + U + "C_74087615;)V"))
                || key.equals(names.entityMethod("m_30953923", "(L" + U + "C_74087615;)V"))) {
            site = 6;
        } else {
            site = key.equals(names.entityMethod("m_43890209", "(" + entity + ")L" + U + "C_82690114;")) ? 4
                    : key.equals(names.entityMethod("m_23077971", "()L" + U + "C_82690114;")) ? 5 : -1;
        }
    }

    private static MethodInsnNode events(String name, String desc) {
        return new MethodInsnNode(Opcodes.INVOKESTATIC, CartSites.events(), name, desc, false);
    }

    void patch() {
        String c = "L" + cart + ";";
        String box = "L" + names.box() + ";";
        if (site == 1 || site == 3) { // a click or a push: the handlers first
            InsnList head = new InsnList();
            LabelNode beta = new LabelNode();
            head.add(new VarInsnNode(Opcodes.ALOAD, 0));
            head.add(new VarInsnNode(Opcodes.ALOAD, 1));
            head.add(site == 1 ? events("interacted", "(" + c + "L" + names.runtime("C_40996800") + ";)Z")
                    : events("collided", "(" + c + "L" + names.runtime("C_42232651") + ";)Z"));
            head.add(new JumpInsnNode(Opcodes.IFEQ, beta));
            if (site == 1) {
                head.add(new InsnNode(Opcodes.ICONST_1));
                head.add(new InsnNode(Opcodes.IRETURN));
            } else {
                head.add(new InsnNode(Opcodes.RETURN));
            }
            head.add(beta);
            method.instructions.insert(head);
        }
        for (AbstractInsnNode insn : method.instructions.toArray()) {
            if (insn.getOpcode() == Opcodes.ARETURN && site >= 4) { // a collision box: the handler's once set
                InsnList box2 = new InsnList();
                box2.add(new VarInsnNode(Opcodes.ALOAD, 0));
                if (site == 4) {
                    box2.add(new VarInsnNode(Opcodes.ALOAD, 1));
                }
                box2.add(site == 4 ? events("box", "(" + box + c + "L" + names.runtime("C_42232651") + ";)" + box)
                        : events("bounds", "(" + box + c + ")" + box));
                method.instructions.insertBefore(insn, box2);
            } else if (insn.getOpcode() == Opcodes.RETURN && site == 6) { // a powered cart's items too (Forge)
                InsnList items = new InsnList();
                items.add(new VarInsnNode(Opcodes.ALOAD, 0));
                items.add(new VarInsnNode(Opcodes.ALOAD, 1));
                String size = names.member("C_43616774", "m_54518913", "()I");
                items.add(new LdcInsnNode(size.substring(0, size.indexOf('('))));
                items.add(new InsnNode(write ? Opcodes.ICONST_1 : Opcodes.ICONST_0));
                items.add(events("poweredItems", "(" + c + "L" + names.runtime("C_74087615") + ";Ljava/lang/String;Z)V"));
                method.instructions.insertBefore(insn, items);
            } else if (insn instanceof FieldInsnNode && site >= 0 && site != 4 && site != 5) {
                kind((FieldInsnNode) insn);
            } else if (insn instanceof MethodInsnNode) {
                call((MethodInsnNode) insn, c, box);
            } else if (tick && insn instanceof LdcInsnNode) {
                constant((LdcInsnNode) insn, c);
            }
        }
        if (tick) {
            ends(c);
        }
    }

    /** A test of {@code type} in the tick, click, damage, push or save: {@code CartEvents.kind} at that site. */
    private void kind(FieldInsnNode field) {
        if (field.getOpcode() != Opcodes.GETFIELD || !field.owner.equals(cart) || !field.name.equals(names.typeField())
                || site == 6 && field.getNext() instanceof MethodInsnNode) { // the save writes the field itself
            return;
        }
        InsnList asked = new InsnList();
        if (site == 6) { // a save or load: Forge's inventory size, by the runtime name of Beta's getSize
            String size = names.member("C_43616774", "m_54518913", "()I");
            asked.add(new LdcInsnNode(size.substring(0, size.indexOf('('))));
            asked.add(events("saved", "(L" + cart + ";Ljava/lang/String;)I"));
        } else { // the tick's second test is CartEvents.PUSH_FORCES (7)
            asked.add(new LdcInsnNode(tick && typeTests++ == 1 ? 7 : site));
            asked.add(events("kind", "(L" + cart + ";I)I"));
        }
        method.instructions.insert(field, asked);
        method.instructions.remove(field);
    }

    private void call(MethodInsnNode call, String c, String box) {
        String called = call.owner + "." + call.name + call.desc;
        String world = names.world();
        if (called.equals(names.rail() + "." + names.member("C_02333628", "m_95067508", "(I)Z"))) {
            method.instructions.insertBefore(call, new VarInsnNode(Opcodes.ALOAD, 0));
            method.instructions.set(call, events("onRail", "(I" + c + ")Z"));
        } else if (called.equals(world + "." + names.member("C_46108969", "m_06541281", "(III)I"))) {
            method.instructions.insertBefore(call, new VarInsnNode(Opcodes.ALOAD, 0));
            method.instructions.set(call, new MethodInsnNode(Opcodes.INVOKESTATIC, CartSites.rails(), "shape",
                    "(L" + world + ";III" + c + ")I", false));
        } else if (called.equals(names.rail() + "." + names.member("C_02333628", "m_40230249", "()Z"))) {
            method.instructions.set(call, new MethodInsnNode(Opcodes.INVOKESTATIC, CartSites.rails(), "masks",
                    "(L" + names.rail() + ";)Z", false));
        } else if (site == 6 && !write && called.equals(names.runtime("C_74087615") + "."
                + names.member("C_74087615", "m_03599456", "(Ljava/lang/String;)S"))) { // the load's fuel
            method.instructions.set(call, events("shortOrInt", "(L" + names.runtime("C_74087615")
                    + ";Ljava/lang/String;)S"));
        } else if (site == 2 && call.owner.equals(cart)
                && (call.name + call.desc).equals(names.entityMethod("m_19760872", "(IIF)L" + U + "C_06774341;"))) {
            method.instructions.set(call, events("dropped", "(" + c + "IIF)L" + names.runtime("C_06774341") + ";"));
        } else if (tick && called.equals(names.box() + "." + names.member("C_82690114", "m_76425512",
                "(DDD)L" + U + "C_82690114;"))) {
            InsnList near = new InsnList();
            near.add(new VarInsnNode(Opcodes.ALOAD, 0));
            near.add(events("near", "(" + box + c + ")" + box));
            method.instructions.insert(call, near);
        }
    }

    /** The tick's speed limit and drags. */
    private void constant(LdcInsnNode ldc, String c) {
        Object value = ldc.cst;
        if (value.equals(0.4)) {
            InsnList limit = new InsnList();
            limit.add(new VarInsnNode(Opcodes.ALOAD, 0));
            limit.add(events("maxSpeed", "(" + c + ")D"));
            method.instructions.insert(ldc, limit);
            method.instructions.remove(ldc);
        } else if (value.equals(0.996999979019165) || value.equals(0.9599999785423279)
                || value.equals(0.949999988079071)) {
            InsnList drag = new InsnList();
            drag.add(new VarInsnNode(Opcodes.ALOAD, 0));
            drag.add(events(value.equals(0.949999988079071) ? "airDrag" : "drag", "(D" + c + ")D"));
            method.instructions.insert(ldc, drag);
        }
    }

    /**
     * The end of the on-rail move tells the rail it was passed (before the jump over the off-rail
     * move), and the tick's last return tells the handlers, both with the rail's place in locals 1 to 3.
     */
    private void ends(String c) {
        AbstractInsnNode last = null;
        for (AbstractInsnNode insn : method.instructions.toArray()) {
            if (insn.getOpcode() == Opcodes.RETURN) {
                last = insn;
            }
            if (insn instanceof MethodInsnNode && ((MethodInsnNode) insn).name.equals("onRail")
                    && insn.getNext() instanceof JumpInsnNode) {
                AbstractInsnNode end = ((JumpInsnNode) insn.getNext()).label.getPrevious();
                while (end != null && end.getOpcode() < 0) {
                    end = end.getPrevious();
                }
                if (end != null && end.getOpcode() == Opcodes.GOTO) {
                    method.instructions.insertBefore(end, place(c, "passed", 1));
                }
            }
        }
        if (last != null) {
            method.instructions.insertBefore(last, place(c, "updated", placeKept(last) ? 1 : copyPlace()));
        }
    }

    /** Whether the rail's place is in locals 1 to 3 on each path into {@code at}, as in Beta's own tick. */
    private boolean placeKept(AbstractInsnNode at) {
        method.maxStack += 8; // the sites added above; the writer computes the real size
        try {
            Frame<BasicValue> frame = new Analyzer<>(new BasicInterpreter()).analyze(cart, method)[
                    method.instructions.indexOf(at)];
            for (int local = 1; local <= 3; local++) {
                if (frame == null || frame.getLocal(local) != BasicValue.INT_VALUE) {
                    return false;
                }
            }
            return true;
        } catch (AnalyzerException e) {
            return false;
        }
    }

    /**
     * A jar-mod's tick whose paths meet at the last return with other values in locals 1 to 3 (a classic pack's
     * cart fix jumps there from its interpolating branch, which keeps doubles in them): three new locals
     * start as {@code CartEvents.UNSET}, which {@code updated} skips, and copy each int locals 1 to 3 take.
     * Mixin computes the class's frames after the patch.
     */
    private int copyPlace() {
        int base = method.maxLocals;
        method.maxLocals += 3;
        for (AbstractInsnNode insn : method.instructions.toArray()) {
            int local = insn.getOpcode() == Opcodes.ISTORE ? ((VarInsnNode) insn).var
                    : insn instanceof IincInsnNode ? ((IincInsnNode) insn).var : 0;
            if (local >= 1 && local <= 3) {
                InsnList copy = new InsnList();
                copy.add(new VarInsnNode(Opcodes.ILOAD, local));
                copy.add(new VarInsnNode(Opcodes.ISTORE, base + local - 1));
                method.instructions.insert(insn, copy);
            }
        }
        InsnList head = new InsnList();
        for (int local = 0; local < 3; local++) {
            head.add(new LdcInsnNode(Integer.MIN_VALUE));
            head.add(new VarInsnNode(Opcodes.ISTORE, base + local));
        }
        method.instructions.insert(head);
        return base;
    }

    private static InsnList place(String c, String helper, int first) {
        InsnList place = new InsnList();
        place.add(new VarInsnNode(Opcodes.ALOAD, 0));
        for (int local = first; local < first + 3; local++) {
            place.add(new VarInsnNode(Opcodes.ILOAD, local));
        }
        place.add(events(helper, "(" + c + "III)V"));
        return place;
    }
}
