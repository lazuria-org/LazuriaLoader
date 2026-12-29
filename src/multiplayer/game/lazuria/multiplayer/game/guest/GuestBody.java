package lazuria.multiplayer.game.guest;

import lazuria.multiplayer.game.entities.EntityViews;
import net.minecraft.entity.Entity;
import net.minecraft.item.ItemStack;

/**
 * What a guest's player does as the official server's player does (rule {@code guest.server-player}),
 * where the client's player class would do more: its equipment as its watchers see it, and its death.
 */
public final class GuestBody {
    /** True while a guest's player dies: its death shows nothing and counts no statistic. */
    public static boolean dying;

    private GuestBody() {
    }

    /** The official player's own tick, after the world's: a window it can no longer use closes by its id. */
    static void closeInvalidMenu(GuestPlayer p) {
        if (p.menu != p.playerMenu && (lazuria.multiplayer.game.menus.MenuBlock.machineGone(p)
                || !p.menu.isValid(p))) {
            int window = p.menu.networkId;
            p.closeMenu();
            p.guest.send(new net.minecraft.network.packet.CloseInventoryMenuPacket(window));
        }
    }

    /**
     * A mod's window goes before its guest's things do (rule {@code menus.put-away}). A bag like Forestry's letter and
     * backpack writes what it holds into its item as it closes, and only while its owner has the item: with the inventory
     * on the ground first, a stack just put in was lost and one just taken out was there twice.
     */
    static void putAway(GuestPlayer p) {
        boolean open = p.menu != p.playerMenu && lazuria.multiplayer.game.modcode.SideSplit.modClass(p.menu.getClass());
        int window = p.menu.networkId;
        if (open) {
            p.guest.host.as(p, p::closeMenu);
            p.guest.send(new net.minecraft.network.packet.CloseInventoryMenuPacket(window));
        }
    }

    /**
     * In a portal the official player closes the menu it has open, each tick it stands there, after
     * its chunk and before its trip (rule {@code dimensions.portal-menu}).
     */
    static void closeInPortal(GuestPlayer p) {
        if (p.guest.host.settings.allowNether && p.menu != p.playerMenu) {
            int window = p.menu.networkId;
            p.closeMenu();
            p.guest.send(new net.minecraft.network.packet.CloseInventoryMenuPacket(window));
        }
    }

    /**
     * A guest player. Building one runs the client's player class, whose mods may point the game's
     * camera at "the local player" they just built; the camera stays where it was.
     */
    public static GuestPlayer create(net.minecraft.client.Minecraft minecraft, net.minecraft.world.World world, Guest guest) {
        net.minecraft.entity.mob.MobEntity camera = minecraft.camera;
        GuestPlayer player = new GuestPlayer(minecraft, world, guest);
        minecraft.camera = camera;
        return player;
    }

    /** A swing lasts eight of the player's own ticks, as the player's action tick counts it (rule {@code players.swing}). */
    static void swingTick(GuestPlayer p) {
        if (!p.swingArm) {
            p.swingArmTicks = 0;
        } else if (++p.swingArmTicks >= 8) {
            p.swingArmTicks = 0;
            p.swingArm = false;
        }
        p.attackAnimationProgress = p.swingArmTicks / 8.0F;
    }

    /** A swing its watchers see, as the official player's swing sends it (rule {@code players.swing}). */
    static void swung(GuestPlayer p) {
        p.guest.realm().entities.toWatchers(p, new net.minecraft.network.packet.EntityAnimationPacket(p, 1), false);
    }

    /**
     * With {@code pvp} off the official server's player refuses a player's hit and an arrow a player
     * shot (rule {@code players.pvp}); the attacker's own side of the hit still runs.
     */
    static boolean pvpRefused(GuestPlayer p, net.minecraft.entity.Entity attacker) {
        if (p.guest.host.settings.pvp) {
            return false;
        }
        return attacker instanceof net.minecraft.entity.mob.player.PlayerEntity
                || attacker instanceof net.minecraft.entity.projectile.ArrowEntity
                        && ((net.minecraft.entity.projectile.ArrowEntity) attacker).shooter
                                instanceof net.minecraft.entity.mob.player.PlayerEntity;
    }

    /**
     * The equipment its watchers see, as the official server's player tick sends it: a slot whose
     * stack is another object than the one last sent goes out.
     */
    static void equipment(GuestPlayer p, ItemStack[] shown) {
        for (int slot = 0; slot < shown.length; slot++) {
            ItemStack stack = EntityViews.stack(p, slot);
            if (stack != shown[slot]) {
                shown[slot] = stack;
                p.guest.realm().entities.toWatchers(p, EntityViews.equipment(p, slot, stack), false);
            }
        }
    }

