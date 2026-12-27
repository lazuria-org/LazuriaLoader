package lazuria.tests.accept.guest.together;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import lazuria.multiplayer.game.server.Host;
import lazuria.tests.accept.guest.PackPlay;
import net.minecraft.block.Block;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

/**
 * Every block with a block entity among the cases' blocks and items, as a guest places it: it holds the item, uses it on the floor, waits
 * {@link #WAIT} ticks and opens it with an empty hand. The menu the host has open for it and the one its client shows
 * must be of one class with as many slots; a screen on one side alone fails.
 */
final class PlacedPlay extends Script {
    private static final int WAIT = 20;
    private final Mate a;
    private final Set<String> seen = new HashSet<>();
    private int placed;
    private int opened;

    PlacedPlay(Host host, List<Mate> mates) {
        super(host, mates);
        a = mates.get(0);
        then(this::floor);
        for (int i = 0; i < mates.size(); i++) {
            join(mates.get(i), i == 0 ? 0.5 : 5.5, i == 0 ? -1.5 : 5.5);
        }
        then(this::floor);
        java.util.Set<String> items = new java.util.LinkedHashSet<>(Arrays.asList(
                System.getProperty("accept.machines").split(",")));
        for (String item : System.getProperty("accept.items").split(",")) {
            items.add(item.replaceAll("[*].*", ""));
        }
        for (String item : items) { // only what the cases hold: a damage no recipe makes stops single player too
            String[] f = item.split(":");
            if (f.length > 1) {
                then(() -> {
                    int[] stack = {PackPlay.now(Integer.parseInt(f[0])), Integer.parseInt(f[1]), 1};
                    if (stack[0] < Block.BY_ID.length && Block.BY_ID[stack[0]] != null && Item.BY_ID[stack[0]] != null
                            && !Block.BY_ID[stack[0]].getClass().getSimpleName().equals("LegacyBlock")) { // no recipe's
                        kept(stack, () -> place(stack));
                    }
                });
            }
        }
        then(() -> ok(placed + " blocks placed by hand, " + opened + " opened a menu"));
    }

    /** An act that costs the guest its connection fails the block, and the guest comes back for the next. */
    private void kept(int[] stack, Act act) throws java.io.IOException {
        try {
            act.run();
        } catch (Mate.Lost lost) {
            fail(HostedGame.text(stack) + ": the host let the guest go: " + lost.getMessage());
            a.left();
            a.ask("leave");
            rest(20);
            join(a, 0.5, -1.5);
        } catch (IllegalStateException error) { // the guest's own client failed at it
            fail(HostedGame.text(stack) + ": " + error.getMessage());
        }
    }

    private void place(int[] stack) {
        a.act("close");
        world.setBlock(0, Y, 0, 0, 0);
        stand(a, 0.5, -1.5);
        a.act("select 0");
        a.act("hold " + HostedGame.text(stack));
        a.player().inventory.items[0] = HostedGame.stack(stack);
        a.act("use 0 " + (Y - 1) + " 0 1");
        BlockEntity entity = host.world.getBlockEntity(0, Y, 0);
        String kind = world.block(0, Y, 0) + ":" + world.meta(0, Y, 0) + " " + (entity == null ? "none"
                : entity.getClass().getName());
        if (entity == null || !seen.add(stack[0] + " " + kind)) {
            return; // it stands on no floor, or as another of its item did
        }
        placed++;
        String on = stack[0] + ":" + stack[1] + " (" + kind + ")";
        then(() -> kept(stack, () -> stands(on + " at once")));
        rest(WAIT);
        then(() -> kept(stack, () -> stands(on + " after " + WAIT + " ticks")));
        then(() -> kept(stack, () -> {
            a.act("select 8");
            a.player().inventory.items[8] = null;
            a.act("hold -");
            a.act("use 0 " + Y + " 0 1");
        }));
        rest(5);
        then(() -> kept(stack, () -> {
            boolean own = a.player().menu == a.player().playerMenu;
            String hosts = own ? "none" : a.player().menu.getClass().getName() + " " + a.player().menu.slots.size();
            String shown = a.act("menu");
            if (!own) {
                opened++;
            }
            if (!hosts.equals(shown)) {
                fail(on + ": the host has the menu " + hosts + " open, the guest " + shown + ", its screen "
                        + a.act("screen"));
            }
        }));
    }

    /** The guest's client has the host's block there, with a block entity of the host's kind. */
    private void stands(String on) throws java.io.IOException {
        BlockEntity entity = host.world.getBlockEntity(0, Y, 0);
        String hosts = world.block(0, Y, 0) + ":" + world.meta(0, Y, 0) + " " + (entity == null ? "none"
                : entity.getClass().getName());
        String shown = a.act("stands 0 " + Y + " 0");
        if (!hosts.equals(shown)) {
            fail(on + ": the host has " + hosts + " there, the guest " + shown);
        }
    }
}
