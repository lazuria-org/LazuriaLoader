package lazuria.mods.patches.zeppelin;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Collections;
import java.util.List;
import lazuria.api.Adapter;
import lazuria.api.AdapterContext;
import lazuria.api.Archive;
import lazuria.api.Claim;
import lazuria.api.ClassTransform;
import lazuria.api.Environment;
import lazuria.api.Mappings;
import lazuria.api.Severity;
import lazuria.hooks.b173.Access;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * A guest sees a Zeppelin's ship. Each of its blocks is an entity that draws itself from the ship's small world, its grid,
 * and draws nothing without. The mod is made for single player, and hands the grid out as it makes the ship: a guest gets
 * each block from the host, without the grid, and saw the controller fly alone. A click on any other block threw. On a
 * guest a block without a grid now joins that of the controller with its ship's number.
 */
public final class GuestShipPatch implements Adapter {
    private static final String PART = "Zeppelin/BlockGridEntity";
    private static final String GRID = "LZeppelin/BlockGrid;";
    private static final String CONTROLLER = "Zeppelin.MasterCraftEntity";
    private static final String SELF = "lazuria/mods/patches/zeppelin/GuestShipPatch";

    @Override
    public String id() {
        return "mod-patch.guest-ship";
    }

    @Override
    public int priority() {
        return 900;
    }

    @Override
    public Claim classify(Archive archive, Environment environment) {
        return Claim.none();
    }

    @Override
    public void configure(AdapterContext context) {
        Mappings names = context.mappings();
        String type = names.mapClass("official", "fd");
        FieldInsnNode world = new FieldInsnNode(Opcodes.GETFIELD, PART, names.mapField("official", "sn", "aI", "Lfd;"),
                "L" + type + ";");
        FieldInsnNode guest = new FieldInsnNode(Opcodes.GETFIELD, type, names.mapField("official", "fd", "B", "Z"), "Z");
        FieldInsnNode entities = new FieldInsnNode(Opcodes.GETFIELD, type, names.mapField("official", "fd", "b",
                "Ljava/util/List;"), "Ljava/util/List;");
        context.transforms().register("guest-ship", ClassTransform.Phase.PATCH, 0, ClassTransform.Scope.MOD,
                Collections.singletonList(PART), (name, bytes) -> {
                    byte[] out = joining(bytes, world, guest, entities);
                    context.diagnostics().log(out == null ? Severity.WARNING : Severity.INFO, name + ": " + (out == null
                            ? "a ship's grid not found; left as it is" : "a guest's ship has its grid"));
                    return out;
                });
    }

    /** The class with {@code getGrid} looking for the ship's in a guest's world while it has none; null without it. */
    public static byte[] joining(byte[] bytes, FieldInsnNode world, FieldInsnNode guest, FieldInsnNode entities) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        for (MethodNode method : node.methods) {
            if (!method.name.equals("getGrid") || !method.desc.equals("()" + GRID)) {
                continue;
            }
            LabelNode has = new LabelNode();
            InsnList head = new InsnList();
            head.add(new VarInsnNode(Opcodes.ALOAD, 0));
            head.add(new FieldInsnNode(Opcodes.GETFIELD, node.name, "grid", GRID));
            head.add(new JumpInsnNode(Opcodes.IFNONNULL, has));
            head.add(new VarInsnNode(Opcodes.ALOAD, 0));
            head.add(world.clone(null));
            head.add(new JumpInsnNode(Opcodes.IFNULL, has));
            head.add(new VarInsnNode(Opcodes.ALOAD, 0));
            head.add(world.clone(null));
            head.add(guest.clone(null));
            head.add(new JumpInsnNode(Opcodes.IFEQ, has));
            head.add(new VarInsnNode(Opcodes.ALOAD, 0));
            head.add(new VarInsnNode(Opcodes.ALOAD, 0));
            head.add(world.clone(null));
            head.add(entities.clone(null));
            head.add(new MethodInsnNode(Opcodes.INVOKESTATIC, SELF, "join", "(Ljava/lang/Object;Ljava/util/List;)V", false));
            head.add(has);
            method.instructions.insert(head);
            method.maxStack = Math.max(method.maxStack, 2);
            ClassWriter writer = new ClassWriter(0); // its class files have no stack map frames
            node.accept(writer);
            return writer.toByteArray();
        }
        return null;
    }

    /** Gives the block the grid of its ship's controller, once both are in the world. */
    public static void join(Object part, List<?> entities) {
        if (part.getClass().getName().equals(CONTROLLER)) {
            return; // it makes its own
        }
        Object controller = null;
        boolean there = false;
        try {
            Object ship = part.getClass().getMethod("getCraftID").invoke(part);
            for (Object each : entities) {
                there |= each == part;
                if (each.getClass().getName().equals(CONTROLLER) && ship.equals(each.getClass().getMethod("getCraftID")
                        .invoke(each))) {
                    controller = each;
                }
            }
            Object grid = there && controller != null ? controller.getClass().getMethod("getGrid").invoke(controller) : null;
            if (grid == null) {
                return;
            }
            Field aboard = field(part.getClass(), "containedTileEntity");
            Object machine = aboard == null ? null : machine(part, aboard.getType());
            if (machine != null) {
                aboard.set(part, machine); // the grid is set on it too
            }
            for (Method method : grid.getClass().getMethods()) {
                if (method.getName().equals("addBlock")) {
                    method.invoke(grid, part);
                }
            }
            if (machine != null) {
                part.getClass().getMethod("setTile", aboard.getType()).invoke(part, machine); // its place in the grid
            }
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("Zeppelin's ship has no grid for " + part.getClass().getName(), error);
        }
    }

    /** A new block entity of the block's, for its picture alone: what the host's holds is not told. */
    private static Object machine(Object part, Class<?> kind) throws ReflectiveOperationException {
        Object[] blocks = (Object[]) Access.block_table(null);
        int id = part.getClass().getField("blockID").getInt(part);
        Object block = id > 0 && id < blocks.length ? blocks[id] : null;
        try {
            for (Class<?> c = block == null ? Object.class : block.getClass(); c != Object.class; c = c.getSuperclass()) {
                for (Method method : c.getDeclaredMethods()) {
                    Class<?>[] asks = method.getParameterTypes();
                    if (kind.isAssignableFrom(method.getReturnType()) && !Modifier.isStatic(method.getModifiers())
                            && !Modifier.isAbstract(method.getModifiers())
                            && (asks.length == 0 || asks.length == 1 && asks[0] == int.class)) {
                        method.setAccessible(true);
                        Object made = asks.length == 0 ? method.invoke(block)
                                : method.invoke(block, part.getClass().getField("blockMeta").getInt(part));
                        if (made != null) {
                            return made;
                        }
                    }
                }
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError none) {
            // a machine that cannot be made here is drawn as its block
        }
        return kind.getConstructor().newInstance();
    }

    private static Field field(Class<?> type, String name) {
        for (Class<?> c = type; c != null; c = c.getSuperclass()) {
            try {
                Field field = c.getDeclaredField(name);
                field.setAccessible(true);
                return field;
            } catch (NoSuchFieldException above) {
                // a parent may declare it
            }
        }
        return null;
    }
}
