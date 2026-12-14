package lazuli.loader.host.ornithe;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Rule {@code classes.mixin-state-first} (loader/docs/RESOLVER.md, "Class ownership"): with several ecosystems, in a
 * game class a jar-mod replaced, a Fabric mod's handler at a constructor's tail that only makes new objects for the
 * fields its mixin added (Good Clumps' item tracker in the World) runs right after the super constructor instead.
 * The jar-mod's copy owns the constructor's body, and that body may already reach the mod's other handlers (a
 * TelsTerrain spring dropping an item while the World makes its spawn area, which Good Clumps' entity handler
 * hands to its tracker); made first, the mod's own state is there when they run. A handler that reads anything,
 * takes an argument or sets a field the class had, and a constructor that hands over to another one, stay as
 * Mixin wrote them. A single-ecosystem launch, and a class no jar-mod replaced, are unchanged.
 */
final class MixinStateFirst {
    private static final String RECORD = "lazuli.loader.resolve.ids";
    private static final String CALLBACK = "org/spongepowered/asm/mixin/injection/callback/CallbackInfo";
    private static final String MERGED = "Lorg/spongepowered/asm/mixin/transformer/meta/MixinMerged;";
    /** Per class being transformed: the names of the fields it had before its mixins. */
    private static final Map<String, Set<String>> BEFORE = new ConcurrentHashMap<>();

    private MixinStateFirst() {
    }

    /** Before Mixin applies the class's mixins: notes the class's own fields. */
    static void before(ClassNode target) {
        if (System.getProperty(RECORD) == null || !ReplaceFirst.replacedGame(target.name)) {
            return;
        }
        Set<String> own = new HashSet<>();
        for (FieldNode field : target.fields) {
            own.add(field.name);
        }
        BEFORE.put(target.name, own);
    }

    /** Once the mixins are in: each constructor's tail handler that only makes its mixin's state moves first. */
    static void after(ClassNode target) {
        Set<String> own = BEFORE.remove(target.name);
        if (own == null) {
            return;
        }
        for (MethodNode ctor : target.methods) {
            AbstractInsnNode parent = ctor.name.equals("<init>") ? superCall(target, ctor) : null;
            if (parent == null) {
                continue;
            }
            for (AbstractInsnNode insn : ctor.instructions.toArray()) {
                if (insn instanceof MethodInsnNode && ((MethodInsnNode) insn).owner.equals(target.name)
                        && ((MethodInsnNode) insn).desc.equals("(L" + CALLBACK + ";)V")
                        && stateOnly(target, ((MethodInsnNode) insn).name, own)) {
                    AbstractInsnNode start = callStart(insn);
                    if (start != null && start != parent.getNext()) {
                        InsnList moved = new InsnList();
                        AbstractInsnNode end = insn.getNext();
                        for (AbstractInsnNode n = start, next; n != end; n = next) {
                            next = n.getNext();
                            ctor.instructions.remove(n);
                            moved.add(n);
                        }
                        ctor.instructions.insert(parent, moved);
                        System.err.println("lazuli-loader: classes.mixin-state-first: " + target.name + ": "
                                + ((MethodInsnNode) insn).name + " makes its mixin's state after the super constructor");
                    }
                }
            }
        }
    }

    /** The constructor's call of its superclass's constructor; null when it hands over to another of its own. */
    private static AbstractInsnNode superCall(ClassNode target, MethodNode ctor) {
        Map<String, Integer> made = new java.util.HashMap<>();
        for (AbstractInsnNode insn : ctor.instructions) {
            if (insn.getOpcode() == Opcodes.NEW) {
                made.merge(((TypeInsnNode) insn).desc, 1, Integer::sum);
            } else if (insn.getOpcode() == Opcodes.INVOKESPECIAL && ((MethodInsnNode) insn).name.equals("<init>")) {
                String owner = ((MethodInsnNode) insn).owner;
                if (made.getOrDefault(owner, 0) > 0) {
                    made.merge(owner, -1, Integer::sum);
                } else {
                    return owner.equals(target.superName) ? insn : null;
                }
            }
        }
        return null;
    }

    /**
     * A handler Mixin merged whose body only puts new objects, made with no arguments, in fields the class did not
     * have: {@code this; new X; dup; X(); putfield}, repeated, then return.
     */
    private static boolean stateOnly(ClassNode target, String name, Set<String> own) {
        for (MethodNode method : target.methods) {
            if (method.name.equals(name) && method.desc.equals("(L" + CALLBACK + ";)V") && merged(method)) {
                int step = 0;
                for (AbstractInsnNode insn : method.instructions) {
                    int op = insn.getOpcode();
                    if (op < 0) {
                        continue;
                    }
                    boolean fits = step % 5 == 0 ? op == Opcodes.ALOAD && ((VarInsnNode) insn).var == 0
                            || op == Opcodes.RETURN && step > 0
                            : step % 5 == 1 ? op == Opcodes.NEW && !((TypeInsnNode) insn).desc.equals(target.name)
                            : step % 5 == 2 ? op == Opcodes.DUP
                            : step % 5 == 3 ? op == Opcodes.INVOKESPECIAL && ((MethodInsnNode) insn).desc.equals("()V")
                            : op == Opcodes.PUTFIELD && ((FieldInsnNode) insn).owner.equals(target.name)
                            && !own.contains(((FieldInsnNode) insn).name);
                    if (!fits) {
                        return false;
                    }
                    if (op == Opcodes.RETURN) {
                        return true;
                    }
                    step++;
                }
            }
        }
        return false;
    }

    private static boolean merged(MethodNode method) {
        for (java.util.List<AnnotationNode> list : java.util.Arrays.asList(method.visibleAnnotations,
                method.invisibleAnnotations)) {
            for (AnnotationNode annotation : list == null ? java.util.Collections.<AnnotationNode>emptyList() : list) {
                if (annotation.desc.equals(MERGED)) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * The first instruction of the handler's call: walking back from it over Mixin's own code (this, a new
     * callback info, its store and load) until the call's two values are accounted for; null for any other code.
     */
    private static AbstractInsnNode callStart(AbstractInsnNode call) {
        int need = 2;
        Set<Integer> loaded = new HashSet<>();
        for (AbstractInsnNode insn = call.getPrevious(); insn != null; insn = insn.getPrevious()) {
            int op = insn.getOpcode();
            if (op == Opcodes.ALOAD) {
                need--;
                if (((VarInsnNode) insn).var != 0) {
                    loaded.add(((VarInsnNode) insn).var);
                }
            } else if (op == Opcodes.LDC || op == Opcodes.ICONST_0 || op == Opcodes.ICONST_1 || op == Opcodes.DUP
                    || op == Opcodes.ACONST_NULL
                    || op == Opcodes.NEW && ((TypeInsnNode) insn).desc.equals(CALLBACK)) {
                need--;
            } else if (op == Opcodes.ASTORE) {
                need++;
                loaded.remove(((VarInsnNode) insn).var);
            } else if (op == Opcodes.INVOKESPECIAL && ((MethodInsnNode) insn).owner.equals(CALLBACK)
                    && ((MethodInsnNode) insn).desc.equals("(Ljava/lang/String;Z)V")) {
                need += 3;
            } else {
                return null;
            }
            if (need == 0 && loaded.isEmpty()) {
                return insn;
            }
            if (need < 0) {
                return null;
            }
        }
        return null;
    }
}
