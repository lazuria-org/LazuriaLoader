package lazuria.mods.bridge125.sites;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import lazuria.api.ClassTransform;
import lazuria.api.Mappings;
import lazuria.mods.bridge125.translate.Era125Members;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Forge 1.2.5's minecart and rail hooks in Beta's own minecart and rails, as a {@code PATCH} registered
 * only while 1.2.5 mods are installed ({@code api/era/CartEvents}, {@code Rails}):
 *
 * <ul>
 *   <li>{@code RailBlock.isRail} answers for any block of the rail class, as Forge's {@code isRailBlock};
 *   <li>the minecart's tests of its {@code type} in its tick, click, damage and push ask
 *       {@code CartEvents.kind}; its rail test asks {@code canUseRail}, the shape it reads asks the rail's
 *       {@code getBasicRailMetadata}, its speed limit, drag and air drag ask Forge's limits and
 *       {@code getDrag}, and the end of its on-rail move tells the rail ({@code onMinecartPass});
 *   <li>the end of its tick, a click on it, a push and its collision boxes go through the minecart
 *       handlers and the collision handler; a broken mod cart drops its Forge items;
 *   <li>a rail's update asks {@code isFlexibleRail}, {@code canMakeSlopes} and {@code getBasicRailMetadata}.
 * </ul>
 *
 * Beta's own carts on Beta's own rails get Beta's numbers back from each site.
 */
public final class CartSites implements ClassTransform {
    private static final String U = "net/minecraft/unmapped/";
    private static final String EVENTS = Era125Members.HELPERS + "CartEvents";
    private static final String RAILS = Era125Members.HELPERS + "Rails";
    private final Mappings m;
    private final String cart;
    private final String rail;
    private final String node;
    private final String world;
    private final String box;

    public CartSites(Mappings mappings) {
        m = mappings;
        cart = type("C_21479319");
        rail = type("C_02333628");
        node = type("C_92241048");
        world = type("C_64041439");
        box = type("C_82690114");
    }

    private String type(String intermediary) {
        return m.mapClass("intermediary", U + intermediary);
    }

    private String method(String owner, String name, String desc) {
        return m.mapMethod("intermediary", U + owner, name, desc) + m.mapDescriptor("intermediary", desc);
    }

    public Set<String> targets() {
        return new HashSet<>(Arrays.asList(cart, rail, node));
    }

    @Override
    public byte[] transform(String name, byte[] bytes) {
        ClassNode type = new ClassNode();
        new ClassReader(bytes).accept(type, 0);
        for (MethodNode method : type.methods) {
            String key = method.name + method.desc;
            if (type.name.equals(rail)) {
                railBlock(method, key);
            } else if (type.name.equals(node)) {
                railNode(method, key);
            } else {
                new CartMethods(this, method, key).patch();
            }
        }
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        type.accept(writer);
        return writer.toByteArray();
    }

    /** {@code isRail(id)} and {@code isRail(world, x, y, z)} answer through {@code Rails.isRail}. */
    private void railBlock(MethodNode method, String key) {
        boolean byId = key.equals(method("C_02333628", "m_95067508", "(I)Z"));
        boolean byPlace = key.equals(method("C_02333628", "m_61368748", "(L" + U + "C_64041439;III)Z"));
        if (!byId && !byPlace) {
            return;
        }
        InsnList head = new InsnList();
        if (byPlace) {
            head.add(new VarInsnNode(Opcodes.ALOAD, 0));
        }
        for (int i = byPlace ? 1 : 0; i < (byPlace ? 4 : 1); i++) {
            head.add(new VarInsnNode(Opcodes.ILOAD, i));
        }
        head.add(new MethodInsnNode(Opcodes.INVOKESTATIC, RAILS, "isRail", byPlace ? "(L" + world + ";III)Z" : "(I)Z",
                false));
        head.add(new InsnNode(Opcodes.IRETURN));
        method.instructions.insert(head);
    }

    /**
     * A rail's update: its own shape through {@code Rails.shape}, its straightness through
     * {@code isFlexibleRail}, and its slope tests through {@code canMakeSlopes}.
     */
    private void railNode(MethodNode method, String key) {
        boolean built = method.name.equals("<init>");
        boolean slopes = key.equals(method("C_92241048", "m_46571905", "(L" + U + "C_92241048;)V"))
                || key.equals(method("C_92241048", "m_30303792", "(ZZ)V"));
        String isRail = rail + "." + method("C_02333628", "m_61368748", "(L" + U + "C_64041439;III)Z");
        String metadata = world + "." + method("C_46108969", "m_06541281", "(III)I");
        for (AbstractInsnNode insn : method.instructions.toArray()) {
            if (!(insn instanceof MethodInsnNode)) {
                continue;
            }
            MethodInsnNode call = (MethodInsnNode) insn;
            String called = call.owner + "." + call.name + call.desc;
            if (built && called.equals(metadata)) {
                method.instructions.insertBefore(call, new InsnNode(Opcodes.ACONST_NULL));
                method.instructions.set(call, new MethodInsnNode(Opcodes.INVOKESTATIC, RAILS, "shape",
                        "(L" + world + ";IIIL" + cart + ";)I", false));
            } else if (built && call.getOpcode() == Opcodes.INVOKESTATIC && call.owner.equals(rail)
                    && call.desc.equals("(L" + rail + ";)Z")) {
                InsnList place = new InsnList();
                for (int i = 2; i <= 5; i++) {
                    place.add(new VarInsnNode(i == 2 ? Opcodes.ALOAD : Opcodes.ILOAD, i));
                }
                method.instructions.insertBefore(call, place);
                method.instructions.set(call, new MethodInsnNode(Opcodes.INVOKESTATIC, RAILS, "straight",
                        "(L" + rail + ";L" + world + ";III)Z", false));
            } else if (slopes && called.equals(isRail)) {
                method.instructions.insertBefore(call, own());
                method.instructions.set(call, new MethodInsnNode(Opcodes.INVOKESTATIC, RAILS, "slope",
                        "(L" + world + ";IIIIII)Z", false));
            }
        }
    }

    /** The node's own place, which {@code Rails.slope} takes after the place asked. */
    private InsnList own() {
        InsnList own = new InsnList();
        for (String coordinate : new String[] {"f_75647824", "f_93816939", "f_44568099"}) {
            own.add(new VarInsnNode(Opcodes.ALOAD, 0));
            own.add(new FieldInsnNode(Opcodes.GETFIELD, node, field(coordinate, "I"), "I"));
        }
        return own;
    }

    private String field(String name, String desc) {
        return m.mapField("intermediary", U + "C_92241048", name, desc);
    }

    // names CartMethods reads

    public String cart() {
        return cart;
    }

    String rail() {
        return rail;
    }

    String world() {
        return world;
    }

    String box() {
        return box;
    }

    String entityMethod(String name, String desc) {
        return method("C_42232651", name, desc);
    }

    String member(String owner, String name, String desc) {
        return method(owner, name, desc);
    }

    String typeField() {
        return m.mapField("intermediary", U + "C_21479319", "f_71042462", "I");
    }

    String runtime(String intermediary) {
        return type(intermediary);
    }

    static String events() {
        return EVENTS;
    }

    static String rails() {
        return RAILS;
    }
}
