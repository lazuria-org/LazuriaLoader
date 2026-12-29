package lazuria.mods.patches.thaumcraft;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/** Where Thaumcraft's code means its one player, each of a host's guests is meant ({@link ThaumcraftCode}). */
public final class ThaumcraftGuestsTests {
    private ThaumcraftGuestsTests() {
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    private static byte[] type(String name, String method, int access, String desc, Consumer<MethodVisitor> body) {
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        w.visit(Opcodes.V1_5, Opcodes.ACC_PUBLIC, name, null, "java/lang/Object", null);
        w.visitField(0, "player", "LPlayer;", null, null).visitEnd();
        MethodVisitor m = w.visitMethod(access, method, desc, null, null);
        m.visitCode();
        body.accept(m);
        m.visitMaxs(0, 0);
        m.visitEnd();
        w.visitEnd();
        return w.toByteArray();
    }

    /** The calls and field reads left in the class's one method. */
    private static List<String> edited(byte[] bytes, ThaumcraftCode.Edit edit, int places) {
        int[] found = new int[1];
        ClassNode node = new ClassNode();
        new ClassReader(ThaumcraftCode.edit(bytes, edit, found)).accept(node, 0);
        check(found[0] == places, places + " places: " + found[0]);
        List<String> out = new ArrayList<>();
        for (MethodNode method : node.methods) {
            for (AbstractInsnNode insn : method.instructions.toArray()) {
                if (insn instanceof MethodInsnNode) {
                    out.add(((MethodInsnNode) insn).name);
                } else if (insn instanceof FieldInsnNode) {
                    out.add("." + ((FieldInsnNode) insn).name);
                }
            }
        }
        return out;
    }

    /** Two guests with a charm of life each were healed by turns: the charm kept one time for all. */
    public static void testACharmKeepsATimeForEachPlayer() {
        byte[] charm = type("Charm", "work", Opcodes.ACC_PUBLIC, "()V", m -> {
            m.visitVarInsn(Opcodes.ALOAD, 0);
            m.visitVarInsn(Opcodes.ALOAD, 0);
            m.visitFieldInsn(Opcodes.GETFIELD, "Charm", "timing", "J");
            m.visitFieldInsn(Opcodes.PUTFIELD, "Charm", "timing", "J");
            m.visitFieldInsn(Opcodes.GETSTATIC, "Charm", "targetbi", "I");
            m.visitFieldInsn(Opcodes.PUTSTATIC, "Charm", "targetbi", "I");
            m.visitInsn(Opcodes.RETURN);
        });
        List<String> left = edited(charm, node -> ThaumcraftCode.numbers(node, Arrays.asList("timing", "targetbi")), 4);
        check(left.equals(Arrays.asList("number", "number", "number", "number")), "each is asked for: " + left);
    }

    /** The mod's tick asks the client's side where it would end in a network's world, and a guest reads no file. */
    public static void testAGuestsClientTicksItsOwnPart() {
        byte[] tick = type("mod_ThaumCraft", "onTickInGame", Opcodes.ACC_PUBLIC, "(LWorld;)Z", m -> {
            m.visitVarInsn(Opcodes.ALOAD, 0);
            m.visitFieldInsn(Opcodes.GETFIELD, "mod_ThaumCraft", "first", "Z");
            m.visitInsn(Opcodes.POP);
            m.visitVarInsn(Opcodes.ALOAD, 1);
            m.visitFieldInsn(Opcodes.GETFIELD, "World", "network", "Z");
            m.visitInsn(Opcodes.IRETURN);
        });
        check(edited(tick, ThaumcraftCode::mod, 1).equals(Arrays.asList(".first", ".network", "tick")),
                "right after the world's test");
        byte[] file = type("mod_ThaumCraft", "SaveAuraData", Opcodes.ACC_STATIC, "()V", m -> m.visitInsn(Opcodes.RETURN));
        check(edited(file, ThaumcraftCode::mod, 1).equals(Arrays.asList("joined")), "a guest leaves the file alone");
    }

    /** A portal's renderer has a guest's world before it draws the far side. */
    public static void testAPortalsViewHasItsWorld() {
        byte[] portal = type("Portal", "createPortalView", Opcodes.ACC_STATIC, "()V", m -> {
            m.visitMethodInsn(Opcodes.INVOKESTATIC, "Portal", "draw", "()V", false);
            m.visitInsn(Opcodes.RETURN);
        });
        check(edited(portal, ThaumcraftCode::view, 1).equals(Arrays.asList("view", "draw")), "first of all");
    }

    /** A hidden worker that starts another does so as the player it works for; one that starts none is no worker. */
    public static void testAWorkerWorksAsItsOwnPlayer() {
        byte[] trader = type("Trader", "tick", Opcodes.ACC_PUBLIC, "()V", m -> {
            m.visitTypeInsn(Opcodes.NEW, "Trader");
            m.visitInsn(Opcodes.POP);
            m.visitMethodInsn(Opcodes.INVOKESTATIC, "Core", "consumeInventoryItem", "()V", false);
            m.visitInsn(Opcodes.RETURN);
        });
        check(edited(trader, ThaumcraftCode::worker, 1).equals(Arrays.asList(".player", "work", "consumeInventoryItem")),
                "its tick hands over to its work: " + edited(trader, ThaumcraftCode::worker, 1));
        byte[] idle = type("Idle", "tick", Opcodes.ACC_PUBLIC, "()V", m -> m.visitInsn(Opcodes.RETURN));
        check(edited(idle, ThaumcraftCode::worker, 0).isEmpty(), "left as it is");
    }

    /** A seal lists its place under its own world's dimension, and what else it asks of the game's player stays. */
    public static void testASealIsListedUnderItsOwnWorld() {
        byte[] seal = type("Seal", "tick", Opcodes.ACC_PUBLIC, "()V", m -> {
            for (String[] asked : new String[][] {{"dimension", "I"}, {"x", "D"}}) {
                m.visitMethodInsn(Opcodes.INVOKESTATIC, "ModLoader", "getMinecraftInstance", "()LGame;", false);
                m.visitFieldInsn(Opcodes.GETFIELD, "Game", "player", "LPlayer;");
                m.visitFieldInsn(Opcodes.GETFIELD, "Player", asked[0], asked[1]);
                m.visitInsn(asked[1].equals("D") ? Opcodes.POP2 : Opcodes.POP);
            }
            m.visitInsn(Opcodes.RETURN);
        });
        check(edited(seal, ThaumcraftCode::place, 1).equals(Arrays.asList("dimensionOf", "getMinecraftInstance", ".player",
                ".x")), "only the dimension: " + edited(seal, ThaumcraftCode::place, 1));
        byte[] nearest = type("Seal", "tick", Opcodes.ACC_PUBLIC, "()V", m -> {
            m.visitMethodInsn(Opcodes.INVOKESTATIC, "ModLoader", "getMinecraftInstance", "()LGame;", false);
            m.visitFieldInsn(Opcodes.GETFIELD, "Game", "player", "LPlayer;");
            m.visitVarInsn(Opcodes.ALOAD, 0); // as rule mods.local-player leaves such a read
            m.visitMethodInsn(Opcodes.INVOKESTATIC, "ModLocalPlayer", "of",
                    "(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;", false);
            m.visitTypeInsn(Opcodes.CHECKCAST, "Player");
            m.visitFieldInsn(Opcodes.GETFIELD, "Player", "dimension", "I");
            m.visitInsn(Opcodes.POP);
            m.visitInsn(Opcodes.RETURN);
        });
        check(edited(nearest, ThaumcraftCode::place, 1).equals(Arrays.asList("dimensionOf")),
                "also where the nearest player is asked: " + edited(nearest, ThaumcraftCode::place, 1));
    }

    /** A world answers with its own dimension. */
    public static void testAWorldAnswersItsOwnDimension() {
        byte[] core = type("Core", "getDimension", Opcodes.ACC_STATIC, "(LWorld;)B", m -> {
            m.visitFieldInsn(Opcodes.GETSTATIC, "Game", "dimension", "B");
            m.visitInsn(Opcodes.IRETURN);
        });
        check(edited(core, ThaumcraftCode::dimension, 1).equals(Arrays.asList("dimension")), "of the world asked about");
    }

    /** A wand tells of its use before it draws a flame: where it is held at each tick there, else at the click. */
    public static void testAWandTellsTheOthersOfItsUse() {
        byte[] held = type("Fire", "onUsingItemTick", Opcodes.ACC_PUBLIC, "(LStack;LPlayer;I)V", m -> {
            m.visitMethodInsn(Opcodes.INVOKESTATIC, "Fire", "flame", "()V", false);
            m.visitInsn(Opcodes.RETURN);
        });
        check(edited(held, ThaumcraftCode::uses, 1).equals(Arrays.asList("held", "flame")), "each tick: "
                + edited(held, ThaumcraftCode::uses, 1));
        byte[] clicked = type("Bolt", "use", Opcodes.ACC_PUBLIC, "(LStack;LWorld;LPlayer;)LStack;", m -> {
            m.visitMethodInsn(Opcodes.INVOKESTATIC, "Bolt", "strike", "()V", false);
            m.visitVarInsn(Opcodes.ALOAD, 1);
            m.visitInsn(Opcodes.ARETURN);
        });
        check(edited(clicked, ThaumcraftCode::uses, 1).equals(Arrays.asList("clicked", "strike")), "each click: "
                + edited(clicked, ThaumcraftCode::uses, 1));
    }
}