    /**
     * A guest's death runs the player class's death code (mods' player bases) in that guest's player
     * context, wherever it is caught (a mob's hit in the world's tick): code that resets what "the
     * local player's" client draws (the Moon mod's terrain texture) changes the guest context's copy,
     * not the host's display. A death hook that throws is completed by dropping the items. Then the
     * player is the official server's dead player, which only dropped its items: no death shown, no
     * statistic, and its motion, place and shape as they were.
     */
    static void die(GuestPlayer p, Entity killer, Runnable classDeath) {
        putAway(p);
        GuestActions.stopDigging(p.guest);
        KeptBag.dies(p);
        String name = p.name;
        Runnable death = () -> p.guest.host.logins.deaths.die(name, classDeath, () -> p.inventory.dropAll());
        double[] motion = {p.velocityX, p.velocityY, p.velocityZ, p.x, p.y, p.z};
        dying = true;
        // the client's player death drops an apple for "Notch"; the official server's player drops only its items
        p.name = "Notch".equals(name) ? "notch" : name;
        try {
            if (p.guest.host.context == p) {
                death.run();
            } else {
                p.guest.host.as(p, death);
            }
        } finally {
            dying = false;
            p.name = name;
        }
        lazuria.multiplayer.game.menus.HostScreens.closed(p.guest); // the death screen takes its place, as in single player
        p.setSize(0.6f, 1.8f);
        p.eyeHeight = 0.0f;
        p.setPosition(motion[3], motion[4], motion[5]);
        p.velocityX = motion[0];
        p.velocityY = motion[1];
        p.velocityZ = motion[2];
        KeptBag.died(p);
    }

    /**
     * A statistic the player gained goes to its guest as the official server sends it, in steps of at
     * most 100, unless the client counts it itself or the player is dying (rule {@code stats.sync});
     * none goes to the host's own statistics. Each one is among the guest's own here, which mods ask
     * ({@link GuestStats}).
     */
    static void stat(GuestPlayer p, net.minecraft.stat.Stat stat, int amount) {
        if (stat != null && !dying && p.guest.stats != null) {
            p.guest.stats.gain(stat, amount);
        }
        if (stat == null || stat.local || dying) {
            return;
        }
        for (int left = amount; ; left -= 100) {
            net.minecraft.network.packet.StatPacket packet = new net.minecraft.network.packet.StatPacket();
            packet.statId = stat.id;
            packet.value = Math.min(left, 100);
            p.guest.send(packet);
            if (left <= 100) {
                return;
            }
        }
    }

    /** A guest who lay down: watchers and the guest see it, as the official server's player shows them. */
    static void slept(GuestPlayer p, int x, int y, int z) {
        net.minecraft.network.packet.PlayerSleepPacket sleep = sleep(p, x, y, z);
        p.guest.realm().entities.toWatchers(p, sleep, false);
        p.guest.place();
        p.guest.send(sleep);
    }

    /** A player lying in the bed at ({@code x}, {@code y}, {@code z}), as its watchers are told (rule entities.sleeper-spawn). */
    public static net.minecraft.network.packet.PlayerSleepPacket sleep(net.minecraft.entity.mob.player.PlayerEntity p, int x, int y, int z) {
        net.minecraft.network.packet.PlayerSleepPacket sleep = new net.minecraft.network.packet.PlayerSleepPacket();
        sleep.id = p.networkId;
        sleep.x = x;
        sleep.y = y;
        sleep.z = z;
        return sleep;
    }

    /**
     * Leaving a bed: the leave-bed animation to everyone who sees it, then the guest's place. A guest that left the host
     * while it lay in a bed is saved asleep and woken as its file is read, before it is in the world: nobody sees that
     * (rule {@code guest.left-asleep}).
     */
    static void wake(GuestPlayer p, Runnable wakeUp) {
        if (p.guest != null && p.guest.player == p && p.isSleeping()) {
            p.guest.realm().entities.toWatchers(p, new net.minecraft.network.packet.EntityAnimationPacket(p, 3), true);
        }
        wakeUp.run();
        placed(p, null);
    }

    /** The guest's own client hears {@code first} (when any), then gets its place: its moves wait for the echo. */
    static void placed(GuestPlayer p, net.minecraft.network.packet.Packet first) {
        if (p.guest != null && p.guest.player == p) {
            if (first != null) {
                p.guest.send(first);
            }
            p.guest.place();
        }
    }
}
