package lazuria.api;

/**
 * Logging and structured findings. Log lines go to {@code <gameDir>/lazuria-loader.log}, findings
 * to {@code <gameDir>/lazuria-loader-report.tsv}; nothing goes to the game's standard output.
 */
public interface Diagnostics {
    /** A log line, prefixed with the adapter id. */
    void log(Severity severity, String message);

    /** A finding with a stable code, such as {@code modloader.prop-range}. */
    void report(Severity severity, String code, String subject, String message);

    /** Records a {@code FATAL} finding and returns the exception to throw. */
    LoaderException fatal(String code, String subject, String message);
}
