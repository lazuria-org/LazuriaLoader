package lazuria.tests.accept.guest.together;

import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import lazuria.multiplayer.game.server.Host;
import net.minecraft.block.Block;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.world.World;

/**
 * Whether a mod's machine works ({@code getActive}, IC2's), each tick of a case, for the host and on the guest's client,
 * and the pictures the guest sees on its sides: a machine cut off must stop for the guest too. {@code <trace>.looks} gets
 * a line for each machine, {@code ok} or {@code FAIL}, with how often it went on and what it looked like.
 */
final class LooksCheck {
    /** Ticks a change may take to the guest. */
    private static final int LATE = 4;
    private final Host host;
    private final Mate mate;
    private final HostedGame game;
    private final int[] from;
    private final int[] to;
    private final Map<String, Machine> machines = new TreeMap<>();

    private static final class Machine {
        final Deque<Boolean> lately = new ArrayDeque<>();
        final TreeSet<String> off = new TreeSet<>();
        final TreeSet<String> on = new TreeSet<>();
        String name = "";
        int starts;
        int shownStarts;
        boolean shown;
        int wrong;
        String first;
    }

    LooksCheck(Host host, Mate mate, HostedGame game, int[] origin, int[] box) {
        this.host = host;
        this.mate = mate;
        this.game = game;
        from = new int[] {origin[0] + box[0], origin[1] + box[1], origin[2] + box[2]};
        to = new int[] {origin[0] + box[3], origin[1] + box[4], origin[2] + box[5]};
    }

    void tick(int tick) {
        Map<String, String> own = of(host.world, from, to, false);
        if (own.isEmpty() && machines.isEmpty()) {
            return;
        }
        Map<String, String> shown = new TreeMap<>();
        String answer = mate.act("looks " + from[0] + " " + from[1] + " " + from[2] + " " + to[0] + " " + to[1] + " " + to[2]);
        for (String one : answer.isEmpty() ? new String[0] : answer.split(" ")) {
            shown.put(one.substring(0, one.indexOf('=')), one.substring(one.indexOf('=') + 1));
        }
        own.forEach((place, works) -> {
            Machine m = machines.computeIfAbsent(place, key -> new Machine());
            String[] at = place.split(",");
            m.name = game.blockName(game.block(i(at[0]), i(at[1]), i(at[2]))) + ":" + game.meta(i(at[0]), i(at[1]), i(at[2]));
            boolean on = works.startsWith("1");
            m.starts += on && (m.lately.isEmpty() || !m.lately.getLast()) ? 1 : 0;
            m.lately.addLast(on);
            if (m.lately.size() > LATE) {
                m.lately.removeFirst();
            }
            String look = shown.get(place);
            if (look == null) {
                return; // on its way to the guest
            }
            boolean guest = look.startsWith("1");
            m.shownStarts += guest && !m.shown ? 1 : 0;
            m.shown = guest;
            (guest ? m.on : m.off).add(look.substring(2));
            if (!m.lately.contains(guest)) {
                m.wrong++;
                m.first = m.first == null ? "at tick " + tick + " it is " + (on ? "on" : "off") + ", shown "
                        + (guest ? "on" : "off") : m.first;
            }
        });
    }

    void write(String file) throws IOException {
        StringBuilder out = new StringBuilder();
        machines.forEach((place, m) -> out.append(m.wrong > 0 || m.starts != m.shownStarts ? "FAIL " : "ok ").append(m.name)
                .append(" on ").append(m.starts).append(" times, for the guest ").append(m.shownStarts).append(m.wrong > 0
                        ? "; wrong for " + m.wrong + " ticks: " + m.first : "").append("; sides off ").append(m.off)
                .append(" on ").append(m.on).append('\n'));
        Files.write(Paths.get(file), out.toString().getBytes(StandardCharsets.UTF_8));
    }

    /** {@code x,y,z} of each such machine in the box, to {@code 1} or {@code 0} and, when asked, its six pictures. */
    static Map<String, String> of(World world, int[] from, int[] to, boolean pictures) {
        Map<String, String> out = new TreeMap<>();
        for (Object o : world.blockEntities.toArray()) {
            BlockEntity e = (BlockEntity) o;
            if (e.isRemoved() || e.x < from[0] || e.y < from[1] || e.z < from[2] || e.x > to[0] || e.y > to[1] || e.z > to[2]) {
                continue;
            }
            try {
                Method works = e.getClass().getMethod("getActive");
                works.setAccessible(true);
                StringBuilder look = new StringBuilder((Boolean) works.invoke(e) ? "1" : "0").append(':');
                Block block = Block.BY_ID[world.getBlock(e.x, e.y, e.z)];
                for (int side = 0; pictures && block != null && side < 6; side++) {
                    look.append(side == 0 ? "" : ",").append(block.getSprite(world, e.x, e.y, e.z, side));
                }
                out.put(e.x + "," + e.y + "," + e.z, look.toString());
            } catch (ReflectiveOperationException | ClassCastException none) {
                // no machine that tells whether it works
            }
        }
        return out;
    }

    private static int i(String s) {
        return Integer.parseInt(s);
    }
}
