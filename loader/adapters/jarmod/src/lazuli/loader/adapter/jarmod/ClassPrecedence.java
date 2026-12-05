package lazuli.loader.adapter.jarmod;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;
import java.util.function.Predicate;
import lazuli.loader.spi.Archive;

/**
 * Which copy of each class and resource a jar-mod instance loads, in official names:
 * <ul>
 * <li>jar-mods merge into the game JAR in install order; a later copy replaces an earlier one
 * (MultiMC's jar-mod semantics);</li>
 * <li>a class in exactly one {@code mods/} archive beats the merged copy, or the game's own
 * class (the jar-mod agent's priority class path);</li>
 * <li>a class in two or more {@code mods/} archives keeps the merged copy when there is one.</li>
 * </ul>
 */
final class ClassPrecedence {
    /** One winning copy. */
    static final class Copy {
        final String source;
        final byte[] bytes;

        Copy(String source, byte[] bytes) {
            this.source = source;
            this.bytes = bytes;
        }
    }

    final TreeMap<String, Copy> winners = new TreeMap<>();
    /** Classes several {@code mods/} archives contain, with no jar-mod copy: {@code class archive...}. */
    final List<String> ambiguous = new ArrayList<>();

    /**
     * @param jarMods jar-mod archives in install order
     * @param mods {@code mods/} archives in discovery order, or empty when the mods priority is off
     * @param gameClass whether an official class name is one of the game's own classes
     */
    ClassPrecedence(List<Archive> jarMods, List<Archive> mods, Predicate<String> gameClass) throws IOException {
        for (Archive archive : jarMods) {
            for (String entry : archive.entries()) {
                if (!entry.startsWith("META-INF/")) {
                    winners.put(entry, new Copy(archive.fileName(), archive.read(entry)));
                }
            }
        }
        TreeMap<String, List<Archive>> modCopies = new TreeMap<>();
        for (Archive archive : mods) {
            for (String entry : archive.entries()) {
                if (entry.endsWith(".class") && !entry.startsWith("META-INF/")) {
                    modCopies.computeIfAbsent(entry, k -> new ArrayList<>()).add(archive);
                }
            }
        }
        for (String key : modCopies.navigableKeySet()) {
            List<Archive> owners = modCopies.get(key);
            if (owners.size() == 1) {
                String name = key.substring(0, key.length() - 6);
                if (winners.containsKey(key) || gameClass.test(name)) {
                    Archive only = owners.get(0);
                    winners.put(key, new Copy(only.fileName(), only.read(key)));
                }
            } else if (!winners.containsKey(key)) {
                StringBuilder line = new StringBuilder(key);
                for (Archive owner : owners) {
                    line.append(' ').append(owner.fileName());
                }
                ambiguous.add(line.toString());
            }
        }
    }
}
