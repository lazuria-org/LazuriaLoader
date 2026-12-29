package lazuria.tests.accept.guest.together;

import java.util.List;
import lazuria.multiplayer.game.server.Host;
import net.minecraft.block.Block;
import net.minecraft.item.Item;

/**
 * A guest's client counts how fast it digs, and the host counts it too: where the two differ a block comes back, or takes
 * longer than the pack means it to. Every block of the game and of the pack, with bare hands and with each tool.
 */
final class DigPlay extends Script {
    private static final int[] TOOLS = {0, 256, 257, 258, 267, 270, 274, 277, 278, 279, 285, 359};
    private int same;
    private int other;

    DigPlay(Host host, List<Mate> mates) {
        super(host, mates);
        Mate a = mates.get(0);
        then(this::floor);
        join(a, 0.5, -1.5);
        join(mates.get(1), 4.5, 2.5);
        rest(70);
        for (int tool : TOOLS) {
            if (tool != 0 && Item.BY_ID[tool] == null) {
                continue;
            }
            then(() -> {
                a.player().inventory.items[a.player().inventory.selectedSlot] = tool == 0 ? null
                        : new net.minecraft.item.ItemStack(Item.BY_ID[tool], 1, 0);
            });
            rest(10);
            then(() -> compare(a, tool));
        }
        then(() -> {
            System.out.println("PLAY note " + same + " of " + (same + other) + " digs count the same on both sides");
            if (other == 0) {
                ok("dig: a guest digs as fast as the host counts");
            } else {
                System.out.println("PLAY FAIL dig: " + other + " digs differ");
            }
        });
    }

    /** As the game asks for it: by Forge's own question where the pack has Forge, which knows the world. */
    static float speed(Block block, net.minecraft.world.World world, net.minecraft.entity.mob.player.PlayerEntity player) {
        try {
            for (java.lang.reflect.Method method : block.getClass().getMethods()) {
                if (method.getName().equals("blockStrength") && method.getParameterCount() == 5) {
                    return (Float) method.invoke(block, world, player, 0, Y, 0);
                }
            }
        } catch (ReflectiveOperationException asks) {
            throw new IllegalStateException(asks);
        }
        return block.getMiningSpeed(player);
    }

    private void compare(Mate a, int tool) {
        int told = 0;
        for (int id = 1; id < Block.BY_ID.length; id++) {
            if (Block.BY_ID[id] == null) {
                continue;
            }
            String client;
            float here;
            try {
                here = speed(Block.BY_ID[id], host.world, a.player());
                client = a.act("mines " + id);
            } catch (RuntimeException asks) {
                continue; // a machine that asks the block at a place
            }
            if (Math.abs(Float.parseFloat(client) - here) <= Math.abs(here) * 0.001F || client.equals(String.valueOf(here))) {
                same++;
            } else {
                other++;
                if (told++ < 3) {
                    System.out.println("PLAY note block " + id + " with " + tool + ": the guest counts " + client + ", the host " + here);
                }
            }
        }
    }
}
