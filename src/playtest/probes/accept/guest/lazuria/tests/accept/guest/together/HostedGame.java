package lazuria.tests.accept.guest.together;

import java.util.ArrayList;
import java.util.List;
import lazuria.multiplayer.game.guest.GuestPlayer;
import lazuria.multiplayer.game.server.Host;
import lazuria.multiplayer.game.server.PlayerDirectory;
import lazuria.tests.accept.guest.scenario.NamedGame;
import net.minecraft.inventory.slot.InventorySlot;
import net.minecraft.item.ItemStack;

/**
 * An oracle case's game when a guest plays it on a dedicated host: the world's side (blocks set, items put, dropped,
 * entities spawned and pushed, the time, the chance) acts in the host's world, and the player's side is the guest's:
 * each use, click, button and closed screen is done by the guest's own client at that point of the case, and the
 * packets it sent are handled before the case goes on, as single player's act is done at once. What the player holds
 * is what the host holds for the guest; its open screen is the one the guest's client shows.
 */
class HostedGame extends Relay {
    private final Host host;
    private final Mate mate;

    HostedGame(Host host, Mate mate) {
        super(new NamedGame(host.mc));
        this.host = host;
        this.mate = mate;
    }

    private GuestPlayer guest() {
        return mate.player();
    }

    /**
     * As the case asks. The shared driver hands single player's client the height of its eyes where the game wants the
     * feet, so its player starts an eye's height above and falls: so does the guest.
     */
    @Override
    public void teleport(double x, double y, double z, float yaw, float pitch) {
        stand(x, y + GuestPlayer.SERVER_EYE_HEIGHT, z, yaw, pitch);
    }

    /** The host stands the guest there, its feet at {@code y}. */
    final void stand(double x, double y, double z, float yaw, float pitch) {
        GuestPlayer p = guest();
        PlayerDirectory.teleport(p, x, y, z, yaw, pitch);
        p.velocityX = 0.0;
        p.velocityY = 0.0;
        p.velocityZ = 0.0;
        p.fallDistance = 0.0F; // it is put there, it did not fall
        mate.act("still");
    }

    @Override
    public void hold(int[] stack) {
        mate.act("hold " + text(stack));
        guest().inventory.items[guest().inventory.selectedSlot] = stack(stack);
    }

    /**
     * The original's driver uses a block however far it stands; a host takes a guest's use within 8 blocks of its feet
     * alone. A guest that stands farther uses it from above, within the same tick, and stands where it stood again.
     */
    @Override
    public boolean use(int x, int y, int z, int side) {
        GuestPlayer p = guest();
        double[] at = {p.x, p.y, p.z};
        double dx = p.x - x - 0.5;
        double dy = p.y - y - 0.5;
        double dz = p.z - z - 0.5;
        boolean far = dx * dx + dy * dy + dz * dz >= 36.0;
        if (far) {
            print("TOGETHER the guest steps nearer to use " + x + " " + y + " " + z);
            stand(x + 0.5, y + 4.0, z + 0.5, p.yaw, p.pitch);
        }
        String answer = mate.act("use " + x + " " + y + " " + z + " " + side);
        if (far) {
            stand(at[0], at[1], at[2], p.yaw, p.pitch);
        }
        return Boolean.parseBoolean(answer);
    }

    @Override
    public void useItem() {
        mate.act("useitem");
    }

    @Override
    public void aim(double x, double y, double z) {
        mate.act("aim " + x + " " + y + " " + z);
        GuestPlayer p = guest();
        double dx = x - p.x;
        double dy = y - p.y - p.getEyeHeight();
        double dz = z - p.z;
        p.yaw = (float) Math.toDegrees(Math.atan2(-dx, dz)); // the client's next move says the same
        p.pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
        p.lastYaw = p.yaw;
        p.lastPitch = p.pitch;
    }

    @Override
    public void select(int slot) {
        mate.act("select " + slot);
    }

    @Override
    public void stopMining() {
        mate.act("stopmining");
    }

    @Override
    public boolean mouse(int fromMiddleX, int fromMiddleY, int button) {
        return Boolean.parseBoolean(mate.act("mouse " + fromMiddleX + " " + fromMiddleY + " " + button));
    }

    @Override
    public boolean typeKey(int code, char typed) {
        return Boolean.parseBoolean(mate.act("type " + code + " " + (int) typed));
    }

    @Override
    public void key(int code, boolean down) {
        mate.act("key " + code + " " + down);
    }

    @Override
    public void wheel(int notches) {
        mate.act("wheel " + notches);
    }

    @Override
    public boolean attack(double x, double y, double z) {
        return Boolean.parseBoolean(mate.act("attack " + x + " " + y + " " + z));
    }

    @Override
    public void heal(int amount) {
        guest().heal(amount);
    }

    @Override
    public byte[] player() {
        return asGuest(base::player);
    }

    @Override
    public double[] feet() {
        return new double[] {guest().x, guest().y, guest().z};
    }

