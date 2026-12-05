package lazuli.loader.core.report;

import java.io.IOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;
import lazuli.loader.spi.Diagnostics;
import lazuli.loader.spi.LoaderException;
import lazuli.loader.spi.Severity;

/**
 * Findings and log lines. Log lines append to {@code lazuli-loader.log}; the report TSV is rewritten
 * whole by {@link #write}. Neither carries a timestamp, so two identical runs write identical files.
 */
public final class Report {
    private final Path log;
    private final Path tsv;
    private final List<String> findings = new ArrayList<>();
    private final List<String> sections = new ArrayList<>();

    public Report(Path gameDir) {
        this.log = gameDir.resolve("lazuli-loader.log");
        this.tsv = gameDir.resolve("lazuli-loader-report.tsv");
    }

    /** Starts a fresh log for this run. */
    public void begin() {
        try {
            Files.deleteIfExists(log);
        } catch (IOException error) {
            throw new LoaderException("report.io", log + ": " + error);
        }
    }

    public Diagnostics view(String adapter) {
        return new Diagnostics() {
            @Override
            public void log(Severity severity, String message) {
                line(severity + " [" + adapter + "] " + message);
            }

            @Override
            public void report(Severity severity, String code, String subject, String message) {
                finding(severity, code, adapter, subject, message);
            }

            @Override
            public LoaderException fatal(String code, String subject, String message) {
                finding(Severity.FATAL, code, adapter, subject, message);
                return new LoaderException(code, subject + ": " + message);
            }
        };
    }

    public synchronized void finding(Severity severity, String code, String adapter, String subject, String message) {
        String row = severity + "\t" + code + "\t" + adapter + "\t" + clean(subject) + "\t" + clean(message);
        findings.add(row);
        line("finding " + row.replace('\t', ' '));
    }

    /** Adds a titled block of lines to the next write. */
    public synchronized void section(String title, List<String> lines) {
        sections.add("# " + title);
        for (String line : lines) {
            sections.add(clean(line));
        }
    }

    public synchronized void line(String text) {
        try (Writer out = Files.newBufferedWriter(log, StandardCharsets.UTF_8, StandardOpenOption.CREATE,
                StandardOpenOption.APPEND)) {
            out.write(text);
            out.write('\n');
        } catch (IOException error) {
            throw new LoaderException("report.io", log + ": " + error);
        }
    }

    /** Writes every finding, then every section. */
    public synchronized void write() {
        List<String> out = new ArrayList<>();
        out.add("lazuli-loader-report 1");
        out.add("# findings");
        out.addAll(findings);
        out.addAll(sections);
        try {
            Files.write(tsv, out, StandardCharsets.UTF_8);
        } catch (IOException error) {
            throw new LoaderException("report.io", tsv + ": " + error);
        }
    }

    private static String clean(String text) {
        return text == null ? "-" : text.replace('\t', ' ').replace('\n', ' ');
    }
}
