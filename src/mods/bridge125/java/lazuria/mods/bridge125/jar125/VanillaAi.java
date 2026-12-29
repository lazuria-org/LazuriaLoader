package lazuria.mods.bridge125.jar125;

import java.util.Collection;
import java.util.Collections;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Predicate;
import lazuria.mods.bridge125.Bridge125Adapter;
import lazuria.mods.bridge125.translate.ModTranslation;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FrameNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * 1.2.5's AI tasks of a vanilla mob a mod mob extends (rule {@code mobs.era125-ai}). The bridge builds a mod mob on
 * Beta's own mob (Thaumcraft's Brainy Zombie on Beta's zombie), whose constructor has none of 1.2.5's AI: a 1.2.5
 * zombie's constructor fills its goal selectors ({@code tasks}, {@code targetTasks}) and its {@code isAIEnabled()}
 * answers true, so 1.2.5 runs its AI tasks where Beta's zombie runs its old AI (it turns to the player). For each
 * game class a mod mob extends whose 1.2.5 {@code isAIEnabled()} answers true, the 1.2.5 constructor's code after
 * its parent's constructor call, out of the player's JAR, becomes a static {@code start(mob, world)} of a class of
 * its own, translated like a mod's code; the bridge calls it right after the mod mob's game parent is built
 * ({@code Mobs.startHealth}, {@code MobAi.start}) and runs 1.2.5's AI for that mob. Beta's own mob calls it once a mod gives
 * it a goal selector: Thaumcraft's charm against the undead turns a zombie on its own kind so.
 */
public final class VanillaAi {
    /** The package of the built classes, in 1.2.5 names and at run time alike. */
    static final String PACKAGE = "lazuria/bridge125/ai125/";
    /** 1.2.5's {@code EntityLiving} and its {@code isAIEnabled()}, {@code World}, in 1.2.5 names. */
    private static final String LIVING = "acq";
    private static final String ENABLED = "b_";
    private static final String CTOR = "(Lxd;)V";
    /** {@code EntityMob}, and the type of a mob's two goal selectors. */
    private static final String MONSTER = "yy";
    private static final String GOALS = "Lnb;";

    private VanillaAi() {
    }

    /**
     * The game classes the mod classes extend (their parent outside the archives) whose 1.2.5 {@code isAIEnabled()},
     * its own or the nearest parent's, answers true; and the game's monsters whose does, when a mod class gives any
     * mob a goal selector of its own making.
     */
    public static TreeSet<String> parents(Collection<byte[]> modClasses, Predicate<String> inArchives, Game125 game125) {
        TreeSet<String> out = new TreeSet<>();
        boolean gives = false;
        for (byte[] bytes : modClasses) {
            ClassReader reader = new ClassReader(bytes);
            String parent = reader.getSuperName();
            if (parent != null && !inArchives.test(parent) && enabled(parent, game125)) {
                out.add(parent);
            }
            gives |= gives(reader);
        }
        for (String type : gives ? game125.classNames() : Collections.<String>emptySet()) {
            if (MONSTER.equals(new ClassReader(game125.classBytes(type)).getSuperName()) && enabled(type, game125)) {
                out.add(type);
            }
        }
        return out;
    }

