package lazuria.tests.accept.guest.together;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;
import lazuria.multiplayer.game.server.Host;
import net.minecraft.entity.Entity;
import net.minecraft.entity.mob.player.PlayerEntity;

/**
 * A guest starts an airship with a click on its controller, with one machine after another aboard, and lands it with a
 * second click; another guest looks on. The mod is made for single player: it takes the blocks out of the world and makes
 * each an entity in a small world of its own. The host goes on, and both guests see the blocks it has.
 */
final class AirshipPlay extends Script {
    private static final int CONTROLLER = 195;
    private static final int UP = Y + 2;
    private static final int REACH = 6;
    /** A client's own player is told by its eyes, the host's by its feet. */
    private static final double EYES = 1.62;
    /** A chest, a furnace, Railcraft's item unloader (which looks for carts beside it) and Forestry's engine. */
    private static final String[] CARGO = {"tile.chest", "tile.furnace", "utility.unloader.item", "tile.engine.1"};
    private final Mate a;

    AirshipPlay(Host host, List<Mate> mates) {
        super(host, mates);
        a = mates.get(0);
        then(this::floor);
        join(a, 0.5, -1.5);
        join(mates.get(1), 4.5, -3.5);
        rest(70);
        for (String cargo : CARGO) {
            int[] block = named(cargo);
            if (block == null) {
                System.out.println("PLAY note airship: this pack has no " + cargo);
            } else {
                then(() -> voyage(block[0], block[1]));
            }
        }
    }

    private void voyage(int id, int meta) {
        if (net.minecraft.block.Block.BY_ID[id] == null) {
            System.out.println("PLAY note airship: this pack has no " + id + ":" + meta);
            return;
        }
        String what = id + ":" + meta + " " + net.minecraft.block.Block.BY_ID[id].getTranslationKey();
        then(() -> {
            clear();
            stand(a, 0.5, -1.5);
            for (int x = -1; x <= 1; x++) {
                world.setBlock(x, UP, 0, 5, 0);
            }
        });
        rest(5);
        then(() -> {
            hand(id, meta);
            a.act("use -1 " + UP + " 0 1");
            hand(CONTROLLER, 0);
            a.act("use 1 " + UP + " 0 2");
        });
        rest(20);
        then(() -> look(what + " aboard, before"));
        then(() -> click(what));
        rest(20);
        then(() -> look(what + " aboard, a second later"));
        rest(150);
        then(() -> look(what + " aboard, on its way"));
        if (id == 54) { // once is enough: the other comes in while the ship flies
            then(() -> {
                mates.get(1).player();
                mates.get(1).ask("leave");
                mates.get(1).left();
            });
            rest(20);
            join(mates.get(1), 4.5, -3.5);
            rest(40);
            then(() -> look(what + " aboard, " + mates.get(1).name + " anew"));
            rises(what);
        }
        then(() -> {
            hand(0, 0);
            a.act("interact 1.5 " + (UP + 0.5) + " -0.5"); // the controller is an entity now
        });
        rest(20);
        then(() -> look(what + ", landed"));
        rest(150);
        then(() -> look(what + ", landed for good"));
        then(() -> ok("airship: " + what + ": the host goes on"));
    }

    /** The ship goes up three blocks and down again, as its steersman has it do, with a guest standing on it. */
    private void rises(String what) {
        then(() -> new HostedGame(host, a).teleport(0.5, UP + 1.01, 0.5, 0.0F, 30.0F));
        rest(20);
        for (double way : new double[] {0.05, -0.05}) {
            then(() -> ascent(way));
            for (int i = 0; i < 6; i++) {
                rest(10);
                then(() -> {
                    Entity ship = controller();
                    double shown = Double.parseDouble(a.act("where").split(",")[1]) - EYES;
                    double above = shown - ship.y - 0.5;
                    String line = "airship: " + what + " aboard, moving " + way + ": the ship at " + (float) ship.y + ", "
                            + a.name + " on the host at " + (float) a.player().y + ", on its client " + (float) above + " above it";
                    if (Math.abs(above) < 0.75) {
                        ok(line);
                    } else {
                        fail(line);
                    }
                });
            }
        }
        then(() -> ascent(0));
        rest(10);
        then(() -> look(what + " aboard, back from above"));
        then(() -> stand(a, 0.5, -1.5));
        rest(5);
    }

