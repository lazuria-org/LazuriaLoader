package lazuli.loader.spi;

/** One firing of an event: its id, its arguments in IDL order, a cancel flag and a result slot. */
public interface Event {
    String id();

    int argCount();

    /** The argument at {@code index}; game objects are passed as themselves. */
    Object arg(int index);

    /** Whether the IDL declares the event cancellable. */
    boolean cancellable();

    /** Cancels the action; throws {@link IllegalStateException} when not cancellable. */
    void cancel();

    boolean cancelled();

    /** The result slot, for events whose site reads a value back; {@code null} when unset. */
    Object result();

    void result(Object value);
}
