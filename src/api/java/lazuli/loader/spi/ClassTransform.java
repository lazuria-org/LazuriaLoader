package lazuli.loader.spi;

/**
 * A bytecode transform in the core's pipeline. Register it with {@link Transforms#register}; the
 * order is phase, then priority, then adapter priority, then registration order.
 */
public interface ClassTransform {
    /** Pipeline phases, run in declaration order. */
    enum Phase {
        /**
         * Whole-class replacement: jar-mod overlays, base-class edits. A host that can runs it
         * where it defines the class, before any other transformer (a mod's own class-file
         * transformer, Mixin), as a merged JAR would; the class path keeps serving the
         * unreplaced bytes as the class's resource.
         */
        REPLACE,
        /** Renaming a single class from another namespace. */
        REMAP,
        /** Hook patches generated from the hook-surface IDL. */
        HOOKS,
        /** An adapter's own bytecode edits. */
        PATCH,
        /** Read-only checks; the transform must return {@code null}. */
        OBSERVE
    }

    /** Which classes a transform may see. */
    enum Scope {
        /** The game's own classes. */
        GAME,
        /** Classes from archives an adapter added with {@link ClassPath#add}. */
        MOD,
        /** Both. */
        ANY
    }

    /**
     * Transforms one class.
     *
     * @param name the internal name ({@code a/b/C}) in the runtime namespace
     * @param bytes the class file as the previous transform left it
     * @return the new class file, or {@code null} when the class is unchanged
     */
    byte[] transform(String name, byte[] bytes);
}
