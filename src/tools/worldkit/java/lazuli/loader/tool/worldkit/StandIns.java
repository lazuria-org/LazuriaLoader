package lazuli.loader.tool.worldkit;

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;
import org.objectweb.asm.tree.analysis.Analyzer;
import org.objectweb.asm.tree.analysis.AnalyzerException;
import org.objectweb.asm.tree.analysis.SourceInterpreter;
import org.objectweb.asm.tree.analysis.SourceValue;

/**
 * Entities a mod only draws through, never puts in a world. The game hands an entity renderer the
 * entity's place relative to the camera; a renderer that draws but never reads that place draws its
 * model at whatever origin its caller set up. Mods use such an entity as a stand-in: a block entity
 * renderer moves to its block, builds the entity by name and draws it there. Put in a world, the world
 * renderer draws it at the camera (on the player's head, over the first-person view), in single player
 * as in multiplayer. Anything the analysis cannot read counts as drawn in place.
 */
public final class StandIns {
    private static final int DEPTH = 4;

    private StandIns() {
    }

    /**
     * True when {@code renderer}'s entity render method ({@code (ENTITY, double x, double y, double z, float,
     * float)}, the most derived one) draws, calling out of its class, and never reads x, y or z, directly or
     * through methods of its own class, nor any double field of another class (an entity's or the camera's place).
     */
    public static boolean drawnAwayFromItsPlace(Class<?> renderer, Class<?> entity) {
        for (Class<?> c = renderer; c != null && c != Object.class; c = c.getSuperclass()) {
            for (Method m : c.getDeclaredMethods()) {
                if (!Modifier.isAbstract(m.getModifiers()) && Arrays.equals(m.getParameterTypes(),
                        new Class<?>[] {entity, double.class, double.class, double.class, float.class, float.class})) {
                    return standIn(c, m.getName(), Type.getMethodDescriptor(m));
                }
            }
        }
        return false;
    }

    private static boolean standIn(Class<?> owner, String name, String desc) {
        ClassNode node = read(owner);
        if (node == null) {
            return false;
        }
        Reads reads = new Reads(node);
        return reads.method(name, desc, new HashSet<>(Arrays.asList(2, 4, 6)), 0) && reads.draws && !reads.placed;
    }

    private static ClassNode read(Class<?> type) {
        ClassLoader loader = type.getClassLoader() == null ? ClassLoader.getSystemClassLoader() : type.getClassLoader();
        try (InputStream in = loader.getResourceAsStream(type.getName().replace('.', '/') + ".class")) {
            if (in == null) {
                return null;
            }
            ClassNode node = new ClassNode();
            new ClassReader(in).accept(node, ClassReader.SKIP_FRAMES);
            return node;
        } catch (IOException error) {
            return null;
        }
    }

    /** What one class's methods do with the position they are given, followed into the class's own methods. */
    private static final class Reads {
        private final ClassNode node;
        private final Set<String> seen = new HashSet<>();
        boolean draws;
        boolean placed;

        Reads(ClassNode node) {
            this.node = node;
        }

        /** Follows {@code slots} (the position's locals) through the method; false when it cannot be read. */
        boolean method(String name, String desc, Set<Integer> slots, int depth) {
            MethodNode m = find(name, desc);
            if (m == null || depth > DEPTH) {
                placed = true;
                return m != null;
            }
            if (!seen.add(name + desc + slots)) {
                return true;
            }
            Uses uses = new Uses(slots);
            try {
                new Analyzer<>(uses).analyze(node.name, m);
            } catch (AnalyzerException error) {
                placed = true;
                return false;
            }
            for (AbstractInsnNode insn : m.instructions) {
                if (insn instanceof MethodInsnNode && !((MethodInsnNode) insn).owner.equals(node.name)) {
                    draws = true;
                } else if (insn instanceof FieldInsnNode && insn.getOpcode() != Opcodes.PUTFIELD
                        && insn.getOpcode() != Opcodes.PUTSTATIC && ((FieldInsnNode) insn).desc.equals("D")
                        && !((FieldInsnNode) insn).owner.equals(node.name)) {
                    placed = true;
                }
            }
            for (AbstractInsnNode consumer : uses.consumers) {
                // the call first: following it may set placed, which a compound assignment would overwrite
                boolean ignored = follow(consumer, uses, depth);
                placed = placed || !ignored;
            }
            return true;
        }

