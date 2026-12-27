package lazuli.loader.adapter.bridge125.api.era;

/**
 * What a 1.2.5 item's name or sprite throws for a damage it has no subtype for, as Beta's callers expect it.
 * Beta's own items with subtypes (dye, wool) fail an unknown damage with an index error, and the Beta mods that walk
 * an item's damages to list them (How Many Items, Too Many Items) catch that and the null-pointer error and stop
 * there. A 1.2.5 item answers a damage its own creative list leaves out with any error it likes (Railcraft's track
 * throws a plain {@code RuntimeException}); 1.2.5's game never asks it for one, Beta's walkers do. The bridge's
 * {@code SubtypeOverrides} sends what the override throws through {@link #asIndexError}.
 */
public final class Subtypes {
    private Subtypes() {
    }

    /** The null-pointer and index errors as they are; any other runtime error as an index error that keeps it. */
    public static RuntimeException asIndexError(Object item, RuntimeException error) {
        if (error instanceof NullPointerException || error instanceof IndexOutOfBoundsException) {
            return error;
        }
        IndexOutOfBoundsException indexError = new IndexOutOfBoundsException("1.2.5 item " + item.getClass().getName()
                + " has no subtype for this damage: " + error);
        indexError.initCause(error);
        return indexError;
    }
}
