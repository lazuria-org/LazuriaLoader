/** An immutable pair (ModLoaderMP's tracker range and rate). */
public class Pair {
    private final Object left;
    private final Object right;

    public Pair(Object left, Object right) {
        this.left = left;
        this.right = right;
    }

    public Object getLeft() {
        return left;
    }

    public Object getRight() {
        return right;
    }

    @Override
    public int hashCode() {
        return left.hashCode() ^ right.hashCode();
    }

    @Override
    public boolean equals(Object other) {
        if (!(other instanceof Pair)) {
            return false;
        }
        Pair pair = (Pair) other;
        return left.equals(pair.left) && right.equals(pair.right);
    }
}
