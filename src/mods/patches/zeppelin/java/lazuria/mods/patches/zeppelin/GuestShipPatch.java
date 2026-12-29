package lazuria.mods.patches.zeppelin;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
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
import org.objectweb.asm.Label;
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
 * A guest sees a Zeppelin's ship, and stands on it. Each of its blocks is an entity that draws itself from the ship's small world, its grid,
 * and draws nothing without. The mod is made for single player, and hands the grid out as it makes the ship: a guest gets
 * each block from the host, without the grid, and saw the controller fly alone. A click on any other block threw. On a
 * guest a block without a grid now joins that of the controller with its ship's number. From then on it
 * has its place by the controller alone, as in single player: what the host says of each block's own came before the
 * ship moved, and set the deck into the feet of who stood on it.
 */
public final class GuestShipPatch implements Adapter {
    private static final String PART = "Zeppelin/BlockGridEntity";
    private static final String BLOCK = "Zeppelin/CraftEntity";
    private static final String GRID = "LZeppelin/BlockGrid;";
    private static final String CONTROLLER = "Zeppelin.MasterCraftEntity";
    private static final String SELF = "lazuria/mods/patches/zeppelin/GuestShipPatch";
    /** On a guest, the grid each controller's blocks were last gathered in. */
    private static final Map<Object, java.lang.ref.WeakReference<Object>> GRIDS =
            Collections.synchronizedMap(new WeakHashMap<>());
    /** On a guest, each block's wait for its ship's controller. */
    private static final Map<Object, Wait> WAITING = Collections.synchronizedMap(new WeakHashMap<>());

    /** The ticks one block has been without its ship; -1 once it is in its place. The game takes one sent again for the same. */
    private static final class Wait {
        final java.lang.ref.WeakReference<Object> part;
        int ticks;

        Wait(Object part, int ticks) {
            this.part = new java.lang.ref.WeakReference<>(part);
            this.ticks = ticks;
        }
    }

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
        String tick = names.mapMethod("official", "sn", "w_", "()V");
        context.transforms().register("guest-ship", ClassTransform.Phase.PATCH, 0, ClassTransform.Scope.MOD,
                Arrays.asList(PART, BLOCK), (name, bytes) -> {
                    byte[] out = name.endsWith("CraftEntity") ? ticking(bytes, tick, world, guest,
                            names.mapMethod("official", "sn", "c", "(DDDFF)V"), names.mapMethod("official", "sn", "a", "(DDDFFI)V"))
                            : joining(bytes, world, guest, entities);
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

    /**
     * The class with each block's tick, on a guest, looking for its ship, and with {@code put} and {@code told}, the
     * host's places for it, doing nothing once it has one; null without that tick.
     */
    public static byte[] ticking(byte[] bytes, String tick, FieldInsnNode world, FieldInsnNode guest, String put, String told) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        for (MethodNode method : node.methods) {
            if (method.name.equals(tick) && method.desc.equals("()V")) {
                LabelNode own = new LabelNode();
                InsnList head = new InsnList();
                head.add(new VarInsnNode(Opcodes.ALOAD, 0));
                head.add(world.clone(null));
                head.add(guest.clone(null));
                head.add(new JumpInsnNode(Opcodes.IFEQ, own));
                head.add(new VarInsnNode(Opcodes.ALOAD, 0));
                head.add(new MethodInsnNode(Opcodes.INVOKESTATIC, SELF, "findItsShip", "(Ljava/lang/Object;)V", false));
                head.add(own);
                method.instructions.insert(head);
                method.maxStack = Math.max(method.maxStack, 1);
                node.methods.add(unless(node.superName, put, "(DDDFF)V", false));
                node.methods.add(unless(node.superName, told, "(DDDFFI)V", true));
                ClassWriter writer = new ClassWriter(0); // its class files have no stack map frames
                node.accept(writer);
                return writer.toByteArray();
            }
        }
        return null;
    }

    private static MethodNode unless(String parent, String name, String desc, boolean ticks) {
        MethodNode method = new MethodNode(Opcodes.ACC_PUBLIC, name, desc, null, null);
        Label done = new Label();
        method.visitVarInsn(Opcodes.ALOAD, 0);
        method.visitMethodInsn(Opcodes.INVOKESTATIC, SELF, "hasItsShip", "(Ljava/lang/Object;)Z", false);
        method.visitJumpInsn(Opcodes.IFNE, done);
        method.visitVarInsn(Opcodes.ALOAD, 0);
        method.visitVarInsn(Opcodes.DLOAD, 1);
        method.visitVarInsn(Opcodes.DLOAD, 3);
        method.visitVarInsn(Opcodes.DLOAD, 5);
        method.visitVarInsn(Opcodes.FLOAD, 7);
        method.visitVarInsn(Opcodes.FLOAD, 8);
        if (ticks) {
            method.visitVarInsn(Opcodes.ILOAD, 9);
        }
        method.visitMethodInsn(Opcodes.INVOKESPECIAL, parent, name, desc, false);
        method.visitLabel(done);
        method.visitInsn(Opcodes.RETURN);
        method.visitMaxs(10, 10);
        return method;
    }

    /** Whether the block has its place by its ship, on a guest. */
    public static boolean hasItsShip(Object part) {
        Wait wait = WAITING.get(part);
        return wait != null && wait.part.get() == part && wait.ticks < 0;
    }

    /** Puts a guest's block where its ship has it, once the ship's controller is there: asked every tenth tick. */
    public static void findItsShip(Object part) {
        Wait wait = WAITING.get(part);
        if (wait == null || wait.part.get() != part) {
            wait = new Wait(part, 0);
            WAITING.put(part, wait);
        } else if (wait.ticks < 0) {
            return;
        }
        try {
            if (wait.ticks++ % 10 == 0 && part.getClass().getMethod("getGrid").invoke(part) != null) {
                part.getClass().getMethod("updatePositionBasedOnParent").invoke(part);
                wait.ticks = -1;
            }
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("Zeppelin's ship", error);
        }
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
            if (there && controller != null) {
                attach(part, controller.getClass().getMethod("getGrid").invoke(controller));
            }
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("Zeppelin's ship has no grid for " + part.getClass().getName(), error);
        }
    }

    /**
     * On a guest, gives a ship's grid the ship's blocks of the world that are in another: a controller the host sends
     * again comes with a grid of its own, and blocks left in the first one stood still as the ship moved.
     */
    static void gather(Object controller, List<?> entities) throws ReflectiveOperationException {
        Object grid = controller.getClass().getMethod("getGrid").invoke(controller);
        java.lang.ref.WeakReference<Object> known = GRIDS.get(controller);
        if (grid == null || known != null && known.get() == grid) {
            return;
        }
        GRIDS.put(controller, new java.lang.ref.WeakReference<>(grid));
        Object ship = controller.getClass().getMethod("getCraftID").invoke(controller);
        for (Object each : new ArrayList<Object>(entities)) {
            if (each.getClass().getName().equals(BLOCK.replace('/', '.'))
                    && ship.equals(each.getClass().getMethod("getCraftID").invoke(each))) {
                attach(each, grid);
                WAITING.put(each, new Wait(each, -1));
            }
        }
    }

    private static void attach(Object part, Object grid) {
        if (grid == null) {
            return;
        }
        try {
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