        /** True when a consumer only hands the position to its own class, which then ignores it. */
        private boolean follow(AbstractInsnNode consumer, Uses uses, int depth) {
            if (!(consumer instanceof MethodInsnNode) || !((MethodInsnNode) consumer).owner.equals(node.name)) {
                return false;
            }
            MethodInsnNode call = (MethodInsnNode) consumer;
            boolean isStatic = call.getOpcode() == Opcodes.INVOKESTATIC;
            Type[] args = Type.getArgumentTypes(call.desc);
            Set<Integer> passed = new HashSet<>();
            int slot = isStatic ? 0 : 1;
            for (int i = 0; i < args.length; i++) {
                if (uses.arguments.contains(Arrays.asList(consumer, i + (isStatic ? 0 : 1)))) {
                    passed.add(slot);
                }
                slot += args[i].getSize();
            }
            return method(call.name, call.desc, passed, depth + 1);
        }

        private MethodNode find(String name, String desc) {
            for (MethodNode m : node.methods) {
                if (m.name.equals(name) && m.desc.equals(desc) && (m.access & Opcodes.ACC_ABSTRACT) == 0) {
                    return m;
                }
            }
            return null;
        }
    }

    /** Records every instruction that consumes a value loaded from one of the followed locals. */
    private static final class Uses extends SourceInterpreter {
        private final Set<Integer> slots;
        final Set<AbstractInsnNode> consumers = new HashSet<>();
        final Set<List<Object>> arguments = new HashSet<>();

        Uses(Set<Integer> slots) {
            super(Opcodes.ASM9);
            this.slots = slots;
        }

        private boolean loaded(SourceValue value) {
            for (AbstractInsnNode insn : value.insns) {
                if (insn instanceof VarInsnNode && insn.getOpcode() == Opcodes.DLOAD
                        && slots.contains(((VarInsnNode) insn).var)) {
                    return true;
                }
            }
            return false;
        }

        private void consumed(AbstractInsnNode insn, SourceValue value, int index) {
            if (loaded(value)) {
                consumers.add(insn);
                arguments.add(Arrays.asList(insn, index));
            }
        }

        @Override
        public SourceValue copyOperation(AbstractInsnNode insn, SourceValue value) {
            if (insn.getOpcode() < Opcodes.ILOAD || insn.getOpcode() > Opcodes.ALOAD) {
                consumed(insn, value, 0);
            }
            return super.copyOperation(insn, value);
        }

        @Override
        public SourceValue unaryOperation(AbstractInsnNode insn, SourceValue value) {
            consumed(insn, value, 0);
            return super.unaryOperation(insn, value);
        }

        @Override
        public SourceValue binaryOperation(AbstractInsnNode insn, SourceValue a, SourceValue b) {
            consumed(insn, a, 0);
            consumed(insn, b, 1);
            return super.binaryOperation(insn, a, b);
        }

        @Override
        public SourceValue ternaryOperation(AbstractInsnNode insn, SourceValue a, SourceValue b, SourceValue c) {
            consumed(insn, a, 0);
            consumed(insn, b, 1);
            consumed(insn, c, 2);
            return super.ternaryOperation(insn, a, b, c);
        }

        @Override
        public SourceValue naryOperation(AbstractInsnNode insn, List<? extends SourceValue> values) {
            for (int i = 0; i < values.size(); i++) {
                consumed(insn, values.get(i), i);
            }
            return super.naryOperation(insn, values);
        }

        @Override
        public void returnOperation(AbstractInsnNode insn, SourceValue value, SourceValue expected) {
            consumed(insn, value, 0);
        }
    }
}
