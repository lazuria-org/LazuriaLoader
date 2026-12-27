package lazuria.tests.accept.rendered.eye;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.zip.ZipFile;

/**
 * The game's classes and fields by their readable (Feather) names, whichever names it runs under: the two mapping
 * archives of the loader's build, official to intermediary and intermediary to named.
 */
final class EyeNames {
    private final Map<String, String> classes = new HashMap<>();
    /** {@code class.field} as the game runs it, to the readable field name. */
    private final Map<String, String> fields = new HashMap<>();

    /** {@code other}: another intermediary's archive (Babric's), or empty. */
    EyeNames(String official, String named, String other) throws IOException {
        read(named, "intermediary", "named", classes, fields);
        add(official, "clientOfficial", "intermediary");
        if (!other.isEmpty()) {
            add(other, "intermediary", "clientOfficial");
        }
    }

    /** More runtime names: {@code from}, through the {@code to} names already known. */
    private void add(String archive, String from, String to) throws IOException {
        Map<String, String> betweenClasses = new HashMap<>();
        Map<String, String> betweenFields = new HashMap<>();
        read(archive, from, to, betweenClasses, betweenFields);
        betweenClasses.forEach((name, known) -> classes.putIfAbsent(name, classes.getOrDefault(known, known)));
        betweenFields.forEach((name, known) -> {
            String type = betweenClasses.get(name.substring(0, name.lastIndexOf('.')));
            String found = fields.get(type + "." + known);
            if (found != null) {
                fields.putIfAbsent(name, found);
            }
        });
    }

    private static void read(String archive, String from, String to, Map<String, String> classes,
            Map<String, String> fields) throws IOException {
        try (ZipFile zip = new ZipFile(archive); BufferedReader in = new BufferedReader(new InputStreamReader(
                zip.getInputStream(zip.getEntry("mappings/mappings.tiny")), StandardCharsets.UTF_8))) {
            String[] head = in.readLine().split("\t");
            int source = column(head, from);
            int target = column(head, to);
            String type = "";
            for (String line = in.readLine(); line != null; line = in.readLine()) {
                String[] w = line.split("\t", -1);
                if (w[0].equals("c")) {
                    type = at(w, 1 + source).replace('/', '.');
                    classes.put(type, at(w, 1 + target).replace('/', '.'));
                } else if (w[0].isEmpty() && w.length > 1 && w[1].equals("f")) {
                    fields.put(type + "." + at(w, 3 + source), at(w, 3 + target));
                }
            }
        }
    }

    private static String at(String[] w, int i) {
        return i < w.length ? w[i] : "";
    }

    private static int column(String[] head, String name) {
        for (int i = 3; i < head.length; i++) {
            if (head[i].equals(name)) {
                return i - 3;
            }
        }
        throw new IllegalStateException("no column " + name + " in " + String.join(" ", head));
    }

    String readable(Class<?> type) {
        String name = classes.get(type.getName());
        return name == null || name.isEmpty() ? type.getName() : name;
    }

    /** The value of {@code owner}'s field of that readable name; {@code null} when it has none. */
    Object get(Object owner, String name) {
        for (Class<?> c = owner == null ? null : owner instanceof Class ? (Class<?>) owner : owner.getClass(); c != null; c = c.getSuperclass()) {
            for (Field field : c.getDeclaredFields()) {
                if (name.equals(fields.get(c.getName() + "." + field.getName())) || name.equals(field.getName())) {
                    try {
                        field.setAccessible(true);
                        return field.get(owner);
                    } catch (IllegalAccessException error) {
                        throw new IllegalStateException(error);
                    }
                }
            }
        }
        return null;
    }

    int number(Object owner, String name) {
        Object value = get(owner, name);
        return value instanceof Number ? ((Number) value).intValue() : 0;
    }
}
