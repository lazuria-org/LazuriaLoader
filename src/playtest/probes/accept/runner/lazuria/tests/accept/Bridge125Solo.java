package lazuria.tests.accept;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import javax.tools.ToolProvider;

/**
 * The 1.2.5 bridge in a live single-player client: a headless client with the bridge's fixture mod
 * ({@code src/playtest/probes/fixtures/mod125}) in {@code mods/} makes a world, plays it and reports what the game's
 * block table holds. With a folder of other 1.2.5 mods ({@code args[0]}) beside it, the boot must instead stop
 * with the bridge's findings, which are printed; with {@code plays} after the folder, the mods must load and the
 * world must run, where {@code place=<id>:<meta>} sets a block beside the player and {@code use=<item key>}
 * right-clicks it with that item ({@code mine:<item key>} mines it with that item held instead, the player
 * looking at the middle of its shape), {@code beside=<id>:<meta>} sets a second block east of it,
 * {@code fill=<slot>:<item id>:<count>} puts a stack in the placed block's inventory, {@code away=<n>} places it
 * {@code n} blocks east instead of 2 ({@code clear=<r>} empties {@code r} blocks around it over a stone floor), and
 * {@code ticks=<n>} plays that many ticks (300 by default) for a block that takes long to mine. The player's
 * 1.2.5 JAR is {@code $LAZURIA_CLIENT125}, when set; the run's folder {@code $LAZURIA_ACCEPT_RUN}, else
 * {@code target/loader/accept/bridge125}. Run through {@code src/playtest/probes/accept/MixedHostAcceptance.java bridge125-solo}.
 */
public final class Bridge125Solo {
    private Bridge125Solo() {
    }

