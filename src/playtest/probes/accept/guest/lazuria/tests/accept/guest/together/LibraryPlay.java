package lazuria.tests.accept.guest.together;

import java.util.List;
import lazuria.multiplayer.game.server.Host;
import net.minecraft.block.Block;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.ItemStack;

/**
 * BuildCraft's blueprint library with two guests ({@code guests125 --play=library}): one draws a blueprint with the
 * architect table, puts it in the library and takes a copy out again by its line in the screen; the other comes in
 * later. BuildCraft starts a player's list with what is drawn already, so the host has it in both.
 *
 * <p>A gap is told and does not fail the play: the screen reads the blueprints on its own player's disk, and one that
 * was not there as they were drawn sees none.
 */
final class LibraryPlay extends Script {
    private static final int BLANK = own(4074);
    private final Mate a;
    private final Mate b;

    LibraryPlay(Host host, List<Mate> mates) {
        super(host, mates);
        a = mates.get(0);
        b = mates.get(1);
        then(this::floor);
        join(a, 0.5, -1.5);
        rest(20);
        then(() -> world.setBlock(-5, Y, -5, 4, 0));
        use("BlockMarker", -6, -6);
        use("BlockMarker", -4, -6);
        use("BlockMarker", -6, -4);
        touch(a, -6, -6);
        use("BlockArchitect", -7, -6);
        then(() -> store(-7, -6).setItem(0, new ItemStack(item(), 1, 0)));
        until(600, () -> drawn() != null, () -> fail("library: the table drew no blueprint"));
        use("BlockBlueprintLibrary", 0, 0);
        then(() -> {
            System.out.println("PLAY note the table drew " + HostedGame.text(HostedGame.triple(drawn())));
            touch(a, 0, 0);
        });
        rest(5);
        then(() -> {
            System.out.println("PLAY note at first the host has [" + Saved.library(a.hostScreen()) + "], " + a.name + " sees ["
                    + a.act("library") + "]");
            store(0, 0).setItem(0, drawn().copy());
        });
        rest(130);
        then(() -> a.act("close"));
        join(b, 5.5, 5.5);
        touch(a, 0, 0);
        touch(b, 0, 0);
        rest(5);
        then(() -> {
            say("with it filed");
            String mine = Saved.library(a.hostScreen());
            String theirs = Saved.library(b.hostScreen());
            check("the host lists it for the guest that filed it", mine.contains(".bpt"));
            check("that guest sees that list", a.act("library").equals(mine));
            check("the host lists it for the other too", theirs.equals(mine));
            if (!b.act("library").equals(theirs)) {
                System.out.println("PLAY note a gap: " + b.name + ", who came later, sees [" + b.act("library") + "]");
            }
            // its first line: 8 right of the window's left edge, 24 under its top
            a.act("mouse " + (-176 / 2 + 20) + " " + (-225 / 2 + 28) + " 0");
            store(0, 0).setItem(2, new ItemStack(item(), 1, 0));
        });
        rest(130);
        then(() -> {
            String out = HostedGame.text(HostedGame.triple(store(0, 0).getItem(3)));
            check("the line it clicked gives a copy, " + out, drawn() != null
                    && out.equals(HostedGame.text(HostedGame.triple(drawn()))));
            check("the guest sees it lie there", a.act("slots").contains(out));
        });
    }

    private void say(String when) {
        System.out.println("PLAY note " + when + ": the host has for " + a.name + " [" + Saved.library(a.hostScreen()) + "], it sees ["
                + a.act("library") + "], for " + b.name + " [" + Saved.library(b.hostScreen()) + "], it sees [" + b.act("library")
                + "], screens " + a.act("screen") + " " + b.act("screen"));
    }

    private static void check(String what, boolean holds) {
        if (holds) {
            ok("library: " + what);
        } else {
            fail("library: " + what);
        }
    }

    /** The blueprint the table is done with. */
    private ItemStack drawn() {
        ItemStack out = store(-7, -6).getItem(1);
        return out != null && out.getMetadata() > 0 ? out : null;
    }

    private Inventory store(int x, int z) {
        return (Inventory) host.world.getBlockEntity(x, Y, z);
    }

    private static int item() {
        for (net.minecraft.item.Item item : net.minecraft.item.Item.BY_ID) {
            if (item != null && item.getClass().getSimpleName().equals("ItemBptBluePrint")) {
                return item.id;
            }
        }
        return BLANK;
    }

    private void use(String block, int x, int z) {
        then(() -> {
            int[] stack = {number(block), 0, 1};
            stand(a, x + 0.5, z - 1.5);
            a.act("select 0");
            a.act("hold " + HostedGame.text(stack));
            a.player().inventory.items[0] = HostedGame.stack(stack);
            a.act("use " + x + " " + (Y - 1) + " " + z + " 1");
        });
        rest(4);
    }

    private void touch(Mate mate, int x, int z) {
        then(() -> {
            stand(mate, x + 0.5, z - 1.5);
            mate.act("select 8");
            mate.act("hold -");
            mate.act("use " + x + " " + Y + " " + z + " 1");
        });
        rest(4);
    }

    private static int number(String type) {
        for (Block block : Block.BY_ID) {
            if (block != null && block.getClass().getName().contains("buildcraft.") && block.getClass().getSimpleName().equals(type)) {
                return block.id;
            }
        }
        throw new IllegalStateException("BuildCraft has no " + type);
    }
}
