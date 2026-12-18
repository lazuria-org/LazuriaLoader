package lazuli.loader.core.pipeline;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Rule {@code classes.jar-mod-super} (loader/docs/RESOLVER.md, "Class ownership"): a method a jar-mod's copy adds to
 * a game class runs as the {@code super} of a mixin's method of the same name. The game's class declares no such
 * method, so the mixin's author wrote an override that calls {@code super}; Mixin finds the copy's method, takes it
 * for the game's and puts the mixin's over it. PlayerAPI's copy of the client's player adds the death that tells
 * each mod's player base (Accessory Drop, the Moon mod); Good Death Messages' override took its place, and no mod
 * heard of a death. The copy's method keeps a name of its own and the mixin's {@code super} call goes to it.
 */
public final class JarModSuper {
    private static final String MERGED = "Lorg/spongepowered/asm/mixin/transformer/meta/MixinMerged;";
    private static final String KEPT = "lazuli$jarmod$";
    /** Per replaced game class: the methods the jar-mod's copy has and the game's class lacks, name then descriptor. */
    private static final Map<String, Set<String>> ADDED = new ConcurrentHashMap<>();
    /** Per class being transformed: those methods as the copy wrote them. */
    private static final Map<String, List<MethodNode>> COPIES = new ConcurrentHashMap<>();

    private JarModSuper() {
    }

    /** As the copy takes the game class's place: notes the methods it adds. */
    public static void noteAdded(byte[] game, byte[] copy) {
        ClassNode before = read(game);
        ClassNode after = read(copy);
        Set<String> added = new HashSet<>();
        for (MethodNode method : after.methods) {
            if ((method.access & (Opcodes.ACC_STATIC | Opcodes.ACC_PRIVATE | Opcodes.ACC_ABSTRACT)) == 0
                    && !method.name.equals("<init>")) {
                added.add(method.name + method.desc);
            }
        }
        for (MethodNode method : before.methods) {
            added.remove(method.name + method.desc);
        }
        if (!added.isEmpty()) {
            ADDED.put(after.name, added);
        }
    }

    private static ClassNode read(byte[] bytes) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        return node;
    }

    /** Before Mixin applies the class's mixins: keeps the added methods. */
    public static void before(ClassNode target) {
        Set<String> added = ADDED.get(target.name);
        if (added == null) {
            return;
        }
        List<MethodNode> copies = new ArrayList<>();
        for (MethodNode method : target.methods) {
            if (added.contains(method.name + method.desc)) {
                copies.add(method);
            }
        }
        COPIES.put(target.name, copies);
    }

    /** Once the mixins are in: a mixin's method over an added one calls it where it calls its {@code super}. */
    public static void after(ClassNode target) {
        List<MethodNode> copies = COPIES.remove(target.name);
        if (copies == null) {
            return;
        }
        for (MethodNode copy : copies) {
            for (MethodNode now : new ArrayList<>(target.methods)) {
                if (now != copy && now.name.equals(copy.name) && now.desc.equals(copy.desc) && merged(now)) {
                    String name = now.name;
                    boolean chained = callsKept(target, now);
                    if (chained) {
                        copy.name = KEPT + name;
                        copy.access = copy.access & ~(Opcodes.ACC_PROTECTED | Opcodes.ACC_FINAL) | Opcodes.ACC_PUBLIC;
                        target.methods.add(copy);
                    }
                    System.err.println("lazuli-loader: classes.jar-mod-super: " + target.name + ": a mixin's " + name
                            + now.desc + (chained ? " calls the jar-mod's, which it would have replaced"
                            : " calls no super and replaces the jar-mod's"));
                }
            }
        }
    }

    /** Sends each {@code super} call of the method itself to the kept copy; false when it makes none. */
    private static boolean callsKept(ClassNode target, MethodNode method) {
        boolean found = false;
        for (AbstractInsnNode insn : method.instructions) {
            if (insn.getOpcode() == Opcodes.INVOKESPECIAL && insn instanceof MethodInsnNode) {
                MethodInsnNode call = (MethodInsnNode) insn;
                if (call.name.equals(method.name) && call.desc.equals(method.desc) && !call.owner.equals(target.name)) {
                    // still invokespecial: a subclass may keep a copy of its own under the same name
                    call.owner = target.name;
                    call.name = KEPT + method.name;
                    call.itf = false;
                    found = true;
                }
            }
        }
        return found;
    }

    private static boolean merged(MethodNode method) {
        for (List<AnnotationNode> list : java.util.Arrays.asList(method.visibleAnnotations, method.invisibleAnnotations)) {
            for (AnnotationNode annotation : list == null ? java.util.Collections.<AnnotationNode>emptyList() : list) {
                if (annotation.desc.equals(MERGED)) {
                    return true;
                }
            }
        }
        return false;
    }
}
