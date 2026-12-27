package lazuria.mods.stationapi.compat.blocks;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import lazuria.mods.stationapi.compat.shape.Alignment;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * The block and item table widths StationAPI takes over. Its flattening mixins replace the game's width
 * constants (256 blocks, 32000 items, the 8-bit metadata shift of a block event) with the size its
 * registries give the tables, which grow with each id. A jar-mod that widened the same tables itself (Block
 * ID Expansion's 32000 blocks, a table's own length, Forge's 16-bit block event) leaves those mixins no
 * constant to replace. Where the copy's code matches the game's around a constant a StationAPI
 * {@code @ModifyConstant} or {@code @ModifyExpressionValue} replaces, and the copy puts another width there (a larger constant, or a table's
 * length), the copy gets the game's constant back: StationAPI's mixin then sets the width for both owners.
 */
public final class WidthSites {
    private static final String MIXIN = "Lorg/spongepowered/asm/mixin/Mixin;";
    private static final String MODIFY_CONSTANT = "Lorg/spongepowered/asm/mixin/injection/ModifyConstant;";
    private static final String MODIFY_EXPRESSION = "Lcom/llamalad7/mixinextras/injector/ModifyExpressionValue;";

    /** Target class, then method name, then the constants StationAPI replaces there. */
    private final Map<String, Map<String, Set<Integer>>> sites = new HashMap<>();

    /** The {@code @ModifyConstant} sites of the bridged archives in {@code folder} and the archives they nest. */
    public static WidthSites scan(Path folder) throws IOException {
        WidthSites out = new WidthSites();
        if (folder == null || !Files.isDirectory(folder)) {
            return out;
        }
        try (DirectoryStream<Path> jars = Files.newDirectoryStream(folder, "*.jar")) {
            for (Path jar : jars) {
                out.archive(Files.readAllBytes(jar));
            }
        }
        return out;
    }

    private void archive(byte[] bytes) throws IOException {
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(bytes))) {
            for (ZipEntry entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                String name = entry.getName();
                if (name.endsWith(".class") || name.startsWith("META-INF/jars/") && name.endsWith(".jar")) {
                    byte[] content = drain(zip);
                    if (name.endsWith(".jar")) {
                        archive(content);
                    } else if (contains(content, MODIFY_CONSTANT) || contains(content, MODIFY_EXPRESSION)) {
                        mixin(content);
                    }
                }
            }
        }
    }

    private void mixin(byte[] bytes) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, ClassReader.SKIP_CODE);
        List<String> targets = new java.util.ArrayList<>();
        for (AnnotationNode annotation : annotations(node.invisibleAnnotations, node.visibleAnnotations)) {
            if (MIXIN.equals(annotation.desc)) {
                for (Object value : values(annotation, "value")) {
                    targets.add(((Type) value).getInternalName());
                }
                for (Object value : values(annotation, "targets")) {
                    targets.add(((String) value).replace('.', '/'));
                }
            }
        }
        for (MethodNode method : node.methods) {
            for (AnnotationNode annotation : annotations(method.invisibleAnnotations, method.visibleAnnotations)) {
                for (Integer value : constants(annotation)) {
                    for (Object target : values(annotation, "method")) {
                        String name = (String) target;
                        name = name.indexOf('(') >= 0 ? name.substring(0, name.indexOf('(')) : name;
                        for (String owner : targets) {
                            add(owner, name, value);
                        }
                    }
                }
            }
        }
    }

    /**
     * The int constants an injector replaces: a {@code @ModifyConstant}'s, or the {@code CONSTANT} points
     * of a MixinExtras {@code @ModifyExpressionValue}, which changes the value the constant gives.
     */
    private static List<Integer> constants(AnnotationNode annotation) {
        List<Integer> out = new java.util.ArrayList<>();
        if (MODIFY_CONSTANT.equals(annotation.desc)) {
            for (Object constant : values(annotation, "constant")) {
                for (Object value : values((AnnotationNode) constant, "intValue")) {
                    out.add((Integer) value);
                }
            }
        } else if (MODIFY_EXPRESSION.equals(annotation.desc)) {
            for (Object at : values(annotation, "at")) {
                if (values((AnnotationNode) at, "value").contains("CONSTANT")) {
                    for (Object arg : values((AnnotationNode) at, "args")) {
                        if (((String) arg).startsWith("intValue=")) {
                            out.add(Integer.valueOf(((String) arg).substring(9)));
                        }
                    }
                }
            }
        }
        return out;
    }

    /** A constant StationAPI replaces in a method (by name) of a game class. */
    public void add(String owner, String method, int width) {
        sites.computeIfAbsent(owner, k -> new HashMap<>()).computeIfAbsent(method, k -> new TreeSet<>()).add(width);
    }

    /** Gives the copy the game's width constants where StationAPI replaces them; returns how many. */
    public int restore(ClassNode copy, ClassNode game) {
        Map<String, Set<Integer>> byMethod = sites.get(copy.name);
        if (byMethod == null) {
            return 0;
        }
        int restored = 0;
        for (MethodNode method : copy.methods) {
            Set<Integer> widths = byMethod.get(method.name);
            MethodNode original = widths == null ? null : counterpart(game, method);
            if (original != null) {
                restored += restore(method, original, widths);
            }
        }
        return restored;
    }

    private static int restore(MethodNode method, MethodNode original, Set<Integer> widths) {
        List<AbstractInsnNode> left = Alignment.real(original);
        List<AbstractInsnNode> right = Alignment.real(method);
        int[] match = Alignment.match(left, right);
        if (match == null) {
            return 0;
        }
        int restored = 0;
        int lastLeft = -1;
        int lastRight = -1;
        for (int j = 0; j <= right.size(); j++) {
            if (j < right.size() && match[j] < 0) {
                continue;
            }
            int l = j < right.size() ? match[j] : left.size();
            Integer width = l - lastLeft == 2 ? intValue(left.get(lastLeft + 1)) : null;
            List<AbstractInsnNode> gap = right.subList(lastRight + 1, j);
            if (width != null && widths.contains(width) && widened(gap, width)) {
                method.instructions.insertBefore(gap.get(0), push(width));
                for (AbstractInsnNode insn : new java.util.ArrayList<>(gap)) {
                    method.instructions.remove(insn);
                }
                restored++;
            }
            lastLeft = l;
            lastRight = j;
        }
        return restored;
    }

    /** A larger constant in the game constant's place, or a table's length. */
    private static boolean widened(List<AbstractInsnNode> gap, int width) {
        if (gap.size() == 1) {
            Integer value = intValue(gap.get(0));
            return value != null && value > width;
        }
        return gap.size() == 2 && gap.get(0).getOpcode() == Opcodes.GETSTATIC
                && ((FieldInsnNode) gap.get(0)).desc.startsWith("[") && gap.get(1).getOpcode() == Opcodes.ARRAYLENGTH;
    }

    private static MethodNode counterpart(ClassNode game, MethodNode method) {
        for (MethodNode candidate : game.methods) {
            if (candidate.name.equals(method.name) && candidate.desc.equals(method.desc)) {
                return candidate;
            }
        }
        return null;
    }

    public static Integer intValue(AbstractInsnNode insn) {
        int op = insn.getOpcode();
        if (op >= Opcodes.ICONST_M1 && op <= Opcodes.ICONST_5) {
            return op - Opcodes.ICONST_0;
        }
        if (op == Opcodes.BIPUSH || op == Opcodes.SIPUSH) {
            return ((IntInsnNode) insn).operand;
        }
        return insn instanceof LdcInsnNode && ((LdcInsnNode) insn).cst instanceof Integer
                ? (Integer) ((LdcInsnNode) insn).cst : null;
    }

    private static AbstractInsnNode push(int value) {
        if (value >= -1 && value <= 5) {
            return new InsnNode(Opcodes.ICONST_0 + value);
        }
        if (value >= Byte.MIN_VALUE && value <= Byte.MAX_VALUE) {
            return new IntInsnNode(Opcodes.BIPUSH, value);
        }
        return value >= Short.MIN_VALUE && value <= Short.MAX_VALUE ? new IntInsnNode(Opcodes.SIPUSH, value)
                : new LdcInsnNode(value);
    }

    @SafeVarargs
    private static List<AnnotationNode> annotations(List<AnnotationNode>... lists) {
        List<AnnotationNode> out = new java.util.ArrayList<>();
        for (List<AnnotationNode> list : lists) {
            if (list != null) {
                out.addAll(list);
            }
        }
        return out;
    }

    /** An annotation value as a list (a single value is a list of one), empty when absent. */
    private static List<Object> values(AnnotationNode annotation, String key) {
        List<Object> out = new java.util.ArrayList<>();
        for (int i = 0; annotation.values != null && i + 1 < annotation.values.size(); i += 2) {
            if (key.equals(annotation.values.get(i))) {
                Object value = annotation.values.get(i + 1);
                if (value instanceof List) {
                    out.addAll((List<?>) value);
                } else {
                    out.add(value);
                }
            }
        }
        return out;
    }

    private static boolean contains(byte[] bytes, String text) {
        return new String(bytes, java.nio.charset.StandardCharsets.ISO_8859_1).contains(text);
    }

    private static byte[] drain(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[1 << 16];
        for (int n = in.read(buffer); n > 0; n = in.read(buffer)) {
            out.write(buffer, 0, n);
        }
        return out.toByteArray();
    }
}
