package lazuria.multiplayer.game.guest;

import lazuria.multiplayer.game.menus.GuestMenus;
import lazuria.multiplayer.game.menus.MenuUpdates;
import lazuria.multiplayer.game.menus.StackData;
import lazuria.multiplayer.game.modcode.SideSplit;
import lazuria.multiplayer.game.server.Host;
import lazuria.multiplayer.game.plugins.WorldEdits;
import lazuria.multiplayer.game.world.ChangedBlocks;
import lazuria.multiplayer.game.world.Signs;
import lazuria.multiplayer.rules.SpawnProtection;
import lazuria.multiplayer.rules.PlainText;
import lazuria.multiplayer.rules.UseRange;
import net.minecraft.block.Block;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.SignBlockEntity;
import net.minecraft.client.SurvivalInteractionManager;
import net.minecraft.entity.Entity;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

/**
 * What a guest does to the world. Each action runs the game's own single-player code (a survival
 * interaction manager per guest) with the player context pointed at the guest, so blocks, items and
 * mods behave as they do for the single player; range and timing are checked first, as the original
 * server checks them.
 */
public final class GuestActions {
    private static final double REACH = 6.0;

    private GuestActions() {
    }

    /** A mod's work for one guest, with the game's player context pointed at it; false when it is no guest of a host. */
    public static boolean as(Object player, Runnable action) {
        if (Host.running == null || !(player instanceof GuestPlayer)) {
            return false;
        }
        Host.running.as((GuestPlayer) player, action);
        return true;
    }

    static void dig(Guest g, int action, int x, int y, int z, int face) {
        GuestPlayer p = g.player;
        Host host = g.host;
        if (action == 4) {
            GuestBody.putAway(p);
            host.as(p, p::dropItem);
            return;
        }
        // as the official server: a start or finish out of reach is dropped; a client that broke a block
        // on its own (status 3) gets it back within 16 blocks (rule dig.client-break)
        if ((action == 0 || action == 2) && !reach(p, x + 0.5, y + 0.5, z + 0.5)) {
            return;
        }
        if (action == 3) {
            if (distanceSq(p, x + 0.5, y + 0.5, z + 0.5) < 256.0) {
                g.sendBlocks(ChangedBlocks.block(p.world, x, y, z));
            }
            return;
        }
        SurvivalInteractionManager manager = manager(g);
        if (action == 0 && (protectedSpawn(g, x, z) || WorldEdits.blocked(g, x, y, z))) {
            g.sendBlocks(ChangedBlocks.block(p.world, x, y, z));
            return;
        }
        if (action == 0) {
            g.digX = x;
            g.digY = y;
            g.digZ = z;
            g.digStart = host.ticks;
            int id = p.world.getBlock(x, y, z);
            Block block = id > 0 && id < Block.BY_ID.length ? Block.BY_ID[id] : null;
            // only a start that breaks at once harvests; a click that changes the block (redstone ore lights)
            // reaches the guest with the tick's changes, as on the official server
            boolean instant = block != null && miningSpeed(block, p, x, y, z) >= 1.0f;
            // the official start puts out a fire with no player, so its fizz reaches the digger too (rule dig.fire-fizz)
            p.world.extinguishFire(null, x, y, z, face);
            breaking(g, x, y, z, () -> manager.startMiningBlock(x, y, z, face), instant);
        } else if (action == 2) {
            boolean same = g.digX == x && g.digY == y && g.digZ == z;
            int id = p.world.getBlock(x, y, z);
            Block block = id > 0 && id < Block.BY_ID.length ? Block.BY_ID[id] : null;
            float speed = block == null ? 1.0f : miningSpeed(block, p, x, y, z);
            if (same && block != null && speed * (host.ticks - g.digStart + 1) >= 0.7f) {
                breaking(g, x, y, z, () -> manager.finishMiningBlock(x, y, z, face), true);
                if (p.world.getBlock(x, y, z) != 0) {
                    // the official finish sends the block back once more when it is not air (ice left water)
                    g.sendBlocks(ChangedBlocks.block(p.world, x, y, z));
                }
            } else if (same && block != null) {
                // the official server keeps a dig finished early and breaks the block once its time is up;
                // meanwhile the guest gets the block back, as there
                if (g.lateBreak == null) {
                    // the official keeps the first early finish and its start (rule dig.late-break)
                    g.lateBreak = new int[] {x, y, z, face, (int) g.digStart};
                }
                g.sendBlocks(ChangedBlocks.block(p.world, x, y, z));
            } else if (id != 0) {
                // the official finish sends the block back only when it is not air (rule dig.harvest-echo)
                g.sendBlocks(ChangedBlocks.block(p.world, x, y, z));
            }
            // the official manager keeps its dig's place after a finish: a second finish there counts too
        }
    }

