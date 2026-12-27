package lazuli.loader.spi;

/** The answer of {@link Adapter#classify}: no claim, or ownership with a short kind label. */
public final class Claim {
    private static final Claim NONE = new Claim(null);

    private final String kind;

    private Claim(String kind) {
        this.kind = kind;
    }

    /** The adapter does not own the archive. */
    public static Claim none() {
        return NONE;
    }

    /** The adapter owns the archive; {@code kind} labels it in the report ({@code jar-mod}, ...). */
    public static Claim own(String kind) {
        if (kind == null || kind.isEmpty()) {
            throw new IllegalArgumentException("a claim needs a kind");
        }
        return new Claim(kind);
    }

    public boolean owns() {
        return kind != null;
    }

    /** The kind label, or {@code null} for no claim. */
    public String kind() {
        return kind;
    }

    @Override
    public String toString() {
        return kind == null ? "none" : "own:" + kind;
    }
}
