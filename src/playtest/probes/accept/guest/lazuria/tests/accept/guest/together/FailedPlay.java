package lazuria.tests.accept.guest.together;

import java.util.Arrays;
import java.util.List;
import lazuria.multiplayer.game.modcode.SideSplit;
import lazuria.multiplayer.game.server.Host;
import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.entity.ItemEntity;
import net.minecraft.inventory.slot.InventorySlot;
import net.minecraft.item.ItemStack;

/**
 * A guest's game fails as it draws, with a stack on its cursor and a chest open (rule {@code guest.failure-told}): the host
 * says why, lets it go as any other, and nothing it held is lost. One fails with what a pack's own copy of the game shows on
 * a screen, and comes back; the other with an error that ends the game.
 */
final class FailedPlay extends Script {
    static final String MESSAGE = "asked for by a play";
    private static final int DIAMOND = 264;
    private static final int HELD = 7;

    FailedPlay(Host host, List<Mate> mates) {
        super(host, mates);
        then(this::floor);
        join(mates.get(0), 0.5, -1.5);
        join(mates.get(1), 0.5, 2.5);
        then(this::floor);
        rest(70);
        then(() -> fails(mates.get(0), "ClassCastException", -1.5));
        then(() -> {
            if (!mates.get(0).ask("why").contains("GuiException")) {
                System.out.println("PLAY note this pack's game ends at any error, its guest does not come back");
                return;
            }
            mates.get(0).ask("join");
            until(2400, mates.get(0)::arrived, () -> fail("failed: the guest did not come back"));
            rest(20);
            then(() -> held(mates.get(0), "back"));
        });
        then(() -> fails(mates.get(1), "NoSuchMethodError", 2.5));
    }

    private void fails(Mate guest, String error, double z) {
        then(() -> {
            clear();
            world.setBlock(0, Y, 0, 54, 0);
            stand(guest, 0.5, z);
            Arrays.fill(guest.player().inventory.items, null);
            guest.player().inventory.items[0] = new ItemStack(DIAMOND, HELD, 0);
        });
        rest(10);
        then(() -> {
            guest.act("select 8");
            guest.act("use 0 " + Y + " 0 1");
        });
        rest(6);
        then(() -> {
            List<?> slots = guest.player().menu.slots;
            for (int slot = 0; slot < slots.size(); slot++) {
                if (((InventorySlot) slots.get(slot)).getItem() == guest.player().inventory.items[0]) {
                    guest.act("click " + slot + " 0 false");
                    break;
                }
            }
            if (guest.player().menu == guest.player().playerMenu || guest.player().inventory.getCursorItem() == null) {
                fail("failed: no chest open, or nothing on the cursor");
            }
        });
        rest(5);
        then(() -> {
            lazuria.multiplayer.game.guest.GuestPlayer player = guest.player();
            String at = guest.ask("fail " + error);
            guest.left();
            until(100, guest::gone, () -> fail("failed: the host still has " + guest.name + " after its game failed"));
            then(() -> {
                String wanted = "game failed: " + error + ", in " + at;
                String line = "failed: " + guest.name + " left, " + guest.why();
                if (guest.why().startsWith(wanted.substring(0, Math.min(97, wanted.length()))) && player.menu == player.playerMenu) {
                    ok(line);
                } else {
                    fail(line + ", not " + wanted + ", with " + player.menu.getClass().getName());
                }
                held(guest, "away");
            });
        });
        rest(5);
    }

    /** What it had on its cursor lies on the ground, or is its own again. */
    private void held(Mate guest, String when) {
        int found = 0;
        for (Object each : host.world.entities) {
            ItemStack stack = each instanceof ItemEntity && !((ItemEntity) each).removed ? ((ItemEntity) each).item : null;
            found += stack != null && stack.id == DIAMOND ? stack.size : 0;
        }
        for (ItemStack stack : guest.gone() ? new ItemStack[0] : guest.player().inventory.items) {
            found += stack != null && stack.id == DIAMOND ? stack.size : 0;
        }
        String line = "failed: " + found + " of " + HELD + " diamonds are there, " + guest.name + " " + when;
        if (found == HELD) {
            ok(line);
        } else {
            fail(line);
        }
    }

    private void clear() {
        for (Object each : host.world.entities.toArray()) {
            if (each instanceof ItemEntity) {
                ((ItemEntity) each).remove();
            }
        }
    }

    /** On the guest: a screen that throws as it is drawn, out of a block of a mod's; that block's class. */
    static String fail(Minecraft mc, String error) {
        String mod = "none";
        for (Block block : Block.BY_ID) {
            if (block != null && SideSplit.modClass(block.getClass())) {
                mod = block.getClass().getName();
                break;
            }
        }
        StackTraceElement[] stack = {new StackTraceElement(mod, "draw", "Mod.java", 1)};
        mc.openScreen(new Screen() {
            @Override
            public void render(int mouseX, int mouseY, float tick) {
                if (error.equals("NoSuchMethodError")) {
                    NoSuchMethodError thrown = new NoSuchMethodError(MESSAGE);
                    thrown.setStackTrace(stack);
                    throw thrown;
                }
                ClassCastException thrown = new ClassCastException(MESSAGE);
                thrown.setStackTrace(stack);
                throw thrown;
            }
        });
        return mod.replace("era125.", "") + ".draw";
    }
}