    public static void main(Path root, String[] args) throws Exception {
        AcceptInputs in = new AcceptInputs(root);
        String own = System.getenv("LAZURIA_ACCEPT_RUN");
        Path run = own == null || own.isEmpty() ? root.resolve("target/loader/accept/bridge125") : Path.of(own);
        MixedHost.delete(run);
        FixtureBuild fixtures = new FixtureBuild(in, run.resolve("fixtures"));
        Peer client = new Peer("solo", run.resolve("solo"));
        Files.createDirectories(client.game.resolve("mods"));
        Files.copy(in.loader.resolve("dist/lazuria-loader-b1.7.3-client-0.1.0.jar"),
                client.game.resolve("mods/lazuria-loader-b1.7.3-client-0.1.0.jar"));
        fixtureMod(root, run.resolve("fixture"), client.game.resolve("mods/lz125-ruby.zip"));
        boolean others = args.length > 0;
        List<String> options = List.of(args).subList(Math.min(1, args.length), args.length);
        boolean plays = options.contains("plays");
        if (others) {
            try (Stream<Path> mods = Files.list(Path.of(args[0]))) {
                for (Path mod : mods.sorted().toList()) {
                    Files.copy(mod, client.game.resolve("mods/" + mod.getFileName()));
                }
            }
        }
        client.writeFile("options.txt", "music:0.0\nsound:0.0\n");
        String ticks = plays ? "300" : "100";
        for (String option : options) {
            ticks = option.startsWith("ticks=") ? option.substring(6) : ticks;
        }
        List<String> properties = new ArrayList<>(List.of("-Daccept.world=bridge125", "-Daccept.seed=125",
                "-Daccept.ticks=" + ticks, "-Daccept.player=Solo", "-Daccept.probe-blocks=200",
                "-Daccept.driver.clientOfficial=" + fixtures.guestDriver,
                "-Daccept.driver.intermediary=" + fixtures.guestDriverIntermediary));
        for (String option : options) {
            if (option.startsWith("place=") || option.startsWith("use=") || option.startsWith("beside=")
                    || option.startsWith("fill=") || option.startsWith("away=")
                    || option.startsWith("clear=")) {
                properties.add("-Daccept." + option);
            }
        }
        String jar125 = System.getenv("LAZURIA_CLIENT125");
        if (jar125 != null && !jar125.isEmpty()) {
            properties.add("-Dlazuria.bridge125.client-jar=" + jar125);
        }
        try {
            client.start(in, in.java8(), List.of(fixtures.guestBoot), properties, "lazuria.tests.accept.guest.GuestBoot",
                    client.game.toString());
            if (others && !plays) {
                int exit = client.waitFor(600);
                System.out.println("bridge125 solo: the boot ended (exit " + exit + "); findings by archive:");
                Path log = client.game.resolve("lazuria-loader.log");
                java.util.Map<String, Integer> byArchive = new java.util.TreeMap<>();
                for (String line : Files.exists(log) ? Files.readAllLines(log) : List.<String>of()) {
                    String[] f = line.split(" ", 5);
                    if (f.length == 5 && f[0].equals("finding") && f[2].startsWith("bridge125.") && f[4].contains("!")) {
                        byArchive.merge(f[2] + " " + f[4].substring(0, f[4].indexOf('!')), 1, Integer::sum);
                    }
                }
                byArchive.forEach((key, count) -> System.out.println("  " + count + " " + key));
                check(exit != 0 && Files.readString(log).contains("bridge125.refused") && !client.logText()
                        .contains("GUEST joined"), "the game stops with bridge125.refused before any world");
                return;
            }
            String block = client.await("GUEST block 200", 900);
            client.await("GUEST done", 900);
            check(block.equals("GUEST block 200 LazuriaRubyBlock Ruby Block"), "the world's block 200 is the mod's: "
                    + block);
            String loaderLog = Files.readString(client.game.resolve("lazuria-loader.log"));
            check(loaderLog.contains("translated lz125-ruby.zip"), "the bridge translated the fixture");
            for (String line : client.logText().split("\n")) {
                if (line.startsWith("GUEST placed") || line.startsWith("GUEST used")
                        || line.startsWith("GUEST mined") || line.startsWith("GUEST saved")
                        || line.startsWith("GUEST mob") || line.startsWith("GUEST drew")
                        || line.startsWith("GUEST draw failed")) {
                    System.out.println("bridge125 solo: " + line);
                }
            }
            check(!client.logText().contains("GUEST crashed") && !client.logText().contains("GUEST uncaught"),
                    "the world runs without a crash");
            if (plays) {
                try (Stream<Path> mods = Files.list(Path.of(args[0]))) {
                    for (Path mod : mods.sorted().toList()) {
                        check(loaderLog.contains("translated " + mod.getFileName()), "translated " + mod.getFileName());
                    }
                }
            }
            System.out.println("bridge125 solo: PASS (" + block + ")");
        } finally {
            client.stop();
        }
    }

    /** The fixture mod: {@code mod/} compiled for Java 8 against {@code stubs/}, the stubs left out. */
    private static void fixtureMod(Path root, Path classes, Path archive) throws IOException {
        Path dir = root.resolve("src/playtest/probes/fixtures/mod125");
        List<String> javac = new ArrayList<>(List.of("--release", "8", "-Xlint:-options", "-proc:none", "-d",
                classes.toString()));
        List<String> mod = new ArrayList<>();
        for (String part : List.of("stubs", "mod")) {
            try (Stream<Path> files = Files.list(dir.resolve(part))) {
                for (Path file : files.sorted().toList()) {
                    javac.add(file.toString());
                    if (part.equals("mod")) {
                        mod.add(file.getFileName().toString().replace(".java", ".class"));
                    }
                }
            }
        }
        if (ToolProvider.getSystemJavaCompiler().run(null, null, null, javac.toArray(new String[0])) != 0) {
            throw new IllegalStateException("the 1.2.5 fixture mod does not compile");
        }
        try (OutputStream file = Files.newOutputStream(archive); ZipOutputStream zip = new ZipOutputStream(file)) {
            for (String name : mod) {
                zip.putNextEntry(new ZipEntry(name));
                zip.write(Files.readAllBytes(classes.resolve(name)));
                zip.closeEntry();
            }
        }
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new IllegalStateException("bridge125 solo: " + message);
        }
    }
}
