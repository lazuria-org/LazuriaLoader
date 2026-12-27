package lazuli.loader.tests;

import static lazuli.loader.tests.RunTests.check;
import static lazuli.loader.tests.RunTests.fails;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import lazuli.loader.core.registry.BlockIds;
import lazuli.loader.core.report.Report;

/** Block ids above 255: the highest free Beta id, kept in the sidecar, failing closed. */
public final class BlockIdTests {
    /** Stands in for the game's block class: one static array of itself. */
    static final class FakeBlock {
        static FakeBlock[] list = new FakeBlock[256];
    }

    private BlockIdTests() {
    }

    public static void testRemapsAboveTheBetaRangeAndKeepsTheChoice() throws IOException {
        Path dir = Files.createTempDirectory("lazuli-ids");
        Path sidecar = dir.resolve("lazuli/block-ids.txt");
        FakeBlock.list = new FakeBlock[256];
        FakeBlock.list[255] = new FakeBlock();
        BlockIds ids = new BlockIds(FakeBlock.class, sidecar, new Report(dir).view("test"));
        check(ids.remap(1) == 1 && ids.remap(200) == 200, "Beta ids stay");
        check(ids.remap(300) == 254, "highest free id");
        check(ids.remap(301) == 253, "the next one down");
        check(ids.remap(300) == 254, "a repeated request keeps its id");
        check(ids.rows().equals(Arrays.asList("300 254", "301 253")), "rows " + ids.rows());
        BlockIds again = new BlockIds(FakeBlock.class, sidecar, new Report(dir).view("test"));
        check(again.remap(301) == 253, "the sidecar keeps the choice across starts");
        fails(() -> again.remap(254), "ids.block-taken");
    }

    public static void testFailsClosedWhenEveryBetaIdIsTaken() throws IOException {
        Path dir = Files.createTempDirectory("lazuli-ids");
        FakeBlock.list = new FakeBlock[256];
        for (int id = 1; id < 256; id++) {
            FakeBlock.list[id] = new FakeBlock();
        }
        BlockIds ids = new BlockIds(FakeBlock.class, dir.resolve("block-ids.txt"), new Report(dir).view("test"));
        fails(() -> ids.remap(426), "ids.block-full");
    }
}
