package lazuli.loader.tool.worldkit;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * One twin scene per lot ({@code twin-scene 1}). Beyond the keys the twin driver reads ({@code ticks},
 * {@code time}, {@code frames-every}, {@code kit} and the timeline), a lot scene carries keys for the
 * runner and the comparator:
 * <ul>
 * <li>{@code fixture NAME} and {@code world NAME}: the lot, and the built world to copy in as the scene's world;
 * <li>{@code start X Y Z YAW PITCH}: where the subject stands at tick 0 (its first station's post);
 * <li>{@code observe CHANNEL X0 Y0 Z0 X1 Y1 Z1}: {@code blocks}, {@code block-entities}, {@code items}
 * (container contents and dropped items by id and metadata) and {@code entities} inside the lot;
 * <li>{@code pass RULE ...}: {@code same CHANNEL} (equal in every arm once player-independent),
 * {@code conserve-items} (the lot's item total changes only by what players carried across its
 * bounds), {@code menu-opens STATION} (the station's menu opened in every arm), and {@code expect
 * JSON} (a fixture's own expectation, positions in world coordinates).
 * </ul>
 * The timeline walks the subject along the street from post to post, looks at each station, opens
 * it with a right click, holds it open, takes a frame and closes it.
 */
final class SceneText {
    /** Blocks per tick when walking (Beta's walking speed). */
    private static final double WALK = 0.2158;

    private SceneText() {
    }

    static String scene(Node lot, String slug, String world) {
        List<String> head = new ArrayList<>();
        List<String> timeline = new ArrayList<>();
        int[] b = lot.ints("bounds");
        String box = b[0] + " " + b[1] + " " + b[2] + " " + b[3] + " " + b[4] + " " + b[5];
        List<Node> stations = lot.list("stations");
        int[] front = lot.ints("front");
        int[] first = stations.isEmpty() ? new int[] {front[0], front[1], lot.num("street_z", front[2])}
                : stations.get(0).ints("post");
        double[] at = {first[0] + 0.5, first[1], first[2] + 0.5};
        float startYaw = lot.num("dir", 1) > 0 ? 0F : 180F;
        int tick = 10;
        timeline.add("0 section " + lot.str("kind", "lot") + " " + lot.str("mod", "-").replace(' ', '_'));
        Map<String, Integer> kit = new LinkedHashMap<>();
        for (int i = 0; i < stations.size(); i++) {
            Node s = stations.get(i);
            int[] post = s.ints("post");
            double dx = post[0] + 0.5 - at[0];
            if (Math.abs(dx) > 0.3) {
                timeline.add(tick + " look " + (dx > 0 ? -90 : 90) + " 0");
                timeline.add(tick + " walk 1 0");
                tick += (int) Math.round(Math.abs(dx) / WALK);
                timeline.add(tick + " walk 0 0");
                tick += 10;
                at[0] = post[0] + 0.5;
            }
            int[] pos = s.ints("pos");
            timeline.add(tick + " look " + fmt(yaw(at, pos)) + " " + fmt(pitch(at, pos)));
            tick += 5;
            timeline.add(tick + " click right");
            tick += s.num("watch_ticks", 40);
            timeline.add(tick + " frame station-" + i);
            tick += 2;
            timeline.add(tick + " press ESCAPE");
            tick += 10;
            head.add("pass menu-opens " + i + " " + pos[0] + " " + pos[1] + " " + pos[2]);
            if (s.has("item") && s.str("role", "").equals("feed")) {
                kit.merge(s.str("item", "0"), 16, Integer::sum);
            }
        }
        StringBuilder out = new StringBuilder("twin-scene 1\n");
        out.append("name ").append(slug).append('\n');
        out.append("fixture ").append(lot.str("name", "?")).append('\n');
        out.append("world ").append(world).append('\n');
        out.append("start ").append(first[0] + 0.5).append(' ').append(first[1]).append(' ').append(first[2] + 0.5)
                .append(' ').append(fmt(startYaw)).append(" 0\n");
        int ticks = Math.max(tick + 100, 400);
        for (Node e : lot.get("facts").list("expect")) {
            ticks = Math.max(ticks, e.num("within", 0));
        }
        out.append("ticks ").append(ticks).append('\n');
        out.append("time 1000\nframes-every 100\n");
        if (!kit.isEmpty()) {
            out.append("kit");
            for (Map.Entry<String, Integer> e : kit.entrySet()) {
                out.append(' ').append(e.getKey()).append(':').append(e.getValue());
            }
            out.append('\n');
        }
        for (String channel : new String[] {"blocks", "block-entities", "items", "entities"}) {
            out.append("observe ").append(channel).append(' ').append(box).append('\n');
        }
        out.append("pass same blocks\npass same block-entities\npass same items\npass conserve-items\n");
        for (String line : head) {
            out.append(line).append('\n');
        }
        for (Node e : lot.get("facts").list("expect")) {
            out.append("pass expect ").append(Json.write(e.raw())).append('\n');
        }
        for (String line : timeline) {
            out.append(line).append('\n');
        }
        return out.toString();
    }

    /** Beta yaw (0 faces +z, 90 faces -x) from an eye at {@code at} to a block's centre. */
    static float yaw(double[] at, int[] pos) {
        double dx = pos[0] + 0.5 - at[0];
        double dz = pos[2] + 0.5 - at[2];
        return (float) Math.toDegrees(Math.atan2(-dx, dz));
    }

    static float pitch(double[] at, int[] pos) {
        double dx = pos[0] + 0.5 - at[0];
        double dz = pos[2] + 0.5 - at[2];
        double dy = pos[1] + 0.5 - (at[1] + 1.62);
        return (float) Math.toDegrees(-Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
    }

    private static String fmt(float f) {
        return String.valueOf(Math.round(f * 10) / 10.0);
    }
}
