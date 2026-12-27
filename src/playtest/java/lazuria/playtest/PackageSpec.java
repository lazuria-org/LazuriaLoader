package lazuria.playtest;

import static org.lazuria.playtest.Expect.expect;
import static org.lazuria.playtest.Playtest.test;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Scanner;
import java.util.stream.Collectors;
import java.util.zip.ZipFile;
import org.lazuria.playtest.PlaytestSpec;

/** What the JARs a player installs hold. */
public final class PackageSpec extends PlaytestSpec {
    @Override
    protected void define() {
        for (String side : new String[] {"client", "server"}) {
            String jar = "target/loader/dist/lazuria-loader-b1.7.3-" + side + "-0.1.0.jar";
            test("the " + side + " JAR holds no class of the game", () ->
                    expect(names(jar).stream().filter(n -> n.startsWith("net/minecraft/")
                            || n.matches("[a-z]{1,3}\\.class")).collect(Collectors.toList())).toEqual(new ArrayList<>()));
            test("the " + side + " JAR holds every adapter it names", () -> expect(missing(jar)).toEqual(
                    new ArrayList<>()));
        }
    }

    private static List<String> names(String jar) throws IOException {
        try (ZipFile zip = new ZipFile(jar)) {
            return zip.stream().map(e -> e.getName()).collect(Collectors.toList());
        }
    }

    private static List<String> missing(String jar) throws IOException {
        List<String> out = new ArrayList<>();
        try (ZipFile zip = new ZipFile(jar); InputStream in = zip.getInputStream(
                zip.getEntry("META-INF/services/lazuria.api.Adapter")); Scanner lines = new Scanner(in, "UTF-8")) {
            while (lines.hasNextLine()) {
                String name = lines.nextLine().trim();
                if (!name.isEmpty() && zip.getEntry(name.replace('.', '/') + ".class") == null) {
                    out.add(name);
                }
            }
        }
        return out;
    }
}
