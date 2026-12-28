package lazuria.tests.accept.guest.together;

import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;
import lazuria.multiplayer.game.server.Host;
import net.minecraft.block.Block;

/**
 * Two guests with one store open, both clicking in it at the same time and picking up what lies at
 * their feet: what each sees when both have closed it is what
 * the host holds. Free play meets this seldom; here it is all there is.
 */
final class SharedPlay extends Script {
    private static final int ROUNDS = 25;
    private static final int CLICKS = 24;
    private static final int[][] STACKS = {{4, 0, 64}, {17, 0, 20}, {17, 1, 20}, {265, 0, 64}, {278, 0, 1}, {332, 0, 16}, {35, 5, 7}};
    private final Random random = new Random(Long.getLong("accept.seed", 7));
    private final Map<String, Integer> wrong = new TreeMap<>();

    SharedPlay(Host host, List<Mate> mates) {
        super(host, mates);
        then(this::floor);
        join(mates.get(0), 0.5, -1.5);
        join(mates.get(1), 0.5, 2.5);
        then(this::floor);
        rest(70);
        store("a chest", 54, 0);
        for (int id = 1; id < Block.BY_ID.length; id++) {
            String type = Block.BY_ID[id] == null ? "" : Block.BY_ID[id].getClass().getSimpleName();
            if (type.equals("BlockEnderChest")) {
                store("an Ender Chest", id, 0);
            } else if (type.equals("BlockIronChest")) {
                store("an iron chest", id, 0);
            }
        }
    }

    private void store(String name, int id, int meta) {
        then(() -> {
            floor();
            world.setBlock(0, Y, 0, id, meta);
        });
        rest(5);
        for (int round = 0; round < ROUNDS; round++) {
            then(() -> {
                for (Mate mate : mates) {
                    HostedGame game = new HostedGame(host, mate);
                    stand(mate, 0.5, mate == mates.get(0) ? -1.5 : 2.5);
                    for (int slot = 0; slot < 36; slot++) {
                        game.give(slot, random.nextInt(3) == 0 ? STACKS[random.nextInt(STACKS.length)] : null);
                    }
                    game.hold(null);
                }
            });
            rest(4);
            then(() -> {
                for (Mate mate : mates) {
                    mate.act("select 0");
                    mate.act("use 0 " + Y + " 0 1");
                    mate.act("declare");
                }
            });
            rest(4);
            for (int click = 0; click < CLICKS; click++) {
                then(() -> {
                    for (Mate mate : mates) {
                        int slots = mate.player().menu.slots.size();
                        if (random.nextInt(4) == 0) { // it lies at its feet: picked up with the store open
                            net.minecraft.entity.ItemEntity thing = new net.minecraft.entity.ItemEntity(host.world, mate.player().x,
                                    Y + 0.5, mate.player().z, HostedGame.stack(STACKS[random.nextInt(STACKS.length)]));
                            thing.pickUpDelay = random.nextInt(3);
                            host.world.addEntity(thing);
                        }
                        for (int n = random.nextInt(3); n > 0; n--) {
                            mate.act("click " + random.nextInt(slots) + " " + random.nextInt(2) + " " + (random.nextInt(5) < 2));
                        }
                    }
                });
                rest(random.nextInt(2));
            }
            rest(6);
            then(() -> {
                look(name, "open");
                mates.forEach(mate -> mate.act("close"));
            });
            rest(8);
            then(() -> look(name, "closed"));
        }
        then(() -> {
            for (String each : new String[] {name + ", open", name + ", closed"}) {
                if (wrong.getOrDefault(each, 0) == 0) {
                    ok("shared: " + each + ": both see what the host has, " + ROUNDS + " times");
                } else {
                    fail("shared: " + each + ": seen otherwise " + wrong.get(each) + " times of " + 2 * ROUNDS);
                }
            }
        });
    }

    private void look(String name, String when) {
        for (Mate mate : mates) {
            String other = seesOther(mate);
            if (other != null && wrong.merge(name + ", " + when, 1, Integer::sum) < 4) {
                System.out.println("PLAY note " + name + ", " + when + ": " + mate.name + " sees " + other);
            }
        }
    }
}
