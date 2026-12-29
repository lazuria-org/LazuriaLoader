package lazuria.launch;

import java.awt.Point;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** What the plan cannot decide is asked on a screen that looks like the game's, and the answer is kept in {@code lazuria.toml}. */
public final class QuestionTests {
    private QuestionTests() {
    }

    /** One mod in two ecosystems: a button for each copy; the line of the one clicked settles the plan. */
    public static void testAMeetingOfTwoCopiesIsAskedAndTheAnswerKept() throws Exception {
        Path game = Files.createTempDirectory("question");
        ArchiveCheckTests.loader(game);
        Files.createDirectories(game.resolve("mods"));
        zip(game.resolve("mods/ic2.zip"), "mod_IC2.class", "");
        zip(game.resolve("mods/ic2-125.zip"), "mod_IC2.class", "getVersion load");
        List<Question> asked = Question.of(Resolve.plan(game, false));
        check(asked.size() == 1 && asked.get(0).answers.size() == 2, asked.size() + " questions");
        Question.Answer first = asked.get(0).answers.get(0);
        check(first.name.equals("ic2-125") && first.note.equals("for Minecraft 1.2.5"), first.name + ", " + first.note);
        GameLook look = new GameLook(textures(game.resolve("game.jar")), game);
        List<List<Question.Answer>> given = new ArrayList<>();
        GamePage page = new QuestionList(asked, null, given::add);
        click(page, look, 80, 44, 230);
        click(page, look, 260, 44, 188);
        click(page, look, 80, 212, 232);
        click(page, look, 340, 212, 232);
        check(given.size() == 3 && given.get(0).get(0) == first && given.get(1).get(0) == asked.get(0).answers.get(1)
                && given.get(2) == null, "each card, then the game closed: " + given.size());
        Answers.keep(game.resolve("lazuria.toml"), given.get(1).get(0).line);
        Resolve settled = Resolve.plan(game, false);
        check(settled.refusals.isEmpty() && settled.copies().toString().equals("{ic2=classic}"), settled.copies().toString());
    }

    /** A world made with other copies: one page in plain words, whose one button keeps all of them. */
    public static void testAWorldOfOtherCopiesIsOneQuestion() throws Exception {
        Path game = Files.createTempDirectory("question");
        ArchiveCheckTests.loader(game);
        Files.createDirectories(game.resolve("mods"));
        for (String mod : new String[] {"IC2", "BuildCraftCore"}) {
            zip(game.resolve("mods/" + mod + ".zip"), "mod_" + mod + ".class", "");
            zip(game.resolve("mods/" + mod + "-125.zip"), "mod_" + mod + ".class", "getVersion load");
        }
        zip(game.resolve("mods/pipes-125.zip"), "mod_LogisticsPipes.class", extending("mod_LogisticsPipes", "mod_BuildCraftCore"));
        Files.createDirectories(game.resolve("config"));
        Files.write(game.resolve("config/IDResolverknownIDs.properties"), ("ItemID.ic2.ItemIC2|mod_IC2|30000=30000\n"
                + "ItemID.buildcraft.Gear|mod_BuildCraftCore|4056=4056\n").getBytes(StandardCharsets.ISO_8859_1));
        Files.createDirectories(game.resolve("saves/world/players"));
        gzip(game.resolve("saves/world/level.dat"), "\u0001\u0000\u0004Size\u0001");
        gzip(game.resolve("saves/world/players/a.dat"), "\u0002\u0000\u0002id" + (char) (30000 >> 8) + (char) (30000 & 255)
                + "\u0002\u0000\u0002id" + (char) (4056 >> 8) + (char) (4056 & 255));
        Answers.keep(game.resolve("lazuria.toml"), "[mods.prefer]\nic2 = \"1.2.5\"\nbuildcraft = \"1.2.5\"");
        Resolve plan = Resolve.plan(game, false);
        List<Question> asked = Question.of(plan);
        check(plan.refusals.size() == 2 && asked.size() == 1 && asked.get(0).whole, plan.refusals.size() + " refusals, "
                + asked.size() + " questions");
        check(asked.get(0).title.equals("This world was made with the Beta versions of: BuildCraft, IC2"), asked.get(0).title);
        String words = asked.get(0).title + asked.get(0).text + asked.get(0).other;
        check(asked.get(0).text.endsWith("\nWith them, these 1.2.5 mods stay off: Logistics Pipes.\nThis goes for every world in"
                + " this game's folder."), asked.get(0).text);
        check(asked.get(0).text.startsWith("Their 1.2.5 versions cannot read") && !words.matches("(?s).*(claimed|\\.zip|saves/).*"),
                words);
        String said = "";
        try {
            plan.refuseIds();
        } catch (IllegalStateException refused) {
            said = refused.getMessage();
        }
        check(said.contains(asked.get(0).title) && said.contains(asked.get(0).text.replace("\n", " ")) && !said.contains("claimed"), said);
        List<List<Question.Answer>> given = new ArrayList<>();
        GameLook look = new GameLook(textures(game.resolve("game.jar")), game);
        GamePage page = new GamePage(asked.get(0), given::add);
        page.paint(new BufferedImage(427, 240, BufferedImage.TYPE_INT_RGB).createGraphics(), look, 427, 240, new Point(-1, -1));
        page.press(new Point(213, 198));
        page.press(new Point(213, 222));
        check(given.size() == 2 && given.get(1) == null, "one button keeps, one quits: " + given.size());
        Answers.keep(game.resolve("lazuria.toml"), given.get(0).get(0).line);
        plan = Resolve.plan(game, false);
        check(plan.refusals.isEmpty() && plan.copies().toString().equals("{buildcraft=classic, ic2=classic}"),
                plan.copies().toString());
    }

