package lazuli.loader.spi;

/** A fatal loader error; the core stops the boot and writes the report. */
public class LoaderException extends RuntimeException {
    private static final long serialVersionUID = 1L;

    private final String code;

    public LoaderException(String code, String message) {
        super(code + ": " + message);
        this.code = code;
    }

    public LoaderException(String code, String message, Throwable cause) {
        super(code + ": " + message, cause);
        this.code = code;
    }

    /** The stable finding code. */
    public String code() {
        return code;
    }
}