    /**
     * A dig step in the guest's player context; when it broke the block, the guest gets the block's
     * new state at once, as the official server's harvest ends (rule {@code dig.harvest-echo}).
     */
    private static void breaking(Guest g, int x, int y, int z, Runnable step, boolean harvests) {
        World world = g.player.world;
        int before = world.getBlock(x, y, z);
        if (harvests && before != 0 && (MachineContents.refuses(g, x, y, z)
                || g.host.plugins.active() && !g.host.edits.dig(g.name, world, x, y, z, before))) {
            g.sendBlocks(ChangedBlocks.block(world, x, y, z));
            return;
        }
        try {
            g.host.as(g.player, step);
        } finally {
            if (g.host.edits != null) g.host.edits.endAction();
        }
        if (harvests && world.getBlock(x, y, z) != before) {
            g.sendBlocks(ChangedBlocks.block(world, x, y, z));
        }
    }

    /** The official server's spawn protection ({@link SpawnProtection}) on a dig start or a block use. */
    static boolean protectedSpawn(Guest g, int x, int z) {
        World world = g.player.world;
        net.minecraft.util.math.Vec3i spawn = world.getSpawnPoint();
        return SpawnProtection.refusesAction(g.host.settings.spawnProtection, g.host.lists.op(g.name),
                world.dimension.id, x, z, spawn.x, spawn.z);
    }

    /**
     * Whether a bucket the guest uses may not take or pour at x, z ({@code World.canModify}, which the
     * official server answers with its spawn protection and the client always allows).
     */
    public static boolean protectedBucket(Guest g, World world, int x, int z) {
        net.minecraft.util.math.Vec3i spawn = world.getSpawnPoint();
        if (WorldEdits.blocked(g, x, 64, z)) return true;
        return SpawnProtection.refusesBucket(g.host.settings.spawnProtection, g.host.lists.op(g.name), x, z,
                spawn.x, spawn.z);
    }

    /** How much of the block the guest mines in a tick: a 1.2.5 mod's by Forge's tools (hook), else as the official. */
    private static float miningSpeed(Block block, GuestPlayer p, int x, int y, int z) {
        // A mod tool can ask about its wielder even in the check before the actual dig.
        float[] answer = new float[1];
        p.guest.host.as(p, () -> {
            Object speed = lazuria.core.Hooks.fire("hosting.mining-speed", block, p, x, y, z).result();
            answer[0] = speed instanceof Float ? (Float) speed : block.getMiningSpeed(p);
        });
        return answer[0];
    }

    /**
     * Each tick: a dig the guest finished too early breaks once the block's mining time from the
     * dig's start is up. The first such finish stays pending even if another dig starts.
     */
    public static void lateBreaks(Host host) {
        for (Guest g : host.playing()) {
            g.tickDig();
        }
    }

    /** Coordinates and the interaction manager belong to the body in the world it mined in. */
    public static void stopDigging(Guest g) {
        g.lateBreak = null;
        g.digY = -1;
        g.manager = null;
    }

