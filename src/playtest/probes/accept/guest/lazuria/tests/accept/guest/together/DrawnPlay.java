package lazuria.tests.accept.guest.together;

import java.util.List;
import lazuria.multiplayer.game.server.Host;
import net.minecraft.block.Block;
import net.minecraft.entity.Entity;

/**
 * One of IC2's Advanced Machines with a damage it does not have, as a command once set it: it stands without its block
 * entity, and its drawing asks that one; and a beam of BuildCraft's that was given no picture. Both guests stay in the world, and come to the place again. That each client's log
 * names the two is the runner's to see.
 */
final class DrawnPlay extends Script {
    private static final int NO_SUCH = 4;

    DrawnPlay(Host host, List<Mate> mates) {
        super(host, mates);
        then(this::floor);
        join(mates.get(0), 0.5, -1.5);
        join(mates.get(1), 4.5, 2.5);
        then(this::floor);
        rest(70);
        then(() -> {
            int id = machine();
            world.setBlock(0, Y, 0, id, NO_SUCH);
            host.world.removeBlockEntity(0, Y, 0);
            world.setBlock(1, Y, 0, 5, 0);
            beam();
            System.out.println("PLAY note " + id + ":" + world.meta(0, Y, 0) + " stands, with "
                    + host.world.getBlockEntity(0, Y, 0));
        });
        for (int round = 0; round < 2; round++) {
            rest(100);
            then(() -> {
                for (Mate mate : mates) { // a beam with no ends given lies at the world's origin, and is drawn when looked at
                    mate.act("aim 0 " + (Y - 40) + " 0");
                }
            });
            rest(40);
            then(() -> {
                for (Mate mate : mates) {
                    String shown = mate.act("stands 0 " + Y + " 0");
                    System.out.println("PLAY note " + mate.name + " has " + shown);
                    mate.player();
                    mate.ask("leave");
                    mate.left();
                }
            });
            rest(40);
            join(mates.get(0), 0.5, -1.5);
            join(mates.get(1), 4.5, 2.5);
            rest(60);
            then(() -> ok("drawn: both guests are in the world again"));
        }
    }

    private void beam() {
        try {
            Entity beam = (Entity) Class.forName("era125.buildcraft.core.EntityLaser").getConstructor(
                    net.minecraft.world.World.class).newInstance(host.world);
            beam.setPosition(2.5, Y + 1, 2.5);
            host.world.addEntity(beam);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("the pack has no BuildCraft", error);
        }
    }

    private static int machine() {
        for (int id = 1; id < Block.BY_ID.length; id++) {
            if (Block.BY_ID[id] != null && Block.BY_ID[id].getClass().getSimpleName().equals("BlockAdvancedMachines")) {
                return id;
            }
        }
        throw new IllegalStateException("the pack has no Advanced Machines");
    }
}