    /** Whether the class puts a goal selector into a mob it knows as no more than that. */
    private static boolean gives(ClassReader reader) {
        boolean[] found = new boolean[1];
        reader.accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] thrown) {
                return new MethodVisitor(Opcodes.ASM9) {
                    @Override
                    public void visitFieldInsn(int opcode, String owner, String field, String of) {
                        found[0] |= opcode == Opcodes.PUTFIELD && owner.equals(LIVING) && of.equals(GOALS);
                    }
                };
            }
        }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        return found[0];
    }

    /** Whether the 1.2.5 class's {@code isAIEnabled()}, its own or the nearest parent's, answers a constant true. */
    public static boolean enabled(String type, Game125 game125) {
        for (String at = type; at != null && !at.equals(LIVING); ) {
            byte[] bytes = game125.present() ? game125.classBytes(at) : null;
            if (bytes == null) {
                return false;
            }
            ClassNode node = new ClassNode();
            new ClassReader(bytes).accept(node, ClassReader.SKIP_DEBUG);
            for (MethodNode m : node.methods) {
                if (m.name.equals(ENABLED) && m.desc.equals("()Z")) {
                    AbstractInsnNode first = m.instructions.getFirst();
                    while (first != null && first.getOpcode() < 0) {
                        first = first.getNext();
                    }
                    return first != null && first.getOpcode() == Opcodes.ICONST_1;
                }
            }
            at = node.superName;
        }
        return false;
    }

    /** The class whose {@code start} replays the 1.2.5 class's constructor after its parent's, by 1.2.5 name. */
    public static String starter(String type) {
        return PACKAGE + "Start_" + type;
    }

    /**
     * The starter of the 1.2.5 class, in 1.2.5 names: its {@code <init>(World)}'s code after the parent's
     * constructor call as {@code static start(<type> mob, World world)}, the locals in place; null when the
     * constructor is not that plain (no such constructor, a try block, a jump back before the parent call).
     */
    public static byte[] starter(String type, byte[] vanilla) {
        ClassNode node = new ClassNode();
        new ClassReader(vanilla).accept(node, ClassReader.SKIP_DEBUG);
        MethodNode ctor = null;
        for (MethodNode m : node.methods) {
            ctor = m.name.equals("<init>") && m.desc.equals(CTOR) ? m : ctor;
        }
        if (ctor == null || !ctor.tryCatchBlocks.isEmpty()) {
            return null;
        }
        AbstractInsnNode at = ctor.instructions.getFirst();
        while (at != null && !(at instanceof MethodInsnNode && at.getOpcode() == Opcodes.INVOKESPECIAL
                && ((MethodInsnNode) at).name.equals("<init>") && ((MethodInsnNode) at).owner.equals(node.superName))) {
            AbstractInsnNode next = at.getNext();
            if (at instanceof org.objectweb.asm.tree.JumpInsnNode) {
                return null;
            }
            ctor.instructions.remove(at);
            at = next;
        }
        if (at == null) {
            return null;
        }
        ctor.instructions.remove(at);
        for (AbstractInsnNode insn : ctor.instructions.toArray()) {
            if (insn instanceof FrameNode) {
                ctor.instructions.remove(insn); // version 49: no frames to keep
            }
        }
        MethodNode start = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "start", "(L" + type + ";Lxd;)V",
                null, null);
        start.instructions = ctor.instructions;
        start.maxLocals = Math.max(2, ctor.maxLocals);
        start.maxStack = ctor.maxStack;
        ClassNode out = new ClassNode();
        out.visit(Opcodes.V1_5, Opcodes.ACC_PUBLIC | Opcodes.ACC_FINAL, starter(type), null, "java/lang/Object", null);
        out.methods.add(start);
        ClassWriter writer = new ClassWriter(0);
        out.accept(writer);
        return writer.toByteArray();
    }

    /** The starters of the parents, by entry name ({@code <class>.class}), those the JAR builds plainly. */
    static Map<String, byte[]> starters(Collection<String> parents, Game125 game125) {
        Map<String, byte[]> out = new TreeMap<>();
        for (String type : parents) {
            byte[] made = starter(type, game125.classBytes(type));
            if (made != null) {
                out.put(starter(type) + ".class", made);
            }
        }
        return out;
    }

    /**
     * Builds and translates the starters the 1.2.5 archives' mobs need; they and the translated 1.2.5 classes they
     * reach join {@code era}, the translated part of the player's JAR, and {@code content}. Returns the Beta
     * parent's runtime name (dotted) to its starter's, for {@code MobAi.starters}. A starter whose translation the
     * bridge refuses is left out, named: that parent's mod mobs keep Beta's AI.
     */
    public static Map<String, String> build(lazuria.api.AdapterContext context, Map<String, byte[]> together,
            java.util.SortedMap<String, byte[]> api, Game125 game125, Map<String, byte[]> era,
            Collection<String> content) {
        Map<String, String> table = new TreeMap<>();
        Map<String, byte[]> made = starters(parents(together.values(), together::containsKey, game125), game125);
        for (Map.Entry<String, byte[]> starter : made.entrySet()) {
            java.util.SortedMap<String, byte[]> one = new TreeMap<>(java.util.Collections.singletonMap(
                    starter.getKey(), starter.getValue()));
            ModTranslation.Result result = Bridge125Adapter.translate(context, one, new java.util.ArrayList<>(), api,
                    together, game125);
            if (!result.problems.isEmpty()) {
                context.diagnostics().log(lazuria.api.Severity.INFO, "mobs.era125-ai: " + starter.getKey()
                        + " left out: " + result.problems);
                continue;
            }
            byte[] bytes = result.entries.get(starter.getKey());
            ClassNode node = new ClassNode();
            new ClassReader(bytes).accept(node, ClassReader.SKIP_CODE);
            String parent = org.objectweb.asm.Type.getArgumentTypes(node.methods.get(0).desc)[0].getClassName();
            table.put(parent, node.name.replace('/', '.'));
            era.putAll(result.entries); // translated out of the player's JAR, beside its game classes
            era.putAll(result.game125);
            content.addAll(result.content);
        }
        if (!table.isEmpty()) {
            context.diagnostics().log(lazuria.api.Severity.INFO, "mobs.era125-ai: 1.2.5's AI tasks for " + table);
        }
        return table;
    }
}
