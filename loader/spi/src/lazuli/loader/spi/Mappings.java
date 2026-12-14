package lazuli.loader.spi;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;

/**
 * Name translation between namespaces. Every host provides {@code official} (the side's
 * obfuscated names), {@code intermediary} (Calamus gen2) and its runtime namespace. Names without a
 * mapping are returned unchanged; member lookups walk the source namespace's class hierarchy.
 */
public interface Mappings {
    /** The namespace game classes are loaded under: {@code intermediary} on Ornithe. */
    String runtimeNamespace();

    /** Every known namespace, sorted. */
    List<String> namespaces();

    /** Maps an internal class name from {@code from} to the runtime namespace. */
    String mapClass(String from, String name);

    /** Maps a field, resolving {@code owner}'s hierarchy in {@code from}. */
    String mapField(String from, String owner, String name, String descriptor);

    /** Maps a method, resolving {@code owner}'s hierarchy in {@code from}. */
    String mapMethod(String from, String owner, String name, String descriptor);

    /** Maps every class name in a field or method descriptor. */
    String mapDescriptor(String from, String descriptor);

    /** Maps a runtime class name back to {@code to}, or returns it unchanged. */
    String unmapClass(String to, String runtimeName);

    /**
     * Remaps every class of an archive (and every resource a {@link RemapHook} rewrites) from
     * {@code from} to the runtime namespace. The result is cached by SHA-256 under the cache dir.
     */
    Archive remap(Archive archive, String from) throws IOException;

    /** Adds a Tiny v2 mapping between two namespaces, one of which must be known already. */
    void addTiny(InputStream tinyV2, String from, String to) throws IOException;

    /** Adds a hook run while remapping archives from {@code from}, in registration order. */
    void addRemapHook(String from, RemapHook hook);

    /**
     * One runtime class file with its game names in namespace {@code to}, for code written against
     * {@code to} names that edits the class there and maps it back with {@link #fromNamespace}. The
     * bytes unchanged when {@code to} is the runtime namespace; {@code null} when the host cannot
     * translate single classes.
     */
    default byte[] toNamespace(String to, byte[] runtimeClass) {
        return null;
    }

    /**
     * One class file from namespace {@code from} to runtime names, its own members resolved through
     * its supertypes; {@code null} when the host cannot translate single classes.
     */
    default byte[] fromNamespace(String from, byte[] classFile) {
        return null;
    }

    /**
     * A transform that resolves a class's reflective lookups by name ({@code Class.forName},
     * {@code ClassLoader.loadClass}, {@code getDeclaredField}, {@code getField},
     * {@code getDeclaredMethod}, {@code getMethod}) written in {@code from} names to runtime names,
     * for code that names game members in strings. {@code null} when the host needs none (the
     * runtime namespace is {@code from}) or offers none.
     */
    default ClassTransform reflectionNames(String from) {
        return null;
    }
}
