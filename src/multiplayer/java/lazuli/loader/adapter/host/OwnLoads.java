package lazuli.loader.adapter.host;

/**
 * The chunk loads a dedicated host makes on its own behalf (rule {@code chunks.residency}), held per
 * thread. Only the thread that loads may load: a mod's thread (Entity Culling's CullThread) reading an
 * unloaded chunk while the tick loads a guest's square still gets the empty chunk, as on the official
 * server, whose chunk source loads only for its own callers.
 */
public final class OwnLoads {
    /** No chunk is being loaded for a square. */
    public static final long NONE = Long.MIN_VALUE;

    private static final class Frame {
        final Frame outer;
        final long key;

        Frame(Frame outer, long key) {
            this.outer = outer;
            this.key = key;
        }
    }

    private final ThreadLocal<Frame> frames = new ThreadLocal<>();

    /** This thread starts loading the chunk {@code key} (a square's) or {@link #NONE} (a trip). */
    public void begin(long key) {
        frames.set(new Frame(frames.get(), key));
    }

    /** This thread starts a trip whose chunks load, keeping the chunk it was loading. */
    public void beginKeeping() {
        Frame f = frames.get();
        begin(f == null ? NONE : f.key);
    }

    /** This thread's last {@link #begin} ends. */
    public void end() {
        Frame f = frames.get();
        if (f == null || f.outer == null) {
            frames.remove();
        } else {
            frames.set(f.outer);
        }
    }

    /** Whether this thread is loading: its reads of an unloaded chunk load it. */
    public boolean loading() {
        return frames.get() != null;
    }

    /** Whether this thread is loading the chunk {@code key} for a square. */
    public boolean loadingChunk(long key) {
        Frame f = frames.get();
        return f != null && key != NONE && f.key == key;
    }
}
