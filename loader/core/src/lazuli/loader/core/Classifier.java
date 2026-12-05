package lazuli.loader.core;

import java.util.List;
import java.util.Map;
import lazuli.loader.core.discovery.ArchiveFile;
import lazuli.loader.core.report.Report;
import lazuli.loader.spi.Adapter;
import lazuli.loader.spi.Archive;
import lazuli.loader.spi.Claim;
import lazuli.loader.spi.Environment;
import lazuli.loader.spi.LoaderException;
import lazuli.loader.spi.Severity;

/** Step 2: offers every non-host archive to every adapter in priority order. */
final class Classifier {
    private final Report report;
    private final Environment environment;

    Classifier(Report report, Environment environment) {
        this.report = report;
        this.environment = environment;
    }

    void classify(List<Adapter> adapters, List<ArchiveFile> archives, Map<String, String> owners) {
        for (ArchiveFile archive : archives) {
            String key = archive.sha256() + archive.fileName();
            if (archive.origin() == Archive.Origin.HOST) {
                owners.put(key, "host");
                continue;
            }
            Adapter owner = null;
            for (Adapter adapter : adapters) {
                Claim claim = adapter.classify(archive, environment);
                if (!claim.owns()) {
                    continue;
                }
                if (owner == null) {
                    owner = adapter;
                    owners.put(key, adapter.id());
                    report.line("claim " + archive + " " + adapter.id() + " " + claim.kind());
                } else if (owner.priority() == adapter.priority()) {
                    report.finding(Severity.FATAL, "classify.conflict", "core", archive.fileName(),
                            owner.id() + " and " + adapter.id() + " both own it at priority " + adapter.priority());
                    report.write();
                    throw new LoaderException("classify.conflict", archive.fileName());
                } else {
                    report.finding(Severity.INFO, "classify.shadowed", "core", archive.fileName(),
                            adapter.id() + " also owns it; " + owner.id() + " has priority");
                }
            }
            if (owner == null) {
                report.finding(Severity.WARNING, "classify.unclaimed", "core", archive.fileName(),
                        "no adapter owns this archive; it is not loaded");
            }
        }
    }
}
