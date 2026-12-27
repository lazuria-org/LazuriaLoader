package lazuria.mods.bridge125.translate;

import java.util.SortedSet;
import java.util.function.Function;
import lazuria.mods.bridge125.sites.ForgeSites;
import lazuria.mods.bridge125.sites.PrivateReach;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.FieldVisitor;
import org.objectweb.asm.Handle;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

/**
 * Proves, before anything is rewritten, that every class and member a 1.2.5 mod class names exists
 * where the bridge sends it: in the mod archive, in Beta 1.7.3 (through Calamus gen2 intermediary),
 * in the bridge's relocated API, or in the JDK or the game's libraries. Anything else is a problem,
 * one line {@code <code>\t<class>\t<message>}:
 *
 * <ul>
 *   <li>{@code bridge125.missing-class}: a 1.2.5 game class Beta 1.7.3 does not have;
 *   <li>{@code bridge125.missing-member}: a 1.2.5 member Beta 1.7.3 does not have;
 *   <li>{@code bridge125.unbridged}: a ModLoader API member the bridge does not provide yet;
 *   <li>{@code bridge125.library}: a class that is none of the above (the Forge 1.2.5 API, another mod).
 * </ul>
 */
final class ReferenceCheck extends ClassVisitor {
    private final Era125Names names;
    private final Function<String, byte[]> game;
    private final Function<String, byte[]> api;
    private final SortedSet<String> problems;
    private final RuntimeMembers runtime;
    private String self;

    ReferenceCheck(Era125Names names, Function<String, byte[]> game, Function<String, byte[]> api,
            SortedSet<String> problems) {
        super(Opcodes.ASM9);
        this.names = names;
        this.game = game;
        this.api = api;
        this.runtime = new RuntimeMembers(game, api);
        this.problems = problems;
    }

    @Override
    public void visit(int version, int access, String name, String signature, String superName, String[] interfaces) {
        self = name;
        if (superName != null) {
            type(superName);
        }
        for (String parent : interfaces) {
            type(parent);
        }
    }

    @Override
    public FieldVisitor visitField(int access, String name, String desc, String signature, Object value) {
        desc(desc);
        return new FieldVisitor(Opcodes.ASM9) {
            /** A ModLoader or Forge annotation the bridge acts on ({@code SidedProxy}), else refused. */
            @Override
            public org.objectweb.asm.AnnotationVisitor visitAnnotation(String annotation, boolean visible) {
                String type = Type.getType(annotation).getInternalName();
                if (Api125.of(type) != null) {
                    type(type);
                }
                return null;
            }
        };
    }

