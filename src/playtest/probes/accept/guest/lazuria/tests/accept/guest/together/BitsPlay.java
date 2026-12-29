package lazuria.tests.accept.guest.together;

import java.util.List;
import lazuria.multiplayer.game.server.Host;

/**
 * What flies off a block a guest digs: of a block of Thaumcraft's from that mod's own texture file, of the game's from its
 * terrain ({@link Bits}). The picture is the one 1.2.5 takes, the block's for its underside and metadata.
 */
final class BitsPlay extends Script {
    private static final String OWN = "/thaumcraft/resources/blocks.png";
    private static final String GAME = "/terrain.png";
    /** A block and its metadata, and the file and picture of its bits: a greatwood log, a silverwood log, stone. */
    private static final int[][] BLOCKS = {{own(247), 5, 237}, {own(247), 0, 232}, {1, 0, 1}};

    /** The quarters of a greatwood trunk, by metadata from 6 on: bark without, one log cut across on top and within. */
    private static final String[] QUARTERS = {"228,228,230,224,229,224", "226,226,224,229,230,224", "227,227,229,224,224,230",
            "225,225,224,230,224,229"};

    BitsPlay(Host host, List<Mate> mates) {
        super(host, mates);
        then(this::floor);
        join(mates.get(0), 0.5, -1.5);
        join(mates.get(1), 2.5, -1.5);
        then(() -> {
            for (int i = 0; i < BLOCKS.length; i++) {
                world.setBlock(i * 2, Y, 2, BLOCKS[i][0], BLOCKS[i][1]);
            }
        });
        rest(30);
        then(() -> {
            for (int i = 0; i < BLOCKS.length; i++) {
                String[] bits = mates.get(1).act("bits " + i * 2 + " " + Y + " 2").split(" ");
                boolean mods = BLOCKS[i][0] > 1;
                boolean holds = bits[0].equals(String.valueOf(BLOCKS[i][2])) && bits[1].contains(OWN) == mods
                        && (mods || bits[1].replace(GAME, "").replace(",", "").isEmpty());
                String told = "bits of " + BLOCKS[i][0] + ":" + BLOCKS[i][1] + " are picture " + bits[0] + " of " + bits[1];
                if (holds) {
                    ok(told);
                } else {
                    fail(told);
                }
            }
            for (int[] quarter : new int[][] {{0, 5, 9}, {1, 5, 7}, {0, 6, 8}, {1, 6, 6}}) {
                world.setBlock(quarter[0], Y, quarter[1], own(247), quarter[2]);
            }
        });
        rest(20);
        then(() -> {
            StringBuilder wrong = new StringBuilder();
            for (int[] quarter : new int[][] {{0, 5, 9}, {1, 5, 7}, {0, 6, 8}, {1, 6, 6}}) {
                String sides = mates.get(1).act("sides " + quarter[0] + " " + Y + " " + quarter[1]);
                wrong.append(sides.equals(QUARTERS[quarter[2] - 6]) ? "" : " " + quarter[2] + " has " + sides);
            }
            if (wrong.length() == 0) {
                ok("the four quarters of a greatwood trunk have the pictures of one log");
            } else {
                fail("the quarters of a greatwood trunk have other pictures:" + wrong);
            }
        });
    }
}
