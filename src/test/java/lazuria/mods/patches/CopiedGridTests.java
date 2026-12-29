package lazuria.mods.patches;

import java.lang.reflect.Proxy;
import lazuria.api.Mappings;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/** Two at one machine whose menu works on a copy of its stacks. */
public final class CopiedGridTests implements Opcodes {
    private static final int FIRST = 2;

    private CopiedGridTests() {
    }

    /** A world, a network's or not. */
    public static final class World {
        public boolean remote;
    }

    /** The machine, with places of its own before those of the grid. */
    public static final class Machine {
        public final World world = new World();
        final String[] stacks = new String[FIRST + 9];
        int sets;

        public String getItem(int slot) {
            return stacks[slot];
        }

        public void setItem(int slot, String stack) {
            stacks[slot] = stack;
            sets++;
        }
    }

    /** The game's grid. */
    public static final class Grid {
        private final String[] items = new String[9];
    }

    /** A menu of the mod. */
    public static final class Menu {
        final Grid grid = new Grid();
        int found;

        public void onContentsChanged(Object of) {
            found++;
        }
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    /** What one takes is gone for the other, and each finds anew what the grid makes, once for each change. */
    public static void testTwoMenusWorkOnOneMachinesStacks() {
        CopiedGrid.names("onContentsChanged", "getItem", "setItem", "world", "remote");
        Machine machine = new Machine();
        machine.stacks[0] = "its own";
        machine.stacks[FIRST] = "planks";
        Menu a = new Menu();
        Menu b = new Menu();
        for (Menu menu : new Menu[] {a, b, b}) {
            CopiedGrid.before(menu, menu.grid, machine, FIRST);
        }
        check(a.grid.items[0].equals("planks") && b.found == 1, "both have the planks, found once: " + b.found);
        CopiedGrid.click(a, a.grid, machine, FIRST);
        a.grid.items[0] = null;
        a.grid.items[4] = "sticks";
        CopiedGrid.look(a, a.grid, machine, FIRST); // MineFactory's menu tells of each change as it is made
        check(a.grid.items[4].equals("sticks"), "a menu that tells in its click keeps what the click did");
        CopiedGrid.after(a, a.grid, machine, FIRST);
        check(machine.stacks[FIRST] == null && machine.stacks[FIRST + 4].equals("sticks") && machine.sets == 2
                && machine.stacks[0].equals("its own"), "the machine has what the click left, and is told of that alone");
        CopiedGrid.look(b, b.grid, machine, FIRST);
        check(b.found == 2 && b.grid.items[0] == null && b.grid.items[4].equals("sticks"), "the other sees it before its own click");
        machine.world.remote = true;
        b.grid.items[7] = "told by the host";
        CopiedGrid.click(b, b.grid, machine, FIRST);
        CopiedGrid.after(b, b.grid, machine, FIRST);
        check(b.grid.items[7] != null && machine.stacks[FIRST + 7] == null, "a guest's menu keeps to what the host told it");
    }

    public static void testTheMenuTakesTheMachinesStacksFirst() {
        Mappings names = (Mappings) Proxy.newProxyInstance(CopiedGridTests.class.getClassLoader(),
                new Class<?>[] {Mappings.class}, (p, m, a) -> a.length == 4 ? a[2] : a[1]);
        ClassNode node = new ClassNode();
        node.name = "Menu";
        node.superName = "dw";
        FieldInsnNode grid = new FieldInsnNode(GETFIELD, "Menu", "grid", "Lmq;");
        MethodNode start = new MethodNode(ACC_PUBLIC, "<init>", "(LMachine;)V", null, null);
        start.visitVarInsn(ALOAD, 0);
        start.visitVarInsn(ALOAD, 1);
        start.visitFieldInsn(PUTFIELD, "Menu", "machine", "LMachine;");
        start.visitInsn(RETURN);
        node.methods.add(start);
        check(!CopiedGrid.weave(node, names, grid, "machine", 0), "a menu that writes nothing back is left alone");
        MethodNode close = new MethodNode(ACC_PUBLIC, "a", "(Lgs;)V", null, null);
        close.visitInsn(RETURN);
        node.methods.add(close);
        check(!CopiedGrid.weave(node, names, grid, "other", 0), "so is one with no such machine");
        check(CopiedGrid.weave(node, names, grid, "machine", 0) && node.methods.size() == 4, "its two methods are there");
        for (MethodNode method : node.methods.subList(1, 4)) {
            StringBuilder calls = new StringBuilder();
            for (AbstractInsnNode insn : method.instructions) {
                calls.append(insn instanceof MethodInsnNode ? ((MethodInsnNode) insn).name + " " : "");
            }
            String first = method.desc.startsWith("(I") ? "click " : method.desc.equals("()V") ? "look " : "before ";
            check(calls.toString().startsWith(first) && (method.desc.length() < 10 || calls.toString().endsWith("after ")),
                    method.name + method.desc + " calls " + calls);
        }
        check(!CopiedGrid.weave(node, names, grid, "machine", 0), "changed once is enough");
    }
}