    @Override
    public MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] exceptions) {
        desc(desc);
        if (Era125Members.forgeHook(names, self, name, desc) && gameAncestor(self, 0)
                && !Era125Members.tickGuarded(names, self, name, desc)
                && !ForgeSites.hooked(names, self, name + desc) && !CartMembers.hooked(names, self, name + desc)) {
            problems.add("bridge125.unhooked\t" + self + "\toverrides the Forge 1.2.5 hook " + name + desc
                    + ", which Beta 1.7.3 never calls and the 1.2.5 bridge does not call yet");
        }
        if ((access & (Opcodes.ACC_STATIC | Opcodes.ACC_PRIVATE)) == 0 && !name.startsWith("<")) {
            deadOverride(name, desc);
        }
        guards = new CatchGuards();
        return new MethodVisitor(Opcodes.ASM9) {
            @Override
            public void visitLabel(org.objectweb.asm.Label label) {
                guards.reached(label);
            }

            @Override
            public void visitTypeInsn(int opcode, String type) {
                type(type);
            }

            @Override
            public void visitFieldInsn(int opcode, String owner, String member, String fieldDesc) {
                member(opcode, owner, member, fieldDesc, false);
            }

            @Override
            public void visitMethodInsn(int opcode, String owner, String member, String methodDesc, boolean itf) {
                member(opcode, owner, member, methodDesc, true);
            }

            @Override
            public void visitLdcInsn(Object value) {
                if (value instanceof Type) {
                    desc(((Type) value).getDescriptor());
                }
            }

            @Override
            public void visitMultiANewArrayInsn(String arrayDesc, int dimensions) {
                desc(arrayDesc);
            }

            @Override
            public void visitTryCatchBlock(org.objectweb.asm.Label start, org.objectweb.asm.Label end,
                    org.objectweb.asm.Label handler, String type) {
                if (type != null) {
                    type(type);
                }
                guards.tried(start, end, type);
            }

            @Override
            public void visitInvokeDynamicInsn(String member, String indyDesc, Handle bootstrap, Object... args) {
                problems.add("bridge125.library\t" + self + "\tuses invokedynamic, which no 1.2.5 mod was built with");
            }
        };
    }

    /** The code of the method being checked that catches a missing class. */
    private CatchGuards guards = new CatchGuards();

    private void desc(String desc) {
        Era125Names.remapDesc(desc, n -> {
            type(n);
            return n;
        });
    }

    /** Whether a class (or an array's element class) is reachable; reports it when not. */
    private boolean type(String name) {
        String element = name.startsWith("[") ? Type.getType(name).getElementType().getInternalName() : name;
        if (name.startsWith("[") && Type.getType(name).getElementType().getSort() != Type.OBJECT
                || names.inArchive(element) || runtime.platform(element) != null
                || element.startsWith(Api125.ROOT) && api.apply(element) != null) {
            return true;
        }
        String relocated = Api125.of(element);
        if (relocated != null) {
            if (api.apply(relocated) != null) {
                return true;
            }
            problems.add("bridge125.unbridged\t" + self + "\tnames the 1.2.5 API class " + element
                    + ", which the 1.2.5 bridge does not provide yet");
            return false;
        }
        String inter = names.intermediary(element);
        if (inter != null && game.apply(names.runtimeClass(element)) != null) {
            return true;
        }
        if (inter != null || !guards.inside()) {
            problems.add(inter != null
                    ? "bridge125.missing-class\t" + self + "\tnames the 1.2.5 class " + element + " (" + inter
                            + "), which Beta 1.7.3 does not have"
                    : "bridge125.library\t" + self + "\tnames " + element
                            + ", which is not in the mod archive, the game, the bridge's API, the JDK or the game's"
                            + " libraries");
        }
        return false;
    }


    /**
     * A mod method overriding a 1.2.5 game method Beta lacks (its 1.2.5 signature): the game would call
     * it in 1.2.5 and never does on Beta, unless the bridge's helper for that member calls it.
     */
    private void deadOverride(String name, String desc) {
        Era125Names.Member m = names.resolve(self, name, desc, true);
        String[] target = m == null || m.translated ? null : names.runtime(m, true);
        if (target == null || runtime.has(target[0], target[1], target[2], true, 0)
                || OverrideAdapters.covered(names, self, name, desc)) {
            return;
        }
        problems.add("bridge125.unhooked\t" + self + "\toverrides the 1.2.5 method " + name + desc + " (" + m.owner
                + "." + m.name + "), which Beta 1.7.3 does not have, so the game never calls it");
    }

    /** Whether a class has a game class among its parents (1.2.5 names). */
    private boolean gameAncestor(String name, int depth) {
        for (String parent : names.parents(name)) {
            if (names.intermediary(parent) != null && !names.inArchive(parent) || depth < 64
                    && gameAncestor(parent, depth + 1)) {
                return true;
            }
        }
        return false;
    }

    private void member(int opcode, String owner, String name, String desc, boolean method) {
        if (owner.equals(Era125Members.PART) && name.equals("<init>")) { // built as the bridge's 1.2.5 part
            desc(desc);
            if (!RuntimeMembers.declares(api.apply(Era125Members.PIECE), name, names.runtimeDesc(desc), true)) {
                problems.add("bridge125.unbridged\t" + self + "\tbuilds a 1.2.5 model part with " + desc
                        + ", which the 1.2.5 bridge does not provide yet");
            }
            return;
        }
        if (name.equals("<init>") && Ctors.shaped(owner, desc)) { // built with Beta's constructor
            String[] helper = Ctors.helper(owner, desc);
            String helperDesc = names.runtimeDesc(helper[2]);
            if (type(owner) && (!RuntimeMembers.declares(api.apply(helper[0]), helper[1], helperDesc, true)
                    || !exists(owner, name, helper[3], true))) {
                problems.add("bridge125.unbridged\t" + self + "\tbuilds " + owner + desc + " with Beta's "
                        + helper[3] + ", which is missing");
            }
            return;
        }
        boolean known = type(owner);
        desc(desc);
        String shown = owner + "." + name + (method ? desc : " " + desc);
        String[] helper = Era125Members.redirect(names, opcode, owner, name, desc);
        if (!known || exists(owner, name, desc, method)) {
            // a member private on Beta is opened in its game class (PrivateReach), but for a direct call
            if (known && helper == null && opcode == Opcodes.INVOKESPECIAL && privateOnBeta(owner, name, desc, method)) {
                problems.add("bridge125.missing-member\t" + self + "\tuses the 1.2.5 member " + shown
                        + ", which is private on Beta 1.7.3");
            }
            return;
        }
        if (helper != null) {
            String target = names.runtimeDesc(Era125Members.helperDesc(names, helper[2], desc, opcode));
            if (!RuntimeMembers.declares(api.apply(helper[0]), helper[1], target, true)) {
                problems.add("bridge125.unbridged\t" + self + "\tuses the 1.2.5 member " + shown + ", whose bridge "
                        + helper[0] + "." + helper[1] + target + " is missing");
            }
            return;
        }
        Era125Names.Member m = names.resolve(owner, name, desc, method);
        if (opcode == Opcodes.GETSTATIC && names.holder(owner, name, desc) != null
                || m == null && names.intermediary(owner) == null && names.inArchive(owner)) {
            return; // a 1.2.5-only constant built by its holder (Content125), or a member a 1.2.5 archive's own class
            // lacks (the copy of a shared API another archive brings, which ModLoader 1.2.5's class loader picks as the
            // bridge does): the JVM fails the call only if it runs, there too
        }
        if (Api125.of(owner) != null) {
            problems.add("bridge125.unbridged\t" + self + "\tcalls the 1.2.5 API " + shown
                    + ", which the 1.2.5 bridge does not provide yet");
            return;
        }
        problems.add("bridge125.missing-member\t" + self + "\tuses the 1.2.5 member " + shown
                + (m == null ? "" : " (" + m.owner + "." + m.name + ")") + ", which Beta 1.7.3 does not have");
    }

    /** Whether a game member another class names is private on Beta, so the call would fail when run. */
    private boolean privateOnBeta(String owner, String name, String desc, boolean method) {
        if (owner.startsWith("[") || names.inArchive(owner) && method || name.startsWith("<")) {
            return false;
        }
        Era125Names.Member m = names.resolve(owner, name, desc, method);
        if (m == null && names.inArchive(owner)) {
            return false; // the mod's own field; a game field it inherits (ItemTool's) is checked as the game's
        }
        String[] target = m != null ? names.runtime(m, method)
                : new String[] {names.runtimeClass(owner), name, names.runtimeDesc(desc)};
        return !target[0].equals(names.runtimeClass(self))
                && runtime.isPrivate(target[0], target[1], target[2], method, 0);
    }

    private boolean exists(String owner, String name, String desc, boolean method) {
        if (owner.startsWith("[")) {
            return runtime.has("java/lang/Object", name, names.runtimeDesc(desc), method, 0); // an array's clone()
        }
        if (names.inArchive(owner)) {
            if (RuntimeMembers.declares(names.archiveBytes(owner), name, desc, method)) {
                return true;
            }
            if (name.equals("<init>")) {
                return false;
            }
            for (String parent : names.parents(owner)) {
                if (exists(parent, name, desc, method)) {
                    return true;
                }
            }
            return false;
        }
        Era125Names.Member m = name.startsWith("<") ? null : names.resolve(owner, name, desc, method);
        String[] target = m != null ? names.runtime(m, method)
                : new String[] {names.runtimeClass(owner), name, names.runtimeDesc(desc)};
        return name.equals("<init>") ? RuntimeMembers.declares(runtime.bytes(target[0]), name, target[2], true)
                : runtime.has(target[0], target[1], target[2], method, 0);
    }
}