    /** A 1.2.5 mod class under another mod's. */
    private static String extending(String name, String parent) {
        org.objectweb.asm.ClassWriter writer = new org.objectweb.asm.ClassWriter(0);
        writer.visit(org.objectweb.asm.Opcodes.V1_8, org.objectweb.asm.Opcodes.ACC_PUBLIC | org.objectweb.asm.Opcodes.ACC_ABSTRACT,
                name, null, parent, null);
        for (String[] method : new String[][] {{"getVersion", "()Ljava/lang/String;"}, {"load", "()V"}}) {
            writer.visitMethod(org.objectweb.asm.Opcodes.ACC_PUBLIC | org.objectweb.asm.Opcodes.ACC_ABSTRACT, method[0], method[1],
                    null, null).visitEnd();
        }
        writer.visitEnd();
        return new String(writer.toByteArray(), StandardCharsets.ISO_8859_1);
    }

    private static void gzip(Path file, String nbt) throws IOException {
        try (java.io.OutputStream out = new java.util.zip.GZIPOutputStream(Files.newOutputStream(file))) {
            out.write(nbt.getBytes(StandardCharsets.ISO_8859_1));
        }
    }

    /** Many questions are a list: the game starts once each has its answer, and a row out of sight takes no click. */
    public static void testManyQuestionsAreOneList() throws Exception {
        GameLook look = new GameLook(textures(Files.createTempDirectory("question").resolve("game.jar")), null);
        List<Question> many = new ArrayList<>();
        for (int i = 0; i < 12; i++) {
            Question question = Question.notice("q" + i, "");
            question.answers.add(new Question.Answer("a", "", "", "a" + i, null));
            question.answers.add(new Question.Answer("b", "", "", "b" + i, null));
            many.add(question);
        }
        List<List<Question.Answer>> given = new ArrayList<>();
        GamePage list = new QuestionList(many, null, given::add);
        click(list, look, 80, 44, 188);
        click(list, look, 80, 212, 232);
        check(given.isEmpty(), "the game started with questions open");
        for (int turn = 0; turn < 30; turn++) {
            list.wheel(1);
            click(list, look, 80, 44, 188);
        }
        click(list, look, 80, 212, 232);
        check(given.size() > 0 && given.get(0).size() == 12 && given.get(0).get(11).line.equals("a11"), "answers: " + given);
    }

    /** Paints a page and clicks down a column of it, one place in each button. */
    private static void click(GamePage page, GameLook look, int x, int top, int bottom) {
        for (int y = top + 5; y < bottom; y += 18) {
            page.paint(new BufferedImage(427, 240, BufferedImage.TYPE_INT_RGB).createGraphics(), look, 427, 240, new Point(-1, -1));
            page.press(new Point(x, y));
        }
    }