    @Override
    public byte[] carried(int slot) {
        return asGuest(() -> base.carried(slot));
    }

    /** What the shared driver reads of its player, read of the guest. */
    private <T> T asGuest(java.util.function.Supplier<T> read) {
        List<T> out = new ArrayList<>();
        host.as(guest(), () -> out.add(read.get()));
        return out.get(0);
    }

    @Override
    public void startMining(int x, int y, int z, int side) {
        mate.act("startmining " + x + " " + y + " " + z + " " + side);
    }

    @Override
    public boolean mining(int x, int y, int z, int side) {
        if (base.block(x, y, z) != 0) {
            mate.act("mining " + x + " " + y + " " + z + " " + side);
        }
        return base.block(x, y, z) == 0;
    }

    @Override
    public void give(int slot, int[] stack) {
        mate.act("give " + slot + " " + text(stack));
        if (slot < 36) {
            guest().inventory.items[slot] = stack(stack);
        } else {
            guest().inventory.armor[slot - 36] = stack(stack);
        }
    }

    @Override
    public void cursor(int[] stack) {
        mate.act("cursor " + text(stack));
        guest().inventory.setCursorItem(stack(stack));
    }

    @Override
    public void click(int slot, int button, boolean shift) {
        mate.act("click " + slot + " " + button + " " + shift);
    }

    @Override
    public void enchant(int slot, int id, int level) {
        mate.act("enchant " + slot + " " + id + " " + level);
        lazuria.tests.accept.guest.scenario.NamedGame.enchant(slot < 36 ? guest().inventory.items[slot]
                : guest().inventory.armor[slot - 36], id, level);
    }

    @Override
    public void closeScreen() {
        mate.act("close");
    }

    @Override
    public boolean button(int id) {
        return Boolean.parseBoolean(mate.act("button " + id));
    }

    @Override
    public boolean interact(double x, double y, double z) {
        return Boolean.parseBoolean(mate.act("interact " + x + " " + y + " " + z));
    }

    @Override
    public void sneak(boolean down) {
        mate.act("sneak " + down);
    }

    @Override
    public String screen() {
        String shown = mate.act("screen");
        return shown.isEmpty() ? null : shown;
    }

    @Override
    public List<int[]> menu() {
        List<int[]> out = new ArrayList<>();
        for (Object slot : guest().menu.slots) {
            out.add(triple(((InventorySlot) slot).getItem()));
        }
        return out;
    }

    @Override
    public List<int[]> inventory() {
        List<int[]> out = new ArrayList<>();
        for (ItemStack stack : guest().inventory.items) {
            out.add(triple(stack));
        }
        for (ItemStack stack : guest().inventory.armor) {
            out.add(triple(stack));
        }
        return out;
    }

    @Override
    public int[] cursorStack() {
        return triple(guest().inventory.getCursorItem());
    }

    /** The world's entities but the guests themselves, as single player's trace leaves its own player out. */
    @Override
    public List<byte[]> entities(int x0, int y0, int z0, int x1, int y1, int z1) {
        return asGuest(() -> base.entities(x0, y0, z0, x1, y1, z1));
    }

    /** The host sets its worlds' difficulty itself, from {@code spawn-monsters}: the runner turned it on for such a case. */
    @Override
    public void difficulty(int level) {
        print("TOGETHER difficulty " + level + " asked, the host plays at " + host.world.difficulty);
    }

    /**
     * A block entity's save data; none in a tick where its own code cannot write it yet (a Logistics pipe before its
     * first tick has no number to save): the original's samples never fall on such a tick, the host's are each tick.
     */
    @Override
    public byte[] blockEntity(int x, int y, int z) {
        try {
            return base.blockEntity(x, y, z);
        } catch (RuntimeException unsaved) {
            return null;
        }
    }

    /** One reseeding a world: the case before left its own. */
    @Override
    public void seedBlockEntities(int x, int y, int z, java.util.function.LongSupplier seeds) {
        for (Object o : host.world.blockEntities.toArray()) {
            if (o.getClass().getName().startsWith(NamedGame.class.getName() + "$")) {
                host.world.blockEntities.remove(o);
            }
        }
        base.seedBlockEntities(x, y, z, seeds);
    }

    /** What a guest carries, slot by slot. */
    static String held(net.minecraft.entity.mob.player.PlayerEntity player) {
        StringBuilder out = new StringBuilder();
        for (ItemStack[] part : new ItemStack[][] {player.inventory.items, player.inventory.armor}) {
            for (ItemStack stack : part) {
                out.append(text(triple(stack))).append(' ');
            }
        }
        return out.toString().trim();
    }

    static ItemStack stack(int[] stack) {
        return stack == null ? null : new ItemStack(stack[0], stack[2], stack[1]);
    }

    static int[] triple(ItemStack stack) {
        return stack == null ? null : new int[] {stack.id, stack.getMetadata(), stack.size};
    }

    static String text(int[] stack) {
        return stack == null ? "-" : stack[0] + ":" + stack[1] + "*" + stack[2];
    }
}
