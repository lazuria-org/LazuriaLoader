package lazuria.playtest;

import static org.lazuria.playtest.Expect.expect;
import static org.lazuria.playtest.Playtest.test;

import org.lazuria.playtest.PlaytestSpec;

/** What a player sees when the launcher plans a game folder (docs/resolver/README.md). */
public final class ResolveSpec extends PlaytestSpec {
    @Override
    protected void define() {
        test("a folder with no mods is ready to start", () -> {
            GameFolder.Resolved answer = new GameFolder().resolve();
            expect(answer.exit).toEqual(0);
            expect(answer.says("refused ")).toEqual(false);
        });
        test("one mod in two ecosystems is refused, with the line that settles it", () -> {
            GameFolder.Resolved answer = twice().resolve();
            expect(answer.exit).toEqual(1);
            expect(answer.says("refused mods.same-mod-unsettled ic2: ")).toEqual(true);
            expect(answer.says("fix mods.same-mod-unsettled ic2: [mods.prefer] ic2 = \"classic\"")).toEqual(true);
        });
        test("the copy the player chooses runs and the other is left out", () -> {
            GameFolder.Resolved answer = twice().text("lazuria.toml", "[mods.prefer]\nic2 = \"classic\"\n").resolve();
            expect(answer.exit).toEqual(0);
            expect(answer.report.contains("kept ic2.zip; not loaded: mods/ic2-125.zip")).toEqual(true);
        });
        test("a dry run answers the same and writes no plan", () -> {
            GameFolder dry = twice();
            GameFolder written = twice();
            expect(dry.resolve("--dry-run").exit).toEqual(written.resolve().exit);
            expect(dry.holds("resolver-plan.json")).toEqual(false);
            expect(written.holds("resolver-plan.json")).toEqual(true);
        });
    }

    /** IndustrialCraft as a jar-mod and as a 1.2.5 mod. */
    private static GameFolder twice() {
        return new GameFolder().mod("ic2.zip", "mod_IC2.class", "").text("jarmods.list", "ic2.zip\n")
                .mod("mods/ic2-125.zip", "mod_IC2.class", "getVersion load");
    }
}
