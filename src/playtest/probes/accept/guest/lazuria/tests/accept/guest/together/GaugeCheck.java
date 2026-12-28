package lazuria.tests.accept.guest.together;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lazuria.multiplayer.game.server.Host;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.inventory.Inventory;

/**
 * At a case's end the guest opens each machine it built, and what its screen draws from ({@link Gauges}) is compared
 * with the host's own of the last ticks: {@code <trace>.gauges} gets a line for each number, {@code ok} or {@code FAIL}.
 */
final class GaugeCheck {
    private static final int LOOK = 30;
    /** Ticks a number may take to the guest's screen. */
    private static final int LATE = 6;
    private static final int MOST = 8;
    private final Host host;
    private final Mate mate;
    private final HostedGame game;
    private final String file;
    private final Deque<int[]> machines = new ArrayDeque<>();
    private final Map<String, List<Double>> lately = new HashMap<>();
    private final Map<String, String> bad = new java.util.TreeMap<>();
    private final java.util.Set<String> asked = new java.util.TreeSet<>();
    private int[] at;
    private int ticks;
    private int slot;

    GaugeCheck(Host host, Mate mate, HostedGame game, String file, int[] origin, int[] box) {
        this.host = host;
        this.mate = mate;
        this.game = game;
        this.file = file;
        for (int x = box[0]; x <= box[3]; x++) {
            for (int y = Math.max(0, box[1]); y <= box[4]; y++) {
                for (int z = box[2]; z <= box[5]; z++) {
                    int[] place = {origin[0] + x, origin[1] + y, origin[2] + z};
                    BlockEntity entity = entity(place);
                    if (entity instanceof Inventory && machines.size() < MOST && !Gauges.of(entity).isEmpty()) {
                        machines.add(place);
                    }
                }
            }
        }
    }

    private BlockEntity entity(int[] place) {
        return host.world.getBlockEntity(place[0], place[1], place[2]);
    }

    /** One tick; true once every machine was looked at. */
    boolean tick() throws IOException {
        if (at == null) {
            at = machines.poll();
            if (at == null) {
                return true;
            }
            slot = mate.player().inventory.selectedSlot;
            int empty = 0;
            while (empty < 9 && mate.player().inventory.items[empty] != null) {
                empty++;
            }
            if (empty == 9) {
                at = null; // no empty hand to open it with
                return false;
            }
            mate.act("select " + empty);
            game.use(at[0], at[1], at[2], 1);
            ticks = 0;
            lately.clear();
            asked.clear();
            bad.clear();
            return false;
        }
        ticks++;
        int[] shown = shown();
        Map<String, Double> own = Gauges.of(entity(shown));
        own.forEach((name, value) -> {
            List<Double> values = lately.computeIfAbsent(name, k -> new ArrayList<>());
            values.add(value);
            if (values.size() > LATE) {
                values.remove(0);
            }
        });
        String screen = ticks == 2 ? mate.act("screen") : "open";
        if (screen.isEmpty()) {
            at = null; // opens no screen
            return false;
        }
        if (ticks > LATE && ticks % LATE == 0) {
            compare(mate.act("gauges " + shown[0] + " " + shown[1] + " " + shown[2]));
        }
        if (ticks == LOOK) {
            mate.act("close");
            mate.act("select " + slot);
            write();
            at = null;
        }
        return false;
    }

    /** Where the block entity stands that the open menu works on: a machine of many blocks opens its middle one's. */
    private int[] shown() {
        Object menu = mate.player().menu;
        for (java.lang.reflect.Field field : menu.getClass().getDeclaredFields()) {
            try {
                field.setAccessible(true);
                Object held = java.lang.reflect.Modifier.isStatic(field.getModifiers()) ? null : field.get(menu);
                if (held instanceof BlockEntity) {
                    return new int[] {((BlockEntity) held).x, ((BlockEntity) held).y, ((BlockEntity) held).z};
                }
            } catch (IllegalAccessException | RuntimeException unread) {
                // the block that was clicked stands for it
            }
        }
        return at;
    }

    private void compare(String shown) {
        for (String gauge : shown.isEmpty() ? new String[0] : shown.split(" ")) {
            int eq = gauge.indexOf('=');
            String name = gauge.substring(0, eq);
            double value = Double.parseDouble(gauge.substring(eq + 1));
            List<Double> values = lately.get(name);
            asked.add(name);
            if (values == null) {
                continue;
            }
            double least = java.util.Collections.min(values);
            double most = java.util.Collections.max(values);
            double step = 0.0;
            for (int i = 1; i < values.size(); i++) {
                step = Math.max(step, Math.abs(values.get(i) - values.get(i - 1)));
            }
            if (value < least - step - 1e-3 || value > most + step + 1e-3) {
                bad.putIfAbsent(name, "the host " + least + (least == most ? "" : " to " + most) + ", the guest " + value);
            }
        }
    }

    private void write() throws IOException {
        StringBuilder out = new StringBuilder();
        String block = game.blockName(game.block(at[0], at[1], at[2])) + ":" + game.meta(at[0], at[1], at[2]);
        for (String name : asked) {
            out.append(bad.containsKey(name) ? "FAIL " : "ok ").append(block).append(' ').append(name).append(' ')
                    .append(bad.getOrDefault(name, "")).append('\n');
        }
        Files.write(Paths.get(file), out.toString().getBytes(StandardCharsets.UTF_8), StandardOpenOption.CREATE,
                StandardOpenOption.APPEND);
    }
}
