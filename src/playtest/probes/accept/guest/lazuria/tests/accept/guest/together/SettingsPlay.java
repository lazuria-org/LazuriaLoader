package lazuria.tests.accept.guest.together;

import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import lazuria.core.Hooks;
import lazuria.multiplayer.game.server.Host;
import net.minecraft.block.Block;

/**
 * Each screen a block of a Beta mod opens for a guest: what its buttons and a typed digit change in the guest's copy of
 * the machine must be so on the host too. A single-player mod's screen sets its machine and tells nobody.
 */
final class SettingsPlay extends Script {
    private static final int BUTTONS = 40;
    private final Mate a;
    private final TreeSet<String> seen = new TreeSet<>();

    SettingsPlay(Host host, List<Mate> mates) {
        super(host, mates);
        a = mates.get(0);
        then(this::floor);
        join(a, 0.5, -1.5);
        join(mates.get(1), 4.5, 6.5);
        then(this::floor);
        rest(70);
        for (int id = 1; id < Block.BY_ID.length; id++) {
            Block block = Block.BY_ID[id];
            String type = block == null ? "" : block.getClass().getName();
            // the bridge's own stand for 1.2.5's blocks, which no player has
            if (block != null && !type.startsWith("net.minecraft.") && !type.startsWith("C_") && !type.startsWith("lazuria.")
                    && !lazuria.core.KeptOut.contains(id) && !Boolean.TRUE.equals(Hooks.fire("hosting.era-class",
                    type).result()) && lazuria.multiplayer.game.modcode.SideSplit.modClass(block.getClass())) {
                int each = id;
                then(() -> open(each));
            }
        }
        then(() -> System.out.println("PLAY note " + seen.size() + " screens: " + seen));
    }

    private void open(int id) {
        a.act("close");
        game().heal(20); // the machine before it may hurt: a dead guest opens nothing
        floor();
        world.setBlock(0, Y, 0, 0, 0);
        stand(a, 0.5, -1.5);
        int[] item = {id, 0, 1};
        a.act("select 0");
        if (net.minecraft.item.Item.BY_ID[id] != null) { // a block a mod sets by itself has none
            a.act("hold " + HostedGame.text(item));
            a.act("use 0 " + (Y - 1) + " 0 1");
        }
        if (world.block(0, Y, 0) != id) {
            world.setBlock(0, Y, 0, id, 0);
        }
        rest(3);
        then(() -> {
            use();
            rest(3);
            then(() -> {
                String screen = a.act("screen");
                if (screen.isEmpty() && a.hostScreen() != null) {
                    fail(Block.BY_ID[id].getClass().getName() + " " + id + ": the host opened "
                            + a.hostScreen().getClass().getName() + ", the guest nothing");
                }
                if (!screen.isEmpty() && !Boolean.TRUE.equals(Hooks.fire("hosting.era-class", screen).result())
                        && seen.add(screen)) {
                    String at = Block.BY_ID[id].getClass().getName() + " " + id + " " + screen;
                    System.out.println("PLAY note " + at + " buttons " + a.act("buttons") + ", the host has "
                            + (a.hostScreen() == null ? "none" : a.hostScreen().getClass().getName()));
                    for (String button : a.act("buttons").trim().split(" ")) {
                        if (!button.isEmpty() && Integer.parseInt(button) < BUTTONS) {
                            input(at + " button " + button, "button " + button, screen);
                            early(at + " button " + button, "button " + button, screen);
                        }
                    }
                    input(at + " key 7", "type 8 " + (int) '7', screen);
                }
            });
        });
    }

    private HostedGame game() {
        return new HostedGame(host, a);
    }

    private void use() {
        game().heal(20);
        a.act("select 8");
        a.act("hold -");
        a.act("use 0 " + Y + " 0 1");
    }

