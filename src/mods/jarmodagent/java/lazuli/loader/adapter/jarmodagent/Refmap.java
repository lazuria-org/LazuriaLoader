package lazuli.loader.adapter.jarmodagent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * A Mixin-style refmap ({@code {"mappings": {"transformer/Class": {"reference": "mapped"}}}}):
 * the strings a transformer's annotations name, as written in the transformer's source names, and
 * what they are in the game's names. Applying it rewrites every annotation string of a
 * transformer class that the refmap lists for that class.
 */
final class Refmap {
    private final Map<String, Map<String, String>> byClass = new HashMap<>();

    /** Adds one refmap file's {@code mappings}; a later file's entry for the same reference wins. */
    @SuppressWarnings("unchecked")
    void add(String json) {
        Object root = new Json(json).value();
        Object mappings = root instanceof Map ? ((Map<String, Object>) root).get("mappings") : null;
        if (!(mappings instanceof Map)) {
            throw new IllegalArgumentException("a refmap has no \"mappings\" object");
        }
        for (Map.Entry<String, Object> owner : ((Map<String, Object>) mappings).entrySet()) {
            Map<String, String> into = byClass.computeIfAbsent(owner.getKey(), k -> new HashMap<>());
            for (Map.Entry<String, Object> entry : ((Map<String, Object>) owner.getValue()).entrySet()) {
                into.put(entry.getKey(), (String) entry.getValue());
            }
        }
    }

    /** The class file with its annotation strings mapped, or {@code null} when the refmap has nothing for it. */
    byte[] apply(byte[] bytes) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        Map<String, String> table = byClass.get(node.name);
        if (table == null) {
            return null;
        }
        int[] changed = {0};
        each(node.visibleAnnotations, table, changed);
        each(node.invisibleAnnotations, table, changed);
        for (MethodNode method : node.methods) {
            each(method.visibleAnnotations, table, changed);
            each(method.invisibleAnnotations, table, changed);
        }
        for (FieldNode field : node.fields) {
            each(field.visibleAnnotations, table, changed);
            each(field.invisibleAnnotations, table, changed);
        }
        if (changed[0] == 0) {
            return null;
        }
        ClassWriter writer = new ClassWriter(0);
        node.accept(writer);
        return writer.toByteArray();
    }

    private static void each(List<AnnotationNode> annotations, Map<String, String> table, int[] changed) {
        if (annotations != null) {
            for (AnnotationNode annotation : annotations) {
                values(annotation, table, changed);
            }
        }
    }

    private static void values(AnnotationNode annotation, Map<String, String> table, int[] changed) {
        if (annotation.values == null) {
            return;
        }
        for (int i = 1; i < annotation.values.size(); i += 2) {
            annotation.values.set(i, mapped(annotation.values.get(i), table, changed));
        }
    }

    private static Object mapped(Object value, Map<String, String> table, int[] changed) {
        if (value instanceof String && table.containsKey(value)) {
            changed[0]++;
            return table.get(value);
        }
        if (value instanceof AnnotationNode) {
            values((AnnotationNode) value, table, changed);
        } else if (value instanceof List) {
            List<Object> out = new ArrayList<>();
            for (Object element : (List<?>) value) {
                out.add(mapped(element, table, changed));
            }
            return out;
        }
        return value;
    }

    /** The JSON subset refmaps use: objects, arrays, strings, numbers, booleans and null. */
    private static final class Json {
        private final String text;
        private int at;

        Json(String text) {
            this.text = text;
        }

        Object value() {
            skip();
            char c = text.charAt(at);
            if (c == '{') {
                Map<String, Object> object = new java.util.LinkedHashMap<>();
                at++;
                for (skip(); text.charAt(at) != '}'; skip()) {
                    String key = string();
                    skip();
                    expect(':');
                    object.put(key, value());
                    skip();
                    if (text.charAt(at) == ',') {
                        at++;
                    }
                }
                at++;
                return object;
            }
            if (c == '[') {
                List<Object> array = new ArrayList<>();
                at++;
                for (skip(); text.charAt(at) != ']'; skip()) {
                    array.add(value());
                    skip();
                    if (text.charAt(at) == ',') {
                        at++;
                    }
                }
                at++;
                return array;
            }
            if (c == '"') {
                return string();
            }
            int start = at;
            while (at < text.length() && ",}] \t\r\n".indexOf(text.charAt(at)) < 0) {
                at++;
            }
            return text.substring(start, at);
        }

        private String string() {
            expect('"');
            StringBuilder out = new StringBuilder();
            for (char c = text.charAt(at++); c != '"'; c = text.charAt(at++)) {
                if (c != '\\') {
                    out.append(c);
                    continue;
                }
                char e = text.charAt(at++);
                if (e == 'u') {
                    out.append((char) Integer.parseInt(text.substring(at, at + 4), 16));
                    at += 4;
                } else {
                    out.append(e == 'n' ? '\n' : e == 't' ? '\t' : e == 'r' ? '\r' : e == 'b' ? '\b' : e == 'f' ? '\f' : e);
                }
            }
            return out.toString();
        }

        private void expect(char c) {
            if (text.charAt(at) != c) {
                throw new IllegalArgumentException("refmap JSON: expected '" + c + "' at " + at);
            }
            at++;
        }

        private void skip() {
            while (at < text.length() && Character.isWhitespace(text.charAt(at))) {
                at++;
            }
        }
    }
}