    static void lateBreak(Guest g) {
        int[] b = g.lateBreak;
        GuestPlayer p = g.player;
        int id = p.world.getBlock(b[0], b[1], b[2]);
        if (id <= 0 || id >= Block.BY_ID.length || Block.BY_ID[id] == null) {
            g.lateBreak = null;
            return;
        }
        if (miningSpeed(Block.BY_ID[id], p, b[0], b[1], b[2]) * (g.host.ticks - b[4] + 1) >= 1.0f) {
            g.lateBreak = null;
            SurvivalInteractionManager manager = manager(g);
            breaking(g, b[0], b[1], b[2], () -> manager.finishMiningBlock(b[0], b[1], b[2], b[3]), true);
        }
    }

    static void use(Guest g, int x, int y, int z, int face, ItemStack predicted) {
        GuestPlayer p = g.player;
        Host host = g.host;
        World world = p.world;
        ItemStack held = p.inventory.getSelectedItem();
        SurvivalInteractionManager manager = manager(g);
        GuestMenus.tellPending(p);
        g.lastUse = face == 255 ? Use.item(p.inventory.selectedSlot) : Use.block(x, y, z);
        if (face == 255) {
            if (held != null) {
                host.as(p, () -> manager.useItem(p, world, held));
            }
        } else {
            // as the official server: no use while a place it sent waits for its echo, and within 8 blocks of the
            // player's feet (rule players.use-block)
            if (!g.placement.pending() && UseRange.usable(p.x, p.y, p.z, x, y, z) && !protectedSpawn(g, x, z)) {
                if (!WorldEdits.containerBlocked(g, x, y, z)) {
                    host.as(p, () -> manager.useBlock(p, world, held, x, y, z, face));
                }
            }
            int[] side = side(x, y, z, face);
            g.sendBlocks(ChangedBlocks.block(world, x, y, z));
            g.sendBlocks(ChangedBlocks.block(world, side[0], side[1], side[2]));
        }
        g.lastUse = Use.NONE;
        int slot = p.inventory.selectedSlot;
        ItemStack after = p.inventory.items[slot];
        p.inventory.items[slot] = after != null && after.size <= 0 ? null : ItemStack.copyOf(after);
        // as the official server: the use's changes are the client's own prediction and are not echoed;
        // only the held stack goes out, when it is not what the client said it held (rule menus.use-echo).
        // A mod's item predicts nothing on a network client (its use runs only in single player), so
        // what its use changed goes out (rule menus.mod-use-echo)
        p.quantityOnly = held == null || !SideSplit.modClass(held.getItem().getClass());
        try {
            MenuUpdates.tell(p, p.menu);
        } finally {
            p.quantityOnly = false;
        }
        ItemStack now = p.inventory.items[slot];
        if (!ItemStack.matches(now, predicted)) {
            StackData.send(g, GuestMenus.slotPacket(p.menu.networkId, heldSlot(p, slot), now));
        }
    }

    /** The menu slot that shows the inventory's held slot: its stack's, else the player menu's hotbar slot. */
    private static int heldSlot(GuestPlayer p, int slot) {
        ItemStack held = p.inventory.items[slot];
        for (Object o : p.menu.slots) {
            net.minecraft.inventory.slot.InventorySlot s = (net.minecraft.inventory.slot.InventorySlot) o;
            if (held != null && s.getItem() == held) {
                return s.index;
            }
        }
        return 36 + slot;
    }

    /**
     * The official server wants a clear line from eye to eye, and the target's place within 6 blocks. What a mod lets stand in
     * the world may have its middle in a block, as Better Than Wolves' mills have their axle, which nobody could dye or break:
     * a clear line to some point of its box within 6 blocks will do.
     */
    private static boolean inReach(GuestPlayer p, Entity target) {
        if (!p.canSee(target) || p.squaredDistanceTo(target) >= 36.0) {
            return !(target instanceof net.minecraft.entity.mob.MobEntity)
                    && lazuria.multiplayer.game.modcode.SideSplit.modClass(target.getClass()) && showsAPoint(p, target.shape);
        }
        return true;
    }

