package lazuli.loader.tool.worldkit.game;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * One plot or fixture: a rectangle beside a street, in local coordinates {@code (u, y, v)}: {@code u}
 * along the street (+x), {@code v} away from it, {@code y} up from the floor surface ({@code y = 1} is
 * the first block above the floor). Row {@code v = 0} is the front row, two blocks from the street's
 * centre line, where the stations bots use stand. It records what the builder placed for the lot
 * metadata file.
 */
final class Lot {
    final String name;
    final String kind;
    final String mod;
    String title;
    final int width;
    int depth;
    int x0;
    int zFront;
    int dir;
    int floor;
    int streetZ;
    final List<Map<String, Object>> stations = new ArrayList<>();
    final List<Map<String, Object>> entities = new ArrayList<>();
    /** Dropped items on show: world {@code x, y, z}, item id, damage. */
    final List<int[]> displays = new ArrayList<>();
    /** Entity keys of the archive its mod only draws through (no pen; listed on the board). */
    final List<String> standIns = new ArrayList<>();
    final List<String> failures = new ArrayList<>();
    final Map<String, Object> facts = new LinkedHashMap<>();

    Lot(String name, String kind, String mod, int width, int depth) {
        this.name = name;
        this.kind = kind;
        this.mod = mod;
        this.title = mod;
        this.width = width;
        this.depth = depth;
    }

    int x(int u) {
        return x0 + u;
    }

    int y(int y) {
        return floor + y;
    }

    int z(int v) {
        return zFront + dir * v;
    }

    /** A world yaw from a local one (0: facing away from the street). */
    float yaw(float local) {
        return dir > 0 ? local : local + 180F;
    }

    /** The sign rotation that faces the street. */
    int signToStreet() {
        return dir > 0 ? 8 : 0;
    }

    /** World bounds {@code [x0, y0, z0, x1, y1, z1]}, the fence included. */
    int[] bounds(int height) {
        int za = z(-1);
        int zb = z(depth);
        return new int[] {x(-1), floor, Math.min(za, zb), x(width), floor + height, Math.max(za, zb)};
    }

    /** Where a bot stands to use a front-row spot: on the street, in front of it. */
    int[] post(int u) {
        return new int[] {x(u), floor + 1, streetZ};
    }

    /** Records a station: a block a bot or a scene uses, with its role and what it holds. */
    Map<String, Object> station(int u, int y, int v, int block, int meta, String role) {
        Map<String, Object> s = new LinkedHashMap<>();
        s.put("pos", new int[] {x(u), y(y), z(v)});
        s.put("block", block);
        s.put("meta", meta);
        s.put("role", role);
        s.put("post", post(u));
        stations.add(s);
        return s;
    }
}