    private Entity controller() {
        for (Object each : host.world.entities) {
            if (each.getClass().getName().equals("Zeppelin.MasterCraftEntity")) {
                return (Entity) each;
            }
        }
        throw new IllegalStateException("no ship flies");
    }

    private void ascent(double speed) {
        try {
            controller().getClass().getMethod("setAscent", double.class).invoke(controller(), speed);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException(error);
        }
    }

    private void click(String what) {
        hand(0, 0);
        try {
            a.act("use 1 " + UP + " -1 2");
        } catch (IllegalStateException error) {
            fail("airship: " + what + ": the click throws: " + error.getMessage());
        }
    }

    private void hand(int id, int meta) {
        a.act("select 0");
        a.act("hold " + (id == 0 ? "-" : id + ":" + meta + "*1"));
        a.player().inventory.items[0] = id == 0 ? null : HostedGame.stack(new int[] {id, meta, 1});
    }

    private void clear() {
        for (Object each : new ArrayList<Object>(host.world.entities)) {
            if (!(each instanceof PlayerEntity)) {
                ((Entity) each).remove();
            }
        }
        floor();
    }

    /** Which part a guest has over a quarter of a block from where the host has it. */
    private String apart(String places) {
        StringBuilder out = new StringBuilder();
        for (Object each : host.world.entities) {
            Entity part = (Entity) each;
            for (String place : places.trim().split(" ")) {
                if (place.startsWith(part.networkId + "@")) {
                    String[] at = place.substring(place.indexOf('@') + 1).split(",");
                    double off = Math.max(Math.abs(Double.parseDouble(at[0]) - part.x), Math.max(Math.abs(Double.parseDouble(at[1])
                            - part.y), Math.abs(Double.parseDouble(at[2]) - part.z)));
                    if (off > 0.25) {
                        out.append(", ").append(part.getClass().getSimpleName()).append(" off by ").append((float) off);
                    }
                }
            }
        }
        return out.toString();
    }

    private void look(String when) {
        TreeMap<String, Integer> kinds = new TreeMap<>();
        for (Object each : host.world.entities) {
            Entity entity = (Entity) each;
            if (!(entity instanceof PlayerEntity) && Math.abs(entity.x) < 12 && Math.abs(entity.z) < 12) {
                kinds.merge(entity.getClass().getSimpleName(), 1, Integer::sum);
            }
        }
        System.out.println("PLAY note " + when + ": the host has " + kinds);
        for (Mate mate : mates) {
            TreeMap<String, Integer> seen = new TreeMap<>();
            for (String each : mate.act("entities").split(" ")) {
                String[] at = each.substring(each.indexOf('@') + 1).split(",");
                if (each.contains("@") && Math.abs(Integer.parseInt(at[0])) < 12 && Math.abs(Integer.parseInt(at[1])) < 12) {
                    seen.merge(each.substring(0, each.indexOf('@')), 1, Integer::sum);
                }
            }
            System.out.println("PLAY note " + when + ": " + mate.name + " has " + seen);
            int parts = (int) host.world.entities.stream().filter(e -> e.getClass().getName().startsWith("Zeppelin.")).count();
            String[] told = mate.act("ship").split(";", -1);
            String ship = told[0] + apart(told[1]);
            if (ship.equals(parts + " parts, " + parts + " drawn")) {
                ok("airship: " + when + ": " + mate.name + " has " + ship);
            } else {
                fail("airship: " + when + ": of " + parts + " parts of the ship " + mate.name + " has " + ship);
            }
        }
        StringBuilder stand = new StringBuilder();
        for (int y = Y; y < Y + 6; y++) {
            for (Mate mate : mates) {
                String[] shown = mate.act("blocks " + -REACH + " " + y + " " + -REACH + " " + REACH).split(" ");
                for (int i = 0, x = -REACH; x <= REACH; x++) {
                    for (int z = -REACH; z <= REACH; z++, i++) {
                        String hosts = world.block(x, y, z) + ":" + world.meta(x, y, z);
                        if (!hosts.equals(shown[i])) {
                            fail("airship: " + when + ": " + x + " " + y + " " + z + " is " + hosts + ", " + mate.name
                                    + " sees " + shown[i]);
                        } else if (!hosts.equals("0:0") && mate == a) {
                            stand.append(x + " " + y + " " + z + " is " + hosts + "; ");
                        }
                    }
                }
            }
        }
        System.out.println("PLAY note " + when + ": " + stand);
    }
}