    private void input(String what, String act, String screen) {
        then(() -> {
            if (!a.act("screen").equals(screen)) {
                use();
                rest(3);
            }
            then(() -> {
                if (!a.act("screen").equals(screen)) {
                    return;
                }
                Map<String, String> before = read(a.act("fields 0 " + Y + " 0"));
                a.act(act);
                Map<String, String> after = read(a.act("fields 0 " + Y + " 0"));
                Map<String, String> set = new TreeMap<>(after);
                set.entrySet().removeIf(each -> each.getValue().equals(before.get(each.getKey())));
                set.remove("readyAdd"); // TF2's teleporter was read from the host's data just now: no button's
                // at once: a machine's next tick may take the setting up and clear it
                Map<String, String> there = read(fields(host.world.getBlockEntity(0, Y, 0)));
                for (Map.Entry<String, String> each : set.entrySet()) {
                    String line = what + " sets " + each.getKey() + " " + before.get(each.getKey()) + " to " + each.getValue();
                    if (each.getValue().equals(there.get(each.getKey()))) {
                        ok(line);
                    } else {
                        fail(line + ", the host has " + there.get(each.getKey()));
                    }
                }
                rest(5);
            });
        });
    }

    /**
     * The same as the screen opens, before the host's word of its numbers can have come ({@code MovedFields.numbers}): that
     * word tells how things stood, and must not put back for good what the guest has just set.
     */
    private void early(String what, String act, String screen) {
        then(() -> {
            a.act("close");
            use();
            if (!a.act("screen").equals(screen)) {
                return;
            }
            Map<String, String> before = read(a.act("fields 0 " + Y + " 0"));
            a.act(act);
            Map<String, String> set = new TreeMap<>(read(a.act("fields 0 " + Y + " 0")));
            set.entrySet().removeIf(each -> each.getValue().equals(before.get(each.getKey())));
            set.remove("readyAdd");
            rest(10);
            then(() -> {
                Map<String, String> guests = read(a.act("fields 0 " + Y + " 0"));
                Map<String, String> hosts = read(fields(host.world.getBlockEntity(0, Y, 0)));
                for (Map.Entry<String, String> each : set.entrySet()) {
                    String line = what + " as the screen opens sets " + each.getKey() + " " + before.get(each.getKey()) + " to "
                            + each.getValue() + ", ten ticks later the guest has " + guests.get(each.getKey()) + ", the host "
                            + hosts.get(each.getKey());
                    if (java.util.Objects.equals(guests.get(each.getKey()), hosts.get(each.getKey()))
                            && !before.get(each.getKey()).equals(hosts.get(each.getKey()))) {
                        ok(line);
                    } else {
                        fail(line);
                    }
                }
            });
        });
    }

    static Map<String, String> read(String text) {
        Map<String, String> out = new TreeMap<>();
        for (String each : text.split("\n")) {
            int is = each.indexOf('=');
            if (is > 0) {
                out.put(each.substring(0, is), each.substring(is + 1));
            }
        }
        return out;
    }

    /** The numbers, switches and names a mod's block entity or creature keeps, a line each. */
    static String fields(Object entity) {
        StringBuilder out = new StringBuilder();
        for (Class<?> type = entity == null ? null : entity.getClass(); type != null
                && lazuria.multiplayer.game.modcode.SideSplit.modClass(type);
                type = type.getSuperclass()) {
            for (Field field : type.getDeclaredFields()) {
                Class<?> of = field.getType();
                if (Modifier.isStatic(field.getModifiers()) || !of.isPrimitive() && of != String.class
                        && !(of.isArray() && of.getComponentType().isPrimitive() && of != byte[].class)) {
                    continue;
                }
                try {
                    field.setAccessible(true);
                    Object value = field.get(entity);
                    StringBuilder text = new StringBuilder();
                    for (int i = 0; value != null && of.isArray() && i < Math.min(16, Array.getLength(value)); i++) {
                        text.append(Array.get(value, i)).append(',');
                    }
                    out.append(field.getName()).append('=').append(of.isArray() ? text : String.valueOf(value).replace('\n', ' '))
                            .append('\n');
                } catch (IllegalAccessException unread) {
                    throw new IllegalStateException(unread);
                }
            }
        }
        return out.toString();
    }
}
