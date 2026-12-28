package lazuria.tests.accept.guest.together;

import java.util.List;
import lazuria.multiplayer.game.server.Host;
import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;

/**
 * One guest digs out each block of the cases, another stands by: both see the hole, the same drop, and bits of that very
 * block fly. A block above 255 is the point, in a pack that keeps wide numbers its own way: its number and its metadata
 * travel in one number of the break event. Wool of three colours stands for the game's own.
 */
final class BreakPlay extends Script {
    private static final int LONGEST = 260;
    private final Mate digger;
    private final Mate by;
    /** The most bits of the block and of any other each saw at once. */
    private final int[][] bits = new int[2][2];
    private int played;
    private int wide;

    BreakPlay(Host host, List<Mate> mates) {
        super(host, mates);
        digger = mates.get(0);
        by = mates.get(1);
        then(this::floor);
        join(digger, 0.5, -1.5);
        join(by, 0.5, 2.5);
        then(this::floor);
        rest(70);
        then(() -> {
            for (int colour : new int[] {0, 3, 14}) {
                block(35, colour);
            }
            for (int[] each : blocks()) {
                block(each[0], each[1]);
            }
        });
        then(() -> System.out.println("PLAY note " + played + " blocks dug out, " + wide + " of them above 255"));
    }

    private void block(int id, int meta) {
        then(() -> {
            world.setBlock(0, Y, 0, 0, 0);
            for (Object each : host.world.entities.toArray()) {
                if (each instanceof ItemEntity) {
                    ((Entity) each).remove();
                }
            }
            stand(digger, 0.5, -1.5);
            stand(by, 0.5, 2.5);
        });
        rest(45); // both land, and the last bits before are gone: one flies up to 40 ticks
        then(() -> world.setBlock(0, Y, 0, id, meta));
        rest(4);
        then(() -> {
            if (world.block(0, Y, 0) != id) {
                System.out.println("PLAY note " + id + ":" + meta + " does not stand alone on stone");
                return;
            }
            dig(id, world.meta(0, Y, 0));
        });
    }

    private void dig(int id, int meta) {
        String what = id + ":" + meta + " " + Block.BY_ID[id].getTranslationKey() + ": ";
        for (Mate mate : mates) {
            String stands = mate.act("stands 0 " + Y + " 0").split(" ")[0];
            if (!stands.equals(id + ":" + meta)) {
                fail(what + mate.name + " sees " + stands + " before it is dug");
            }
        }
        digger.act("select 0");
        digger.act("hold 278:0*1");
        digger.player().inventory.items[0] = HostedGame.stack(new int[] {278, 0, 1});
        digger.act("aim 0.5 " + (Y + 0.5) + " 0.5");
        digger.act("startmining 0 " + Y + " 0 2");
        bits[0] = new int[2];
        bits[1] = new int[2];
        boolean[] whole = {false};
        until(LONGEST, () -> {
            digger.act("mining 0 " + Y + " 0 2");
            look(id, meta);
            return world.block(0, Y, 0) == 0;
        }, () -> {
            whole[0] = true;
            System.out.println("PLAY note " + what + "a diamond pickaxe does not break it in " + LONGEST + " ticks");
        });
        for (int i = 0; i < 4; i++) {
            rest(1);
            then(() -> look(id, meta));
        }
        then(() -> {
            digger.act("stopmining");
            if (!whole[0]) {
                broken(id, what);
            }
        });
    }

    private void look(int id, int meta) {
        for (int i = 0; i < 2; i++) {
            String[] seen = mates.get(i).act("particles " + id + " " + meta).split(" ");
            bits[i][0] = Math.max(bits[i][0], Integer.parseInt(seen[0]));
            bits[i][1] = Math.max(bits[i][1], Integer.parseInt(seen[1]));
        }
    }

    private void broken(int id, String what) {
        played++;
        wide += id > 255 ? 1 : 0;
        boolean good = true;
        String lies = Sights.drops(host.world, 0.5, Y, 0.5);
        for (int i = 0; i < 2; i++) {
            Mate mate = mates.get(i);
            String hole = mate.act("stands 0 " + Y + " 0");
            String drops = mate.act("drops");
            if (!hole.equals("0:0 none")) {
                fail(what + mate.name + " still sees " + hole);
                good = false;
            }
            if (!drops.equals(lies)) {
                fail(what + mate.name + " sees " + drops + " on the ground, the host has " + lies);
                good = false;
            }
            if (bits[i][0] == 0 || bits[i][1] > 0) {
                fail(what + mate.name + (mate == digger ? " (who dug)" : " (who stood by)") + " saw " + bits[i][0]
                        + " bits of it and " + bits[i][1] + " of something else");
                good = false;
            }
        }
        if (good) {
            ok(what + "hole, " + lies + " and its bits, on both");
        }
    }
}
