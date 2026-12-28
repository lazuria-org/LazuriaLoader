package lazuria.multiplayer.game.joined;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;

/**
 * Guest: the player it was before a trip or a death leaves the world (rule {@code guest.old-self}). The game puts the old
 * player into the new world twice and takes it out once, so it stayed in the world's players for good, and with it the
 * world it came from, whose players held the one before: a client kept every world it had gone through.
 */
final class OldSelves {
    private OldSelves() {
    }

    static void leave(Minecraft mc) {
        for (java.util.Iterator<?> players = mc.world.players.iterator(); players.hasNext();) {
            Object each = players.next();
            if (each != mc.player && ((Entity) each).removed) {
                players.remove();
            }
        }
    }
}
