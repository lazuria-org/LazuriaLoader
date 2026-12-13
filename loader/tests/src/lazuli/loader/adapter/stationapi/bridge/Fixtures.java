package lazuli.loader.adapter.stationapi.bridge;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import javax.tools.ToolProvider;

/** Small Babric and Calamus mapping files shaped like the real ones, and archive and compile helpers. */
final class Fixtures {
    private Fixtures() {
    }

    static final String HEADER = "tiny\t2\t0\tintermediary\tclientOfficial\tserverOfficial\n";

    /**
     * Babric fills an absent side with the intermediary name; Calamus leaves it empty. class_1 is on
     * both sides, class_2 client only, class_3 server only, class_1$class_4 an inner class Calamus
     * flattens, argo/Thing a library class whose members Calamus renames. method_5 and method_6 are two
     * Babric names for one Calamus method.
     */
    static final String BABRIC = HEADER
            + "\tnext-intermediary-field\t2\n"
            + "c\tnet/minecraft/class_1\ta\tb\n"
            + "\tf\tI\tfield_1\tx\ty\n"
            + "\tm\t(Lnet/minecraft/class_1;)V\tmethod_1\tm\tn\n"
            + "\tm\t()Ljava/lang/String;\tmethod_5\tq\tr\n"
            + "\t\tp\t1\t\tworld\n"
            + "c\tnet/minecraft/class_2\tc\tnet/minecraft/class_2\n"
            + "\tm\t()V\tmethod_2\tq\tmethod_2\n"
            + "\tm\t()Ljava/lang/String;\tmethod_6\tz\tmethod_6\n"
            + "c\tnet/minecraft/class_3\tnet/minecraft/class_3\td\n"
            + "\tf\tLnet/minecraft/class_1;\tfield_3\tfield_3\tk\n"
            + "c\tnet/minecraft/class_1$class_4\tf\tg\n"
            + "c\tnet/minecraft/server/MinecraftServer\tnet/minecraft/server/MinecraftServer\t"
            + "net/minecraft/server/MinecraftServer\n"
            + "\tm\t()V\tmethod_7\tmethod_7\tt\n"
            + "c\targo/Thing\te\targo/Thing\n"
            + "\tm\t()Ljava/lang/String;\tparse\ta\tparse\n"
            + "c\targo/Root\th\targo/Root\n";

    static final String CALAMUS = HEADER
            + "c\tnet/minecraft/unmapped/C_1\ta\tb\n"
            + "\tf\tI\tf_1\tx\ty\n"
            + "\tm\t(Lnet/minecraft/unmapped/C_1;)V\tm_1\tm\tn\n"
            + "\tm\t()Ljava/lang/String;\tm_5\tq\tr\n"
            + "c\tnet/minecraft/unmapped/C_2\tc\t\n"
            + "\tm\t()V\tm_2\tq\t\n"
            + "\tm\t()Ljava/lang/String;\tm_5\tz\t\n"
            + "c\tnet/minecraft/unmapped/C_3\t\td\n"
            + "\tf\tLnet/minecraft/unmapped/C_1;\tf_3\t\tk\n"
            + "c\tnet/minecraft/unmapped/C_4\tf\tg\n"
            + "c\tnet/minecraft/server/MinecraftServer\t\tnet/minecraft/server/MinecraftServer\n"
            + "\tm\t()V\tm_7\t\tt\n"
            + "c\tnet/minecraft/unmapped/C_9\te\t\n"
            + "\tm\t()Ljava/lang/String;\tm_9\ta\t\n"
            + "c\tnet/minecraft/unmapped/C_10\th\t\n";

    static final String BABRIC_STUB = "package net.minecraft; public class class_1 { public int field_1;"
            + " public void method_1(class_1 o) { field_1++; } public String method_5() { return \"five\"; } }";
    static final String CALAMUS_STUB = "package net.minecraft.unmapped; public class C_1 { public int f_1;"
            + " public void m_1(C_1 o) { f_1++; } public String m_5() { return \"five\"; } }";

    static BridgeMappings mappings() {
        return BridgeMappings.join(TinyFile.parse(BABRIC), TinyFile.parse(CALAMUS));
    }

    static TinyFile calamusFile() {
        return TinyFile.parse(CALAMUS);
    }

    /** A Babric mappings archive, as Babric's maven serves it. */
    static byte[] babricJar() throws IOException {
        java.util.TreeMap<String, byte[]> entries = new java.util.TreeMap<>();
        entries.put("mappings/mappings.tiny", utf8(BABRIC));
        return zip(entries);
    }

    static byte[] zip(Map<String, byte[]> entries) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(buffer)) {
            for (Map.Entry<String, byte[]> entry : entries.entrySet()) {
                zip.putNextEntry(new ZipEntry(entry.getKey()));
                zip.write(entry.getValue());
                zip.closeEntry();
            }
        }
        return buffer.toByteArray();
    }

    static byte[] utf8(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }

    static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    static void equal(Object expected, Object actual) {
        boolean same = expected instanceof byte[] && actual instanceof byte[]
                ? Arrays.equals((byte[]) expected, (byte[]) actual) : expected.equals(actual);
        if (!same) {
            throw new AssertionError("expected <" + expected + "> but was <" + actual + ">");
        }
    }

    /** Runs the action and returns the bridge's refusal message; fails when nothing is refused. */
    static String refused(Runnable action) {
        try {
            action.run();
        } catch (BridgeException refusal) {
            return refusal.getMessage();
        }
        throw new AssertionError("the bridge accepted an input it must refuse");
    }

    /** Compiles Java sources (one top-level type each) into a fresh directory and returns it. */
    static Path compile(String... sources) throws IOException {
        Path dir = Files.createTempDirectory("bridge-src");
        Path out = dir.resolve("out");
        Files.createDirectories(out);
        List<String> args = new ArrayList<>(Arrays.asList("--release", "8", "-nowarn", "-Xlint:-options", "-proc:none", "-d",
                out.toString()));
        for (String source : sources) {
            String pkg = source.substring("package ".length(), source.indexOf(';'));
            Matcher type = Pattern.compile("(?:class|interface) (\\w+)").matcher(source);
            if (!type.find()) {
                throw new IllegalArgumentException("no type in " + source);
            }
            Path file = dir.resolve(pkg.replace('.', '/')).resolve(type.group(1) + ".java");
            Files.createDirectories(file.getParent());
            Files.write(file, utf8(source));
            args.add(file.toString());
        }
        if (ToolProvider.getSystemJavaCompiler().run(null, null, null, args.toArray(new String[0])) != 0) {
            throw new IllegalStateException("fixture compile failed");
        }
        return out;
    }
}