    private static boolean showsAPoint(GuestPlayer p, net.minecraft.util.math.Box box) {
        double[] eye = {p.x, p.y + p.getEyeHeight(), p.z};
        for (double[] at : lazuria.multiplayer.rules.SightPoints.of(eye, new double[] {box.minX, box.minY, box.minZ, box.maxX,
            box.maxY, box.maxZ})) {
            if (p.world.rayTrace(net.minecraft.util.math.Vec3d.of(eye[0], eye[1], eye[2]),
                    net.minecraft.util.math.Vec3d.of(at[0], at[1], at[2])) == null) {
                return true;
            }
        }
        return false;
    }

    static void interact(Guest g, int targetId, int action) {
        GuestPlayer p = g.player;
        Entity target = g.realm().entities.byId(targetId);
        // as the official server: the target must be in the player's sight and within 6 blocks (rule players.use-entity)
        if (target == null || target == p || !inReach(p, target)) {
            return;
        }
        if (action != 1 && WorldEdits.blocked(g, (int) Math.floor(target.x), (int) Math.floor(target.y),
                (int) Math.floor(target.z))) return;
        g.realm().entities.touched(target);
        SurvivalInteractionManager manager = manager(g);
        if (action == 1) { // with pvp off the target refuses the damage, not the attack (rule players.pvp)
            g.host.as(p, () -> manager.attackEntity(p, target));
        } else {
            g.lastUse = Use.entity(targetId);
            g.host.as(p, () -> manager.interactEntity(p, target));
            g.lastUse = Use.NONE;
        }
    }

    static void sign(Guest g, int x, int y, int z, String[] lines) {
        World world = g.player.world;
        BlockEntity be = reach(g.player, x + 0.5, y + 0.5, z + 0.5) ? world.getBlockEntity(x, y, z) : null;
        if (!(be instanceof SignBlockEntity) || lines.length != 4 || WorldEdits.blocked(g, x, y, z)) {
            return;
        }
        for (String line : lines) {
            if (line.length() > 15) {
                return;
            }
        }
        SignBlockEntity sign = (SignBlockEntity) be;
        if (!Signs.editable(sign)) {
            g.host.log("Player " + g.name + " just tried to change non-editable sign");
            return;
        }
        System.arraycopy(PlainText.signLines(lines, net.minecraft.SharedConstants.VALID_CHAT_CHARACTERS), 0, sign.lines, 0, 4);
        Signs.lock(sign);
        sign.markDirty();
        world.notifyBlockChanged(x, y, z); // its lines go out with the tick's changes (rule block-entities.description)
    }

    private static SurvivalInteractionManager manager(Guest g) {
        if (g.manager == null) {
            g.manager = new SurvivalInteractionManager(g.host.mc);
        }
        return g.manager;
    }

    private static boolean reach(GuestPlayer p, double x, double y, double z) {
        return distanceSq(p, x, y, z) <= (REACH + 2.0) * (REACH + 2.0);
    }

    private static double distanceSq(GuestPlayer p, double x, double y, double z) {
        double dx = p.x - x;
        double dy = p.y + GuestPlayer.SERVER_EYE_HEIGHT - y;
        double dz = p.z - z;
        return dx * dx + dy * dy + dz * dz;
    }

    private static int[] side(int x, int y, int z, int face) {
        int[][] offsets = {{0, -1, 0}, {0, 1, 0}, {0, 0, -1}, {0, 0, 1}, {-1, 0, 0}, {1, 0, 0}};
        int[] o = face >= 0 && face < 6 ? offsets[face] : new int[3];
        return new int[] {x + o[0], y + o[1], z + o[2]};
    }
}
