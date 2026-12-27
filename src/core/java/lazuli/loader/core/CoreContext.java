package lazuli.loader.core;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.SortedMap;
import java.util.TreeMap;
import lazuli.loader.core.archive.Jars;
import lazuli.loader.core.discovery.ArchiveFile;
import lazuli.loader.spi.Adapter;
import lazuli.loader.spi.AdapterContext;
import lazuli.loader.spi.Archive;
import lazuli.loader.spi.ClassPath;
import lazuli.loader.spi.Diagnostics;
import lazuli.loader.spi.Environment;
import lazuli.loader.spi.EventBus;
import lazuli.loader.spi.LoaderException;
import lazuli.loader.spi.Mappings;
import lazuli.loader.spi.Registries;
import lazuli.loader.spi.Transforms;

/** The context one adapter configures with. */
final class CoreContext implements AdapterContext {
    private final LoaderCore core;
    private final Adapter adapter;

    CoreContext(LoaderCore core, Adapter adapter) {
        this.core = core;
        this.adapter = adapter;
    }

    @Override
    public Environment environment() {
        return core.environment();
    }

    @Override
    public List<Archive> claimed() {
        List<Archive> out = new ArrayList<>();
        for (Archive archive : core.archives()) {
            if (adapter.id().equals(core.ownerOf(archive))) {
                out.add(archive);
            }
        }
        return Collections.unmodifiableList(out);
    }

    @Override
    public List<Archive> archives() {
        return Collections.unmodifiableList(new ArrayList<Archive>(core.archives()));
    }

    @Override
    public String ownerOf(Archive archive) {
        return core.ownerOf(archive);
    }

    @Override
    public Transforms transforms() {
        return core.transformTable().view(adapter.id(), adapter.priority());
    }

    @Override
    public Mappings mappings() {
        return core.mappings();
    }

    @Override
    public ClassPath classPath() {
        return new ClassPath() {
            @Override
            public void add(Archive archive) {
                core.queueClassPath(archive);
            }

            @Override
            public ClassLoader gameLoader() {
                return core.gameLoader();
            }
        };
    }

    @Override
    public EventBus events() {
        return core.bus().view(adapter.id());
    }

    @Override
    public Registries registries() {
        return core.registries();
    }

    @Override
    public Diagnostics diagnostics() {
        return core.report().view(adapter.id());
    }

    @Override
    public byte[] gameClassBytes(String runtimeName) {
        return core.host().gameClassBytes(runtimeName);
    }

    @Override
    public Archive derive(String fileName, SortedMap<String, byte[]> entries, Archive source) {
        return derive(fileName, entries, source, null);
    }

    @Override
    public Archive derive(String fileName, SortedMap<String, byte[]> entries, Archive source, List<String> order) {
        try {
            TreeMap<String, byte[]> copy = new TreeMap<>(entries);
            Path file = core.environment().cacheDir().resolve("derived").resolve(adapter.id() + "-" + fileName);
            Jars.write(file, copy, order);
            return new ArchiveFile(fileName, file, Jars.sha256(Files.readAllBytes(file)), Archive.Origin.DERIVED,
                    0, copy, source, order);
        } catch (IOException error) {
            throw new LoaderException("derive.io", fileName + ": " + error, error);
        }
    }
}
