package lazuli.loader.core.mapping;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import lazuli.loader.core.archive.Jars;

/**
 * Build-time remapping of one archive:
 * {@code RemapTool --pivot NS --tiny JAR_OR_TINY... --from NS --to NS --in JAR --out JAR [--cp JAR...]
 * [--widen]}. {@code --widen} makes package-private and protected classes and members public, as
 * Fabric Loader's {@code fixPackageAccess} does at run time, so sources outside the game's package
 * compile against the output.
 * Mapping archives are read at {@code mappings/mappings.tiny}. The input archive and every
 * {@code --cp} archive (in the source namespace) supply the class hierarchy.
 */
public final class RemapTool {
    private RemapTool() {
    }

    public static void main(String[] args) throws IOException {
        String pivot = "intermediary";
        String from = null;
        String to = null;
        Path in = null;
        Path out = null;
        List<Path> tiny = new ArrayList<>();
        List<Path> classPath = new ArrayList<>();
        List<Path> target = null;
        boolean widen = false;
        for (int i = 0; i < args.length; i++) {
            String arg = args[i];
            if (arg.equals("--widen")) {
                widen = true;
                target = null;
            } else if (arg.equals("--tiny")) {
                target = tiny;
            } else if (arg.equals("--cp")) {
                target = classPath;
            } else if (arg.startsWith("--") && i + 1 < args.length) {
                String value = args[++i];
                target = null;
                if (arg.equals("--pivot")) {
                    pivot = value;
                } else if (arg.equals("--from")) {
                    from = value;
                } else if (arg.equals("--to")) {
                    to = value;
                } else if (arg.equals("--in")) {
                    in = Paths.get(value);
                } else if (arg.equals("--out")) {
                    out = Paths.get(value);
                } else {
                    throw new IllegalArgumentException("unknown option " + arg);
                }
            } else if (target != null) {
                target.add(Paths.get(arg));
            } else {
                throw new IllegalArgumentException("unexpected argument " + arg);
            }
        }
        if (from == null || to == null || in == null || out == null || tiny.isEmpty()) {
            throw new IllegalArgumentException("usage: RemapTool --tiny FILE... --from NS --to NS --in JAR --out JAR");
        }
        MappingModel model = load(pivot, tiny);
        Map<String, byte[]> input = Jars.read(in);
        List<Hierarchy.Source> sources = new ArrayList<>();
        sources.add(Hierarchy.bytes(name -> input.get(name + ".class")));
        for (Path jar : classPath) {
            Map<String, byte[]> entries = Jars.read(jar);
            sources.add(Hierarchy.bytes(name -> entries.get(name + ".class")));
        }
        Names names = new Names(model, from, to, new Hierarchy(sources));
        Jars.write(out, ArchiveRemap.remap(input, names, null, widen ? (name, bytes) -> Widen.apply(bytes) : null));
    }

    /** Loads Tiny v2 files, or archives holding one at {@code mappings/mappings.tiny}. */
    public static MappingModel load(String pivot, List<Path> files) throws IOException {
        MappingModel model = new MappingModel(pivot);
        for (Path file : files) {
            byte[] bytes = file.toString().endsWith(".tiny") ? java.nio.file.Files.readAllBytes(file)
                    : Jars.read(file).get("mappings/mappings.tiny");
            if (bytes == null) {
                throw new IOException(file + " has no mappings/mappings.tiny");
            }
            model.read(new ByteArrayInputStream(bytes));
        }
        return model;
    }
}
