package lazuria.mods.bridge125.translate;

import java.util.Set;
import java.util.SortedSet;
import java.util.TreeSet;
import java.util.function.Function;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * A class translated out of the player's 1.2.5 JAR is loaded when a mod names it, as Forge 1.2.5 loads
 * it, even when Beta lacks part of what it uses ({@code EntityDragon}'s mob AI, a biome's decorator).
 * What it lacks stops the game where it runs, naming it, before the instruction that names it: a 1.2.5
 * mod that only tests for such a class ({@code instanceof EntityDragon}) or uses its other members runs
 * as in 1.2.5. A class with an override of a 1.2.5 method Beta never calls stops in each constructor:
 * none of it is ever built, so none runs without that method. A 1.2.5-only biome (the jungle, which RedPower
 * World compares the biome at a place with) is built: Beta's worlds never hold one, so Beta never asks it.
 * The checks are {@link ReferenceCheck}'s, asked one instruction at a time.
 */
final class Stops125 extends ClassVisitor {
    /** The bridge's helper that stops the game with a message. */
    static final String STOP = Api125.ROOT + "era/Vanilla";
    private final Era125Names names;
    private final Function<String, byte[]> game;
    private final Function<String, byte[]> api;
    private final Set<String> never;
    private final SortedSet<String> lacking = new TreeSet<>();
    private String self;
    /** The reference check's view of one instruction at a time, of this class. */
    private MethodVisitor probe;

    /** @param never the class's overrides Beta never calls ({@code bridge125.unhooked} findings), by message */
    Stops125(ClassVisitor next, Era125Names names, Function<String, byte[]> game, Function<String, byte[]> api,
            Set<String> never) {
        super(Opcodes.ASM9, next);
        this.names = names;
        this.game = game;
        this.api = api;
        this.never = never;
    }

    /** This check in front of {@code next}. */
    Stops125 into(ClassVisitor next) {
        cv = next;
        return this;
    }

    @Override
    public void visit(int version, int access, String name, String signature, String superName, String[] interfaces) {
        self = name;
        ReferenceCheck check = new ReferenceCheck(names, game, api, lacking);
        check.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC, name, null, "java/lang/Object", new String[0]);
        probe = check.visitMethod(Opcodes.ACC_STATIC, "<probe>", "()V", null, null);
        super.visit(version, access, name, signature, superName, interfaces);
    }

    @Override
    public MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] exceptions) {
        MethodVisitor next = super.visitMethod(access, name, desc, signature, exceptions);
        boolean built = name.equals("<init>") && !never.isEmpty();
        return new MethodVisitor(Opcodes.ASM9, next) {
            @Override
            public void visitCode() {
                super.visitCode();
                if (built) {
                    stop(never.iterator().next());
                }
            }

            @Override
            public void visitMethodInsn(int opcode, String owner, String member, String mdesc, boolean itf) {
                boolean stopped = stopIfLacking(check -> check.visitMethodInsn(opcode, owner, member, mdesc, itf));
                // never run once stopped; a holder's copy of 1.2.5's private call of another class would fail the
                // verifier as a nonvirtual call
                boolean special = opcode == Opcodes.INVOKESPECIAL && !member.equals("<init>") && !owner.equals(self);
                super.visitMethodInsn(stopped && special ? Opcodes.INVOKEVIRTUAL : opcode, owner, member, mdesc, itf);
            }

            @Override
            public void visitFieldInsn(int opcode, String owner, String member, String fdesc) {
                stopIfLacking(check -> check.visitFieldInsn(opcode, owner, member, fdesc));
                super.visitFieldInsn(opcode, owner, member, fdesc);
            }

            @Override
            public void visitTypeInsn(int opcode, String type) {
                stopIfLacking(check -> check.visitTypeInsn(opcode, type));
                super.visitTypeInsn(opcode, type);
            }

            /** Asks the reference check about one instruction; what it lacks becomes a stop before it. */
            private boolean stopIfLacking(java.util.function.Consumer<MethodVisitor> instruction) {
                lacking.clear();
                instruction.accept(probe);
                if (!lacking.isEmpty()) {
                    stop(lacking.first().split("\t", 3)[2]);
                }
                return !lacking.isEmpty();
            }

            private void stop(String why) {
                super.visitLdcInsn("the 1.2.5 class " + self + " " + why);
                super.visitMethodInsn(Opcodes.INVOKESTATIC, STOP, "stop", "(Ljava/lang/String;)V", false);
            }

            @Override
            public void visitMaxs(int stack, int locals) {
                super.visitMaxs(stack + 1, locals);
            }
        };
    }
}
