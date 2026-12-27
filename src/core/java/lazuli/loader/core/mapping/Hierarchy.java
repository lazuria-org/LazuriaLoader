package lazuli.loader.core.mapping;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.UnaryOperator;
import org.objectweb.asm.ClassReader;

/**
 * Super class and interfaces of classes in one namespace, read lazily. A class no source knows has
 * no parents (the JDK classes, as far as remapping goes).
 */
public final class Hierarchy {
    /** The parents of one class. */
    public static final class Node {
        public final String superName;
        public final List<String> interfaces;

        public Node(String superName, List<String> interfaces) {
            this.superName = superName;
            this.interfaces = interfaces;
        }
    }

    /** Parents by internal name, or {@code null} when the source does not have the class. */
    public interface Source {
        Node node(String name);
    }

    private static final Node ROOT = new Node(null, Collections.<String>emptyList());

    private final List<Source> sources;
    private final Map<String, Node> nodes = new HashMap<>();

    public Hierarchy(List<Source> sources) {
        this.sources = sources;
    }

    public Node node(String name) {
        Node node = nodes.get(name);
        if (node == null) {
            node = ROOT;
            for (Source source : sources) {
                Node found = source.node(name);
                if (found != null) {
                    node = found;
                    break;
                }
            }
            nodes.put(name, node);
        }
        return node;
    }

    /** A source over class file bytes named in the hierarchy's own namespace. */
    public static Source bytes(Function<String, byte[]> classBytes) {
        return translated(classBytes, UnaryOperator.identity(), UnaryOperator.identity());
    }

    /**
     * A source over class files of another namespace: {@code in} renames a hierarchy name to the
     * bytes' namespace, {@code out} renames the parents back.
     */
    public static Source translated(Function<String, byte[]> classBytes, UnaryOperator<String> in,
            UnaryOperator<String> out) {
        return name -> {
            byte[] bytes = classBytes.apply(in.apply(name));
            if (bytes == null) {
                return null;
            }
            ClassReader reader = new ClassReader(bytes);
            List<String> interfaces = new ArrayList<>();
            for (String parent : reader.getInterfaces()) {
                interfaces.add(out.apply(parent));
            }
            String superName = reader.getSuperName();
            return new Node(superName == null ? null : out.apply(superName),
                    Collections.unmodifiableList(interfaces));
        };
    }
}
