package lazuria.tests.accept.guest.together;

import java.util.List;
import lazuria.multiplayer.game.server.Host;
import net.minecraft.block.Block;
import net.minecraft.block.entity.BlockEntity;

/**
 * The piston of a running BuildCraft engine ({@code guests125 --play=stroke}): a guest that saw it start, one that comes
 * while it runs, and one that comes first after the host was started again with it running, each sees it where it is on the
 * host, tick by tick.
 */
final class StrokePlay extends Script {
    private static final int TORCH = 76;
    private static final int LOOK = 200;
    private final Mate a;
    private final Mate b;

    StrokePlay(Host host, List<Mate> mates) {
        super(host, mates);
        a = mates.get(0);
        b = mates.get(1);
        if (Boolean.getBoolean("accept.again")) {
            then(() -> b.ask("join"));
            until(2400, b::arrived, () -> fail("stroke: " + b.name + " did not come in"));
            look("started again, the first that comes", b);
            then(() -> a.ask("join"));
            until(2400, a::arrived, () -> fail("stroke: " + a.name + " did not come in"));
            look("started again, the second", a);
            return;
        }
        then(this::floor);
        join(a, 0.5, -1.5);
        then(this::floor);
        then(() -> {
            world.setBlock(0, Y + 1, 2, block("factory.BlockPump"), 0); // an engine moves for a machine alone
            world.setBlock(0, Y, 2, block("energy.BlockEngine"), 0);
        });
        rest(3);
        then(() -> {
            BlockEntity engine = host.world.getBlockEntity(0, Y, 2);
            try {
                engine.getClass().getMethod("switchOrientation").invoke(engine); // as its mod turns it where it is set down
            } catch (ReflectiveOperationException error) {
                throw new IllegalStateException(error);
            }
            world.setBlock(1, Y, 2, TORCH, 5);
        });
        rest(60);
        look("the one that saw it start", a);
        then(() -> b.ask("join"));
        until(2400, b::arrived, () -> fail("stroke: " + b.name + " did not come in"));
        look("the one that came while it runs", b);
    }

    private static int block(String name) {
        for (int id = 1; id < Block.BY_ID.length; id++) {
            if (Block.BY_ID[id] != null && Block.BY_ID[id].getClass().getName().endsWith("buildcraft." + name)) {
                return id;
            }
        }
        throw new IllegalStateException("the pack has no buildcraft." + name);
    }

    private void look(String who, Mate mate) {
        int[] off = {0, 0, 0};
        float[] most = {0};
        StringBuilder first = new StringBuilder();
        rest(3);
        then(() -> stand(mate, mate == a ? 0.5 : 3.5, -1.5));
        for (int tick = 0; tick < LOOK; tick++) {
            then(() -> {
                BlockEntity engine = host.world.getBlockEntity(0, Y, 2);
                String own = engine(engine);
                String shown = mate.act("engine 0 " + Y + " 2");
                float here = number(own);
                float there = number(shown);
                float apart = Math.abs(here - there);
                apart = Math.min(apart, 1 - apart); // the end of one stroke is the start of the next
                most[0] = Math.max(most[0], apart);
                off[0] += apart > 0.1F ? 1 : 0;
                off[1] += here > 0 ? 1 : 0;
                if (apart > 0.1F && first.length() == 0) {
                    first.append(", first ").append(line(own)).append(" shown as ").append(line(shown));
                }
            });
            rest(1);
        }
        then(() -> {
            String what = "stroke: " + who + " sees the piston elsewhere in " + off[0] + " of " + LOOK + " ticks, by " + most[0]
                    + " at most; it moved in " + off[1] + first;
            if (off[0] <= 2 && off[1] > 20) {
                ok(what);
            } else {
                fail(what);
            }
        });
    }

    /** What the block entity keeps, and the part of it that has the piston. */
    static String engine(Object entity) {
        try {
            return SettingsPlay.fields(entity) + (entity == null ? "" : SettingsPlay.fields(entity.getClass().getField("engine")
                    .get(entity)));
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException(error);
        }
    }

    private static float number(String fields) {
        for (String line : fields.split("\n")) {
            if (line.startsWith("progress=")) {
                return Float.parseFloat(line.substring(9));
            }
        }
        return -1;
    }

    private static String line(String fields) {
        StringBuilder out = new StringBuilder();
        for (String line : fields.split("\n")) {
            out.append(line.matches("(progress|progressPart|serverPistonSpeed|energy|energyStage|lastPower|isRunning).*")
                    ? line + " " : "");
        }
        return out.toString();
    }
}
