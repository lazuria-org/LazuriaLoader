package lazuria.multiplayer.game.joined;

import lazuria.multiplayer.rules.OwnDeath;
import lazuria.api.Severity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.mob.player.ClientPlayerEntity;
import net.minecraft.item.ItemStack;

/**
 * A joined client's own death. Single player runs the player class's death code at the hit that
 * kills, where mods' player bases reset what "the local player's" client shows (the Moon mod puts
 * the moon back in the sky); the original network client never does, so the host's run of that code,
 * in the guest's context, was the only one and changed nothing the guest sees. Here the client runs
 * it for its own player on the tick the host's health kills it, and keeps what the host owns: its
 * inventory, place, motion and shape stay as they were (the host's death drops the items and sends the
 * slots; items the code drops here are the client's own and leave its world). Rule
 * {@code guest.own-death}. What that code says in the chat is not shown: the host's run of it says it to the guest.
 */
public final class GuestDeath {
    private static final OwnDeath watch = new OwnDeath();
    private static boolean logged;
    /** Set while the own death code runs here. */
    public static boolean running;

    /** A dead player's client says every so many ticks that it is still there; a connection silent for 1200 ends. */
    private static final int STILL_HERE = 200;
    private static int dead;

    private GuestDeath() {
    }

    /**
     * A dead player is out of its client's world after a second and sends no move any more, so a guest that looked at
     * its death screen for a minute was put out for silence (rule {@code guest.dead-stays}).
     */
    private static void stay(Minecraft mc, ClientPlayerEntity p) {
        dead = p.health > 0 ? 0 : dead + 1;
        if (dead > 0 && dead % STILL_HERE == 0) {
            mc.getNetworkHandler().sendPacket(lazuria.multiplayer.game.guest.Guest.stillHere());
        }
    }

    static void left() {
        watch.died(null, 0, 0);
        dead = 0;
    }

    static void tick(Minecraft mc) {
        ClientPlayerEntity p = mc.player;
        stay(mc, p);
        if (!watch.died(p, p.health, p.damagedTime)) {
            return;
        }
        ItemStack[] items = p.inventory.items.clone();
        ItemStack[] armor = p.inventory.armor.clone();
        double[] place = {p.x, p.y, p.z, p.velocityX, p.velocityY, p.velocityZ};
        float[] shape = {p.width, p.height, p.eyeHeight};
        running = true;
        try {
            p.die(null);
        } catch (RuntimeException | LinkageError error) {
            if (!logged) {
                logged = true;
                GuestSync.settings.diagnostics.log(Severity.WARNING, "the own death code threw (logged once): "
                        + error + (error.getStackTrace().length > 0 ? " at " + error.getStackTrace()[0] : ""));
            }
        } finally {
            running = false;
            System.arraycopy(items, 0, p.inventory.items, 0, items.length);
            System.arraycopy(armor, 0, p.inventory.armor, 0, armor.length);
            p.eyeHeight = shape[2];
            p.setSize(shape[0], shape[1]);
            p.setPosition(place[0], place[1], place[2]);
            p.velocityX = place[3];
            p.velocityY = place[4];
            p.velocityZ = place[5];
        }
    }
}
