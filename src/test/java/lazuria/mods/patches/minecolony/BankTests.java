package lazuria.mods.patches.minecolony;

import java.lang.reflect.Proxy;
import lazuria.api.Mappings;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

/** MineColony's bank as a guest sees it. */
public final class BankTests implements Opcodes {
    private BankTests() {
    }

    /** A world, a network's or not. */
    public static final class World {
        public boolean remote;
    }

    /** The bank: seven places laid in, six it gives. */
    public static final class Bank {
        public World world = new World();
        private String[] changerItemStacks = new String[13];

        public void setItem(int slot, String stack) {
            changerItemStacks[slot] = stack;
        }
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    public static void testAGuestSeesWhatTheBankGives() {
        BankPatch.names("setItem", "world", "remote");
        Bank bank = new Bank();
        BankPatch.told(bank, 6, "bronze");
        check(bank.changerItemStacks[7] == null, "the host's own bank reckons for itself");
        bank.world.remote = true;
        BankPatch.told(bank, new Object[] {"diamond", null, null, null, null, null, "bronze", "silver", null, null, null, null, "mine"});
        check("bronze".equals(bank.changerItemStacks[7]) && "silver".equals(bank.changerItemStacks[8])
                && bank.changerItemStacks[1] == null, "what it gives, and not what is laid in: its slots take that");
        String[] read = new String[13];
        BankPatch.keep(bank, read);
        check("bronze".equals(read[7]) && read[1] == null, "its save data leaves what it gives");
        BankPatch.told(bank, 6, null);
        check(bank.changerItemStacks[7] == null, "a place the host empties is empty");
    }

    public static void testAnotherBankIsLeftAlone() {
        Mappings names = (Mappings) Proxy.newProxyInstance(BankTests.class.getClassLoader(), new Class<?>[] {Mappings.class},
                (p, m, a) -> a.length == 4 ? a[2] : a[1]);
        ClassNode node = new ClassNode();
        node.name = "CraftingInventoryChangerCB";
        node.superName = "dw";
        MethodNode start = new MethodNode(ACC_PUBLIC, "<init>", "(LBank;)V", null, null);
        start.visitInsn(RETURN);
        node.methods.add(start);
        check(!BankPatch.menu(node, names) && !BankPatch.store(node, names) && node.methods.size() == 1, "one without its store");
        start.instructions.clear();
        start.visitVarInsn(ALOAD, 0);
        start.visitVarInsn(ALOAD, 1);
        start.visitFieldInsn(PUTFIELD, node.name, "changerInventory", "LBank;");
        start.visitInsn(RETURN);
        check(BankPatch.menu(node, names) && node.methods.size() == 3 && !BankPatch.menu(node, names), "changed, and once");
        ClassNode bank = new ClassNode();
        bank.name = "TileEntityChanger";
        MethodNode read = new MethodNode(ACC_PUBLIC, "a", "(Lnu;)V", null, null);
        read.visitVarInsn(ALOAD, 0);
        read.visitInsn(ACONST_NULL);
        read.visitFieldInsn(PUTFIELD, bank.name, "changerItemStacks", "[Liz;");
        read.visitInsn(RETURN);
        bank.methods.add(read);
        check(!BankPatch.store(bank, names), "a store that reckons otherwise is not the one known");
        read.instructions.clear();
        read.visitVarInsn(ALOAD, 0);
        read.visitInsn(ACONST_NULL);
        read.visitFieldInsn(PUTFIELD, bank.name, "changerItemStacks", "[Liz;");
        MethodNode reckon = new MethodNode(ACC_PUBLIC, "y_", "()V", null, null);
        org.objectweb.asm.Label end = new org.objectweb.asm.Label();
        reckon.visitVarInsn(ALOAD, 0);
        reckon.visitFieldInsn(GETFIELD, bank.name, "d", "Lfd;");
        reckon.visitFieldInsn(GETFIELD, "fd", "B", "Z");
        reckon.visitJumpInsn(IFNE, end);
        reckon.visitLabel(end);
        reckon.visitInsn(RETURN);
        bank.methods.add(reckon);
        check(BankPatch.store(bank, names), "it reckons everywhere, and keeps what it gives");
        for (org.objectweb.asm.tree.AbstractInsnNode insn : reckon.instructions) {
            check(!(insn instanceof org.objectweb.asm.tree.FieldInsnNode) || !((org.objectweb.asm.tree.FieldInsnNode) insn).name
                    .equals("B"), "it asks no more whose world it is");
        }
    }
}
