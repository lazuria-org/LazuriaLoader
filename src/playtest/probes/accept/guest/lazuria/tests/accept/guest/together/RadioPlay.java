package lazuria.tests.accept.guest.together;

import java.util.List;
import lazuria.multiplayer.game.server.Host;
import net.minecraft.block.Block;

/**
 * Radio blocks' screen as a guest has it ({@code guests125 --play=radio}): its buttons are no buttons of the game's and
 * answer only once they were drawn with the mouse on them. A radio plays its player's own files on its player's own
 * machine, so nothing of it is the host's; every place of the screen is pressed, and both guests and the block stay.
 */
final class RadioPlay extends Script {
    private static final int STEP = 6;
    private final Mate a;
    private final Mate b;

    RadioPlay(Host host, List<Mate> mates) {
        super(host, mates);
        a = mates.get(0);
        b = mates.get(1);
        then(this::floor);
        join(a, 0.5, -1.5);
        join(b, 4.5, 2.5);
        rest(20);
        int id = number();
        then(() -> {
            a.act("select 0");
            a.act("hold " + id + ":0*1");
            a.player().inventory.items[0] = HostedGame.stack(new int[] {id, 0, 1});
            a.act("use 0 " + (Y - 1) + " 0 1");
        });
        rest(5);
        then(() -> {
            a.act("select 8");
            a.act("use 0 " + Y + " 0 1");
        });
        rest(3);
        then(() -> {
            String screen = a.act("screen");
            if (!screen.endsWith("GuiRadio")) {
                fail("radio: opens [" + screen + "]");
                return;
            }
            String before = a.act("radio");
            int pressed = 0;
            StringBuilder told = new StringBuilder(before);
            for (int y = -90; y <= 90; y += STEP) {
                for (int x = -90; x <= 90 && a.act("screen").equals(screen); x += STEP) {
                    a.act("hover " + x + " " + y);
                    a.act("mouse " + x + " " + y + " 0");
                    pressed++;
                    String now = a.act("radio");
                    if (!now.equals(before)) {
                        told.append(" -> ").append(now);
                        before = now;
                    }
                }
            }
            System.out.println("PLAY note radio: " + pressed + " places pressed, playing " + told);
            a.act("close");
        });
        rest(40);
        then(() -> {
            String block = id + ":" + world.meta(0, Y, 0);
            boolean both = a.act("stands 0 " + Y + " 0").startsWith(block) && b.act("stands 0 " + Y + " 0").startsWith(block);
            if (world.block(0, Y, 0) == id && both && a.player().health > 0) {
                ok("radio: both guests are there and see the block as the host has it, " + block);
            } else {
                fail("radio: the host has " + world.block(0, Y, 0) + ":" + world.meta(0, Y, 0) + ", the guests "
                        + a.act("stands 0 " + Y + " 0") + " and " + b.act("stands 0 " + Y + " 0"));
            }
        });
    }

    private static int number() {
        for (Block block : Block.BY_ID) {
            if (block != null && block.getClass().getName().equals("radioBlock.BlockRadio")) {
                return block.id;
            }
        }
        throw new IllegalStateException("the pack has no radio");
    }
}
