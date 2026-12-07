package lazuli.loader.tool.worldkit;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

/**
 * Turns a built world's {@code lots.json} into test inputs:
 * {@code java -cp LOADER_JAR lazuli.loader.tool.worldkit.Scenes LOTS OUT [WORLD]} writes
 * {@code OUT/scenes/<lot>.twin} (one twin scene per lot, format {@code twin-scene 1} plus the keys
 * described in {@link SceneText}) and {@code OUT/plans/<lot>.json} (a station plan for the load bots:
 * one bot per station, roles from the lot, waypoints along the roads), plus {@code OUT/index.tsv}.
 */
public final class Scenes {
    private Scenes() {
    }

    public static void main(String[] args) throws IOException {
        Node doc = Node.read(Paths.get(args[0]));
        Path out = Paths.get(args[1]);
        String world = args.length > 2 ? args[2] : doc.str("name", "city");
        Files.createDirectories(out.resolve("scenes"));
        Files.createDirectories(out.resolve("plans"));
        List<String> index = new ArrayList<>();
        index.add("lot\tkind\tstations\tscene\tplan");
        for (Node lot : doc.list("lots")) {
            String slug = slug(lot.str("name", "lot"));
            String scene = SceneText.scene(lot, slug, world);
            Files.write(out.resolve("scenes/" + slug + ".twin"), scene.getBytes(StandardCharsets.UTF_8));
            String plan = PlanText.plan(lot, 0);
            Files.write(out.resolve("plans/" + slug + ".json"), plan.getBytes(StandardCharsets.UTF_8));
            index.add(lot.str("name", "?") + "\t" + lot.str("kind", "?") + "\t" + lot.list("stations").size()
                    + "\tscenes/" + slug + ".twin\tplans/" + slug + ".json");
        }
        Files.write(out.resolve("index.tsv"), index, StandardCharsets.UTF_8);
        System.out.println("scenes and plans for " + (index.size() - 1) + " lots in " + out);
    }

    /** A file-safe lower-case name. */
    public static String slug(String name) {
        String s = name.toLowerCase().replaceAll("[^a-z0-9]+", "-").replaceAll("(^-|-$)", "");
        return s.length() > 60 ? s.substring(0, 60) : s;
    }
}
