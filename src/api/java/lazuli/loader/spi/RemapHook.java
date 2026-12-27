package lazuli.loader.spi;

/** A step of archive remapping that renames what the class remapper cannot see. */
public interface RemapHook {
    /**
     * Rewrites a non-class entry (a mixin refmap, a manifest), or returns {@code null} to keep it.
     */
    default byte[] resource(String path, byte[] bytes, Mappings mappings) {
        return null;
    }

    /** Sees each remapped class; returns new bytes or {@code null} to keep them. */
    default byte[] afterClass(String name, byte[] bytes, Mappings mappings) {
        return null;
    }
}
