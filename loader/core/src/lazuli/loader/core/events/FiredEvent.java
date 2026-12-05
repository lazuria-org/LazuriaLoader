package lazuli.loader.core.events;

import lazuli.loader.spi.Event;

/** One firing of an event. */
final class FiredEvent implements Event {
    private final String id;
    private final Object[] args;
    private final boolean cancellable;
    private boolean cancelled;
    private Object result;

    FiredEvent(String id, Object[] args, boolean cancellable) {
        this.id = id;
        this.args = args;
        this.cancellable = cancellable;
    }

    @Override
    public String id() {
        return id;
    }

    @Override
    public int argCount() {
        return args.length;
    }

    @Override
    public Object arg(int index) {
        return args[index];
    }

    @Override
    public boolean cancellable() {
        return cancellable;
    }

    @Override
    public void cancel() {
        if (!cancellable) {
            throw new IllegalStateException(id + " is not cancellable");
        }
        cancelled = true;
    }

    @Override
    public boolean cancelled() {
        return cancelled;
    }

    @Override
    public Object result() {
        return result;
    }

    @Override
    public void result(Object value) {
        result = value;
    }
}
