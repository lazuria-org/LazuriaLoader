package lazuria.mods.bridge125.sites;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Function;
import lazuria.api.AdapterContext;
import lazuria.api.ClassTransform;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.FieldVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;

/**
 * Game members a translated 1.2.5 class reaches that Beta keeps private (rule {@code bridge125.private-reach}).
 * 1.2.5 opened some of Beta's members (the creeper's fuse direction is 1.2.5's public {@code getCreeperState()},
 * Beta's private {@code getFuseDirection()}), and a mod built on them called them: Thaumcraft's tainted creeper
 * stopped the game on {@code IllegalAccessError} at its first tick. Each such member a translated class calls or
 * reads, found through its class's parents up to the game class that declares it, is made public in that class by a
 * {@code PATCH}; a member no 1.2.5 class reaches keeps Beta's access, and a game without 1.2.5 mods gets none.
 */
public final class PrivateReach implements ClassTransform {
    /** Game class (runtime name) to the members ({@code name desc}) made public. */
    private final Map<String, Set<String>> open;

    public PrivateReach(Map<String, Set<String>> open) {
        this.open = open;
    }

    /** Finds the private game members the translated classes reach and registers the patch that opens them. */
    public static void register(AdapterContext context, Collection<Map<String, byte[]>> translated) {
        Map<String, byte[]> mine = new HashMap<>();
        translated.forEach(entries -> entries.forEach((entry, bytes) -> {
            if (entry.endsWith(".class")) {
                mine.put(entry.substring(0, entry.length() - 6), bytes);
            }
        }));
        Map<String, Set<String>> open = find(mine, context::gameClassBytes);
        if (!open.isEmpty()) {
            context.transforms().register("era125-private-reach", Phase.PATCH, 0, Scope.GAME, open.keySet(),
                    new PrivateReach(open));
            context.diagnostics().log(lazuria.api.Severity.INFO, "bridge125.private-reach: " + open);
        }
    }

    /** The private game members each class of {@code mine} reaches, by the game class that declares them. */
    public static Map<String, Set<String>> find(Map<String, byte[]> mine, Function<String, byte[]> game) {
        Map<String, Set<String>> out = new TreeMap<>();
        Map<String, ClassNode> nodes = new HashMap<>();
        for (byte[] bytes : mine.values()) {
            new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9) {
                @Override
                public MethodVisitor visitMethod(int access, String name, String desc, String sig, String[] ex) {
                    return new MethodVisitor(Opcodes.ASM9) {
                        @Override
                        public void visitMethodInsn(int op, String owner, String member, String type, boolean itf) {
                            if (op != Opcodes.INVOKESPECIAL) { // a direct call keeps the member's access it relies on
                                reach(owner, member + " " + type, true, mine, game, nodes, out);
                            }
                        }

                        @Override
                        public void visitFieldInsn(int op, String owner, String member, String type) {
                            reach(owner, member + " " + type, false, mine, game, nodes, out);
                        }
                    };
                }
            }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        }
        return out;
    }

    private static void reach(String owner, String member, boolean method, Map<String, byte[]> mine,
            Function<String, byte[]> game, Map<String, ClassNode> nodes, Map<String, Set<String>> out) {
        if (member.startsWith("<")) {
            return;
        }
        for (String type = owner; type != null && !type.startsWith("java/"); ) {
            boolean ours = mine.containsKey(type);
            ClassNode node = nodes.computeIfAbsent(type, t -> read(ours ? mine.get(t) : game.apply(t)));
            if (node == null) {
                return;
            }
            Integer access = declared(node, member, method);
            if (access != null) {
                if (!ours && (access & Opcodes.ACC_PRIVATE) != 0) {
                    out.computeIfAbsent(type, k -> new TreeSet<>()).add(member);
                }
                return;
            }
            type = node.superName;
        }
    }

    private static ClassNode read(byte[] bytes) {
        if (bytes == null) {
            return null;
        }
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, ClassReader.SKIP_CODE);
        return node;
    }

    private static Integer declared(ClassNode node, String member, boolean method) {
        if (method) {
            return node.methods.stream().filter(m -> member.equals(m.name + " " + m.desc)).map(m -> m.access)
                    .findFirst().orElse(null);
        }
        return node.fields.stream().filter(f -> member.equals(f.name + " " + f.desc)).map(f -> f.access)
                .findFirst().orElse(null);
    }

    /** A private member becomes public; its other flags stay. */
    private static int opened(int access) {
        return (access & ~Opcodes.ACC_PRIVATE) | Opcodes.ACC_PUBLIC;
    }

    @Override
    public byte[] transform(String name, byte[] bytes) {
        Set<String> members = open.get(name);
        if (members == null) {
            return bytes;
        }
        ClassWriter writer = new ClassWriter(0);
        new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9, writer) {
            @Override
            public MethodVisitor visitMethod(int access, String n, String d, String sig, String[] ex) {
                return super.visitMethod(members.contains(n + " " + d) ? opened(access) : access, n, d, sig, ex);
            }

            @Override
            public FieldVisitor visitField(int access, String n, String d, String sig, Object value) {
                return super.visitField(members.contains(n + " " + d) ? opened(access) : access, n, d, sig, value);
            }
        }, 0);
        return writer.toByteArray();
    }
}
