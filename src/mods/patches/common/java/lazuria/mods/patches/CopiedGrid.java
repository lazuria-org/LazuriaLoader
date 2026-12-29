package lazuria.mods.patches;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import lazuria.api.Mappings;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * A crafting menu that copies its machine's stacks into a grid of its own and writes them back as it closes. With two
 * open, both took the same stack, and who closed last undid the other's work. Its grid now holds what the machine does
 * before each click, each look at what changed and its closing, and the machine what the grid does after each click. A
 * guest's client has an older copy of the machine: its menu keeps to what the host tells of each place.
 */
public final class CopiedGrid implements Opcodes {
    private static final String SELF = "lazuria/mods/patches/CopiedGrid";
    private static final String STEP = "(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;I)V";
    private static volatile String changed;
    private static volatile String get;
    private static volatile String set;
    private static volatile String world;
    private static volatile String remote;
    /** The menu whose click runs: it may tell what changed before the machine has it. */
    private static volatile Object clicked;

    private CopiedGrid() {
    }

    /**
     * The runtime names of a menu's {@code onContentsChanged}, of an inventory's {@code getItem} and {@code setItem}, of a
     * block entity's world and of whether that is a network's.
     */
    public static void names(String contentsChanged, String getItem, String setItem, String ofWorld, String isRemote) {
        world = ofWorld;
        remote = isRemote;
        changed = contentsChanged;
        get = getItem;
        set = setItem;
    }

    /**
     * The menu working on its machine's stacks from {@code first} on; false, unchanged, when its machine is not in a
     * field of that name or it has a click or a tell of its own.
     */
    public static boolean weave(ClassNode node, Mappings names, FieldInsnNode grid, String machine, int first) {
        String tells = names.mapMethod("official", "dw", "a", "()V");
        String click = names.mapMethod("official", "dw", "a", "(IIZLgs;)Liz;");
        String clicks = names.mapDescriptor("official", "(IIZLgs;)Liz;");
        String close = names.mapMethod("official", "dw", "a", "(Lgs;)V");
        String closes = names.mapDescriptor("official", "(Lgs;)V");
        FieldInsnNode table = null;
        MethodNode end = null;
        for (MethodNode method : node.methods) {
            if (method.name.equals(tells) && method.desc.equals("()V") || method.name.equals(click) && method.desc.equals(clicks)) {
                return false;
            }
            end = method.name.equals(close) && method.desc.equals(closes) ? method : end;
            for (AbstractInsnNode insn : method.instructions) {
                if (insn.getOpcode() == PUTFIELD && ((FieldInsnNode) insn).name.equals(machine)) {
                    table = new FieldInsnNode(GETFIELD, node.name, machine, ((FieldInsnNode) insn).desc);
                }
            }
        }
        if (table == null || end == null) {
            return false;
        }
        names(names.mapMethod("official", "dw", "a", "(Llw;)V"), names.mapMethod("official", "lw", "f_", "(I)Liz;"),
                names.mapMethod("official", "lw", "a", "(ILiz;)V"), names.mapField("official", "ow", "d", "Lfd;"),
                names.mapField("official", "fd", "B", "Z"));
        end.instructions.insert(step("before", grid, table, first));
        MethodNode told = new MethodNode(ACC_PUBLIC, tells, "()V", null, null);
        told.instructions.add(step("look", grid, table, first));
        told.visitVarInsn(ALOAD, 0);
        told.visitMethodInsn(INVOKESPECIAL, node.superName, tells, "()V", false);
        told.visitInsn(RETURN);
        node.methods.add(told);
        MethodNode taken = new MethodNode(ACC_PUBLIC, click, clicks, null, null);
        taken.instructions.add(step("click", grid, table, first));
        taken.visitVarInsn(ALOAD, 0);
        for (int i = 1; i <= 3; i++) {
            taken.visitVarInsn(ILOAD, i);
        }
        taken.visitVarInsn(ALOAD, 4);
        taken.visitMethodInsn(INVOKESPECIAL, node.superName, click, clicks, false);
        taken.instructions.add(step("after", grid, table, first));
        taken.visitInsn(ARETURN);
        node.methods.add(taken);
        return true;
    }

    private static InsnList step(String name, FieldInsnNode grid, FieldInsnNode table, int first) {
        InsnList out = new InsnList();
        out.add(new VarInsnNode(ALOAD, 0));
        for (FieldInsnNode field : new FieldInsnNode[] {grid, table}) {
            out.add(new VarInsnNode(ALOAD, 0));
            out.add(field.clone(null));
        }
        out.add(new org.objectweb.asm.tree.IntInsnNode(BIPUSH, first));
        out.add(new MethodInsnNode(INVOKESTATIC, SELF, name, STEP, false));
        return out;
    }

    /** As the menu tells what changed: in the midst of its own click the grid is ahead of the machine, and stays so. */
    public static void look(Object menu, Object grid, Object machine, int first) {
        if (clicked != menu) {
            before(menu, grid, machine, first);
        }
    }

    /** A click begins. */
    public static void click(Object menu, Object grid, Object machine, int first) {
        clicked = null; // one that threw never ended
        before(menu, grid, machine, first);
        clicked = menu;
    }

    /** The grid takes the machine's stacks, and what they make is found anew when another lies there than before. */
    public static void before(Object menu, Object grid, Object machine, int first) {
        try {
            if (guest(machine)) {
                return;
            }
            Object[] stacks = stacks(grid);
            Method getItem = machine.getClass().getMethod(get, int.class);
            boolean other = false;
            for (int i = 0; i < stacks.length; i++) {
                Object there = getItem.invoke(machine, first + i);
                other |= stacks[i] != there;
                stacks[i] = there;
            }
            for (Method method : other ? menu.getClass().getMethods() : new Method[0]) {
                if (method.getName().equals(changed) && method.getParameterTypes().length == 1 && !method.isBridge()
                        && method.getParameterTypes()[0].isInstance(grid)) {
                    method.invoke(menu, grid);
                    return;
                }
            }
        } catch (InvocationTargetException error) {
            throw new IllegalStateException(menu.getClass().getName(), error.getCause());
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException(menu.getClass().getName(), error);
        }
    }

    /** What a click changed in the grid is so in the machine at once. */
    public static void after(Object menu, Object grid, Object machine, int first) {
        clicked = null;
        try {
            if (guest(machine)) {
                return;
            }
            Object[] stacks = stacks(grid);
            Method getItem = machine.getClass().getMethod(get, int.class);
            for (int i = 0; i < stacks.length; i++) {
                if (getItem.invoke(machine, first + i) != stacks[i]) {
                    machine.getClass().getMethod(set, int.class, getItem.getReturnType()).invoke(machine, first + i, stacks[i]);
                }
            }
        } catch (InvocationTargetException error) {
            throw new IllegalStateException(menu.getClass().getName(), error.getCause());
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException(menu.getClass().getName(), error);
        }
    }

    private static boolean guest(Object machine) throws ReflectiveOperationException {
        Object of = machine.getClass().getField(world).get(machine);
        return of != null && of.getClass().getField(remote).getBoolean(of);
    }

    private static Object[] stacks(Object grid) throws IllegalAccessException {
        for (Class<?> type = grid.getClass(); type != null; type = type.getSuperclass()) {
            for (Field field : type.getDeclaredFields()) {
                if (field.getType().isArray() && !field.getType().getComponentType().isPrimitive()
                        && !Modifier.isStatic(field.getModifiers())) {
                    field.setAccessible(true);
                    return (Object[]) field.get(grid);
                }
            }
        }
        throw new IllegalStateException("no stacks in " + grid.getClass().getName());
    }
}
