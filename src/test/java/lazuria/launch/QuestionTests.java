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
            zip.write(body.getBytes(StandardCharsets.ISO_8859_1));
            zip.closeEntry();
        }
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
