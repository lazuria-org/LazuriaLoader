package lazuli.loader.adapter.stationapi.bridge;

/** The bridge refuses an input it cannot remap without guessing. Nothing is written when it is thrown. */
public final class BridgeException extends RuntimeException {
    private static final long serialVersionUID = 1L;

    public BridgeException(String message) {
        super(message);
    }
}
