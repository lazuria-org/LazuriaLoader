package lazuria.tests.accept.guest.together;

import java.util.List;
import lazuria.multiplayer.game.server.Host;
import net.minecraft.block.Block;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;

/**
 * A guest lays an IC2 cable where a machine of another mod stood and its block entity stayed behind: the cable has its own,
 * and is taken from the guest's hand.
 */
final class LeftoverPlay extends Script {
    private static final String MACHINE = "TileEntityBlockBreaker";
    private static final String CABLE = "ItemCable";
    private final Mate a;

    LeftoverPlay(Host host, List<Mate> mates) {
        super(host, mates);
        a = mates.get(0);
        then(this::floor);
        join(a, 0.5, -1.5);
        join(mates.get(1), 6.5, 6.5);
        then(this::floor);
        rest(70);
        then(() -> cable(false));
        then(() -> cable(true));
    }

    private void cable(boolean leftover) {
        String what = "leftover: a cable laid " + (leftover ? "over what another mod's machine left" : "on a free place");
        world.setBlock(0, Y, 0, 0, 0);
        if (leftover && !leave()) {
            fail("leftover: this pack has no " + MACHINE);
            return;
        }
        int item = 256;
        while (item < Item.BY_ID.length && (Item.BY_ID[item] == null || !Item.BY_ID[item].getClass().getSimpleName().equals(CABLE))) {
            item++;
        }
        int id = item;
        rest(5);
        then(() -> {
            BlockEntity there = host.world.getBlockEntity(0, Y, 0);
            if (leftover != (there != null)) {
                fail(what + ": before it there is " + there);
            }
            a.act("select 0");
            a.act("hold " + HostedGame.text(new int[] {id, 0, 4}));
            a.player().inventory.items[0] = new ItemStack(id, 4, 0);
            a.act("use 0 " + (Y - 1) + " 0 1");
        });
        rest(5);
        then(() -> {
            BlockEntity there = host.world.getBlockEntity(0, Y, 0);
            ItemStack left = a.player().inventory.items[0];
            Block block = Block.BY_ID[world.block(0, Y, 0)];
            String line = what + ": " + (block == null ? "no block" : block.getClass().getSimpleName()) + " with "
                    + (there == null ? "nothing" : there.getClass().getSimpleName()) + ", " + (left == null ? 0 : left.size) + " of 4 in the hand";
            if (line.endsWith("BlockCable with TileEntityCable, 3 of 4 in the hand")) {
                ok(line);
            } else {
                fail(line);
            }
        });
    }

    /** The other mod's machine is set, goes, and its block entity is there again without it. */
    private boolean leave() {
        for (int id = 1; id < Block.BY_ID.length; id++) {
            for (int kind = 0; Block.BY_ID[id] != null && Block.BY_ID[id].getClass().getName().endsWith("BlockFactoryMachine") && kind < 16; kind++) {
                world.setBlock(0, Y, 0, id, kind);
                BlockEntity machine = host.world.getBlockEntity(0, Y, 0);
                world.setBlock(0, Y, 0, 0, 0);
                if (machine != null && machine.getClass().getSimpleName().equals(MACHINE)) {
                    machine.cancelRemoval();
                    host.world.getChunkAt(0, 0).blockEntities.put(new BlockPos(0, Y, 0), machine);
                    host.world.blockEntities.add(machine);
                    return true;
                }
            }
        }
        return false;
    }
}
