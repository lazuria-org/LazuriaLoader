package lazuria.mods.bridge125.api.era.moves;

import java.util.Map;
import java.util.WeakHashMap;
import lazuria.mods.bridge125.api.Channels;
import lazuria.mods.bridge125.api.ModLoader;
import lazuria.mods.bridge125.api.era.Players;
import lazuria.mods.bridge125.api.guests.GuestActs;
import lazuria.mods.bridge125.api.guests.GuestKeys;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import org.lwjgl.input.Mouse;

/**
 * An item that works for as long as the use button is down (1.2.5 gives it an hour: Thaumcraft's wands of fire and
 * water spray, its axe draws items in). Beta uses an item at each click, and clicks again every five ticks while the
 * button is down, so such an item worked one tick in five. It works each tick now, from the click until the button
 * comes up. A guest's client tells its host when that is ({@link #CHANNEL}); without its word the use ends once no
 * click came for longer than a held button takes.
 */
public final class HeldUse {
    /** The bridge's own message of a guest that let go of the use button. */
    public static final String CHANNEL = "Lazuria125Use";
    /** A use at least this long is meant to last as long as the button is down: food takes 32 ticks, a wand 72000. */
    private static final int LONG = 1000;
    private static final int AGAIN = 6;
    private static final Map<PlayerEntity, HeldUse> USES = new WeakHashMap<>();
    private final int item;
    private final int length;
    private int ran;
    private int clicked;
    private boolean over;

    private HeldUse(int item, int length) {
        this.item = item;
        this.length = length;
    }

    /** A click with the item: true when it is held in use from here on, not used at once. */
    public static synchronized boolean begin(PlayerEntity player, ItemStack stack, int length) {
        Item item = stack == null ? null : stack.getItem();
        if (item == null || length < LONG || !Players.worksInUse(item)) {
            return false;
        }
        HeldUse use = USES.get(player);
        if (use == null || use.item != stack.id) {
            use = new HeldUse(stack.id, length);
            USES.put(player, use);
        }
        use.clicked = use.ran;
        use.over = false;
        return true;
    }

    /** Each game tick of a host: what its guests hold works. */
    public static void guests() {
        java.util.List<PlayerEntity> users;
        synchronized (HeldUse.class) {
            users = USES.isEmpty() ? java.util.Collections.emptyList() : new java.util.ArrayList<>(USES.keySet());
        }
        for (PlayerEntity user : users) {
            if (GuestKeys.isGuest(user)) {
                GuestActs.as(user, () -> work(user));
            }
        }
    }

    /** At the start of the player's own tick, as 1.2.5: an item whose button came up is let go, another works. */
    static void before(PlayerEntity player) {
        if (!USES.isEmpty() && !GuestKeys.isGuest(player)) {
            work(player);
        }
    }

    private static void work(PlayerEntity player) {
        HeldUse use;
        synchronized (HeldUse.class) {
            use = USES.get(player);
        }
        if (use == null) {
            return;
        }
        ItemStack stack = player.inventory.getSelectedItem();
        boolean held = !player.removed && player.health > 0 && stack != null && stack.id == use.item;
        if (held && !use.letGo(player)) {
            Players.usingTick(stack.getItem(), stack, player, use.length - use.ran++);
            return;
        }
        synchronized (HeldUse.class) {
            USES.remove(player, use);
        }
        if (held) {
            Players.stopUsing(stack.getItem(), stack, player.world, player, use.length - use.ran);
        }
        if (player.world.isMultiplayer) {
            Channels.send(CHANNEL, new byte[0]);
        }
    }

    /** The item's own code lets go of it in one of its ticks (a bow drawn far enough): a later click begins anew. */
    public static void end(PlayerEntity player) {
        HeldUse use;
        synchronized (HeldUse.class) {
            use = USES.remove(player);
        }
        ItemStack stack = player.inventory.getSelectedItem();
        if (use != null && stack != null && stack.id == use.item) {
            Players.stopUsing(stack.getItem(), stack, player.world, player, use.length - use.ran + 1);
        }
    }

    private boolean letGo(PlayerEntity player) {
        if (GuestKeys.isGuest(player)) {
            return over || ran - clicked > AGAIN;
        }
        Minecraft game = ModLoader.getMinecraftInstance();
        return game.screen != null || !Mouse.isCreated() || !Mouse.isButtonDown(1);
    }

    /** The guest's client says that the button came up. */
    public static synchronized void told(PlayerEntity guest) {
        HeldUse use = USES.get(guest);
        if (use != null) {
            use.over = true;
        }
    }
}