    /** An answer goes into its table and leaves the rest of the file, its line ends too, as it was. */
    public static void testAnAnswerLeavesTheRestOfTheFile() throws Exception {
        Path file = Files.createTempDirectory("question").resolve("lazuria.toml");
        Answers.keep(file, "[mods.over]\n\"a.zip\" = \"b.zip\"");
        check(read(file).equals("[mods.over]\n\"a.zip\" = \"b.zip\"\n"), read(file));
        Answers.keep(file, "[mods.over]\n\"a.zip\" = \"c.zip\"");
        check(read(file).equals("[mods.over]\n\"a.zip\" = [\"b.zip\", \"c.zip\"]\n"), read(file));
        Files.write(file, "# mine\r\n[mods.prefer]\r\n# ic2 = \"no\"\r\nic2 = \"classic\"\r\n\r\n[host]\r\njoin = true\r\n"
                .getBytes(StandardCharsets.UTF_8));
        Answers.keep(file, "[mods.prefer]\nic2 = \"1.2.5\"");
        Answers.keep(file, "[mods.prefer]\naether = \"classic\"");
        check(read(file).equals("# mine\r\n[mods.prefer]\r\naether = \"classic\"\r\n# ic2 = \"no\"\r\nic2 = \"1.2.5\"\r\n\r\n"
                + "[host]\r\njoin = true\r\n"), read(file));
    }

    public static void testWindowsChoiceBelongsToTheFirstTable() throws Exception {
        Path game = Files.createTempDirectory("answers");
        Path file = game.resolve("lazuria.toml");
        Files.write(file, "\uFEFF[mods.prefer]\r\nwheel = \"classic\"\r\n".getBytes(StandardCharsets.UTF_8));
        check("classic".equals(ResolvePrefs.read(game).prefer.get("wheel")), "ignored the first table");
        Answers.keep(file, "[mods.prefer]\nwheel = \"1.2.5\"");
        String text = new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
        check(text.indexOf("[mods.prefer]") == text.lastIndexOf("[mods.prefer]") && !text.contains("classic"), text);
        check("1.2.5".equals(ResolvePrefs.read(game).prefer.get("wheel")), text);
    }

    public static void testServerRefusalStopsBeforeKnotAndNamesTheFix() throws Exception {
        Path game = Files.createTempDirectory("notice");
        Files.createDirectories(game.resolve("mods"));
        zip(game.resolve("mods/machine.jar"), "mod_Machine.class", "getVersion load");
        java.io.PrintStream old = System.err;
        java.io.ByteArrayOutputStream output = new java.io.ByteArrayOutputStream();
        try {
            System.setErr(new java.io.PrintStream(output, true, "UTF-8"));
            check(!Launch.ready(game, true, false), "a client mod reached the Beta server");
        } finally {
            System.setErr(old);
        }
        String log = output.toString("UTF-8");
        check(log.contains("bridge125.side mods/machine.jar") && log.contains("Use Launch host")
                && !log.contains("Exception"), log);
        check(Files.isRegularFile(game.resolve(Resolve.REPORT)), "the log points to a missing report");
        String reason = "mods.broken " + String.join("", java.util.Collections.nCopies(15, "long-file-name-"))
                + ".jar. Replace the file.";
        String notice = Launch.notice(reason + "; ids.conflict more");
        check(notice.contains("Replace the file") && notice.contains("launch log"), notice);
        GameLook look = new GameLook(textures(game.resolve("game.jar")), game);
        for (String line : look.font.wrap(notice, 340)) {
            check(look.font.width(line) <= 340, "file name runs off the screen");
        }
    }

    /** A game with a letter sheet, buttons and dirt of its own. */
    private static File textures(Path jar) throws IOException {
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(jar))) {
            for (String name : new String[] {"gui/background.png 16", "gui/gui.png 256", "font/default.png 128"}) {
                int size = Integer.parseInt(name.split(" ")[1]);
                zip.putNextEntry(new ZipEntry(name.split(" ")[0]));
                javax.imageio.ImageIO.write(new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB), "png", zip);
                zip.closeEntry();
            }
            zip.putNextEntry(new ZipEntry("font.txt"));
            zip.write("# letters\n !\n".getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }
        return jar.toFile();
    }

    private static String read(Path file) throws IOException {
        return new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
    }

    private static void zip(Path file, String entry, String body) throws IOException {
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(file))) {
            zip.putNextEntry(new ZipEntry(entry));
            zip.write(body.isEmpty() || body.equals("getVersion load")
                    ? ModEntryTests.entry(entry.replace(".class", ""), !body.isEmpty()) : body.getBytes(StandardCharsets.ISO_8859_1));
            zip.closeEntry();
        }
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
