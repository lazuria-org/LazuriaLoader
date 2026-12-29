package lazuria.multiplayer.game.guest;

import lazuria.multiplayer.game.entities.EntityViews;
import lazuria.multiplayer.rules.MoveChecks;
import net.minecraft.network.packet.PlayerMovePacket;

/** A guest's movement: trusted within the original server's limits, then the guest's own tick. */
public final class GuestMotion {
    private GuestMotion() {
    }

    /**
     * A move, in the official server's order ({@link MoveChecks}): a riding guest's first, before
     * any check of a place; then a place, checked as there.
     */
    static void moved(Guest g, PlayerMovePacket packet) {
        GuestPlayer p = g.player;
        if (!g.placement.accepts(packet.hasPos, packet.x, packet.minY, packet.z)) {
            return;
        }
        if (p.vehicle == null && !p.isSleeping() && movedByMod(g)) {
            return; // a mod moved it since its last move: this move is still from the old place
        }
        MoveChecks.Verdict verdict = MoveChecks.judge(p.vehicle != null, p.isSleeping(), packet.hasPos, packet.x,
                packet.minY, packet.y, packet.z);
        if (verdict == MoveChecks.Verdict.RIDE) {
            ride(g, packet);
            return;
        }
        if (p.isSleeping()) {
            sleeping(g);
            return;
        }
        if (verdict == MoveChecks.Verdict.ILLEGAL_STANCE) {
            g.kick("Illegal stance");
            return;
        }
        if (verdict == MoveChecks.Verdict.ILLEGAL_POSITION) {
            g.kick("Illegal position");
            return;
        }
        double lastFeet = EntityViews.feet(p);
        double lastX = p.x;
        double lastZ = p.z;
        boolean place = verdict == MoveChecks.Verdict.PLACE;
        double x = place ? packet.x : lastX;
        double feet = place ? packet.minY : lastFeet;
        double z = place ? packet.z : lastZ;
        float yaw = packet.hasAngles ? MoveChecks.looked(packet.yaw) : p.yaw;
        float pitch = packet.hasAngles ? MoveChecks.looked(packet.pitch) : p.pitch;
        p.placed = false;
        p.movedTick();
        if ((p.placed || boxLeftBehind(p)) && p.vehicle == null && !p.isSleeping() && movedByMod(g)) {
            return; // a mod's code in its own tick (a worn or held item) set its place
        }
        if (g.placement.pending()) {
            // the tick put the guest somewhere (a portal, a bed): that place wins over this packet's
            return;
        }
        if (p.vehicle != null) {
            // the tick mounted it: the vehicle places it from now on
            p.yaw = yaw;
            p.pitch = pitch;
            p.onGround = packet.onGround;
            return;
        }
        // as the official server: the tick's own motion is dropped, the move is checked from the last place
        place(p, lastX, lastFeet, lastZ, yaw, pitch);
        if (refused(g, x - lastX, feet - lastFeet, z - lastZ)) {
            return;
        }
        place(p, x, feet, z, yaw, pitch);
        if (floatedTooLong(g)) {
            return;
        }
        p.onGround = packet.onGround;
        if (place) {
            p.fall(feet - lastFeet, packet.onGround);
        }
    }

    /**
     * Tells the guest its place when a mod's code took its player a block or more from where the host had it (rule
     * {@code guest.mod-place}); its moves count again once it echoes that place.
     */
    private static boolean movedByMod(Guest g) {
        GuestPlayer p = g.player;
        if (!g.stood.moved(p.x, EntityViews.feet(p), p.z)) {
            return false;
        }
        place(p, p.x, EntityViews.feet(p), p.z, p.yaw, p.pitch); // its box too, where the mod wrote only its fields
        g.place();
        return true;
    }

    /** Whether the player's fields say another place than its box: a mod wrote them, a move of its own takes both along. */
    private static boolean boxLeftBehind(GuestPlayer p) {
        return Math.abs(p.x - (p.shape.minX + p.shape.maxX) / 2.0) > 0.01 || Math.abs(p.z - (p.shape.minZ
                + p.shape.maxZ) / 2.0) > 0.01 || Math.abs(EntityViews.feet(p) - p.shape.minY) > 0.51;
    }

    /**
     * The official server's checks of a move from the player's last place (rule {@code motion.wrong}):
     * over 10 blocks kicks; then the player moves there through the world, and when it was free where
     * it stood and either ends more than a quarter block off the place sent (sideways: the height is
     * never counted, as there) or the place sent is inside a block, it goes back to its last place.
     */
    private static boolean refused(Guest g, double dx, double dy, double dz) {
        GuestPlayer p = g.player;
        if (dx * dx + dy * dy + dz * dz > 100.0) {
            g.host.log(g.name + " moved too quickly!");
            g.kick("You moved too quickly :( (Hacking?)");
            return true;
        }
        double fromX = p.x;
        double fromFeet = EntityViews.feet(p);
        double fromZ = p.z;
        boolean free = p.world.getCollisions(p, p.shape.copy().contract(0.0625, 0.0625, 0.0625)).isEmpty();
        p.placed = false;
        // The move touches blocks after the guest tick has given back the game.
        g.host.as(p, () -> p.move(dx, dy, dz));
        if (g.placement.pending()) {
            return true;
        }
        if ((p.placed || boxLeftBehind(p)) && movedByMod(g)) {
            return true; // a block it touches took it elsewhere: a teleporter it stands on
        }
        double offX = fromX + dx - p.x;
        double offZ = fromZ + dz - p.z;
        boolean wrong = offX * offX + offZ * offZ > 0.0625 && !p.isSleeping();
        if (wrong && ModBodies.modBodyIn(p, p.shape.copy().grown(1.0, 1.0, 1.0))) {
            wrong = false; // stopped by a ship's block where the host has it now
        }
        if (wrong) {
            g.host.log(g.name + " moved wrongly!");
        }
        place(p, fromX + dx, fromFeet + dy, fromZ + dz, p.yaw, p.pitch);
        boolean clear = ModBodies.clearBesideModBodies(p);
        if (free && (wrong || !clear) && !p.isSleeping()) {
            place(p, fromX, fromFeet, fromZ, p.yaw, p.pitch);
            g.place();
            return true;
        }
        return false;
    }

    /**
     * A riding guest's move, as the official server takes it: the look; with rider input, the
     * client's motion becomes the player's (a boat steers by its rider's motion); the player's own
     * tick; the player stays where the vehicle carries it. No place is checked: a riding client
     * sends none.
     */
    private static void ride(Guest g, PlayerMovePacket packet) {
        GuestPlayer p = g.player;
        boolean riderInput = MoveChecks.riderInput(packet.hasPos, packet.minY, packet.y);
        float yaw = packet.hasAngles ? MoveChecks.looked(packet.yaw) : p.yaw;
        float pitch = packet.hasAngles ? MoveChecks.looked(packet.pitch) : p.pitch;
        if (p.vehicle != null) {
            p.vehicle.updateRiderPositon();
        }
        double feet = EntityViews.feet(p);
        double x = p.x;
        double z = p.z;
        p.onGround = packet.onGround;
        p.movedTick();
        if (g.placement.pending()) {
            return;
        }
        if (p.vehicle == null) {
            place(p, p.x, EntityViews.feet(p), p.z, yaw, pitch);
            return;
        }
        place(p, x, feet, z, yaw, pitch);
        p.velocityX = riderInput ? MoveChecks.pushed(packet.x) : 0.0;
        p.velocityZ = riderInput ? MoveChecks.pushed(packet.z) : 0.0;
        tickVehicle(p);
        // then the official server updates the rider in its world: its riding tick zeroes its motion and
        // turns it with its vehicle (rule vehicles.rider-tick)
        p.world.tickEntity(p, true);
    }

    /**
     * A sleeping guest's move, as the official server takes it: the player's own tick, then it stays
     * where it lies, with its own look (the packet's place and look are not taken), and it is updated
     * in its world (rule players.sleep-move).
     */
    private static void sleeping(Guest g) {
        GuestPlayer p = g.player;
        double feet = EntityViews.feet(p);
        double x = p.x;
        double z = p.z;
        p.movedTick();
        if (g.placement.pending() || !p.isSleeping()) {
            return;
        }
        place(p, x, feet, z, p.yaw, p.pitch);
        p.world.tickEntity(p, true);
    }

    /**
     * Places the player as the official server's player is placed: its step offset goes back to 0, so the
     * box stands where the place says (a step up onto a slab does not lift the check of the place sent;
     * rule motion.wrong).
     */
    private static void place(GuestPlayer p, double x, double feet, double z, float yaw, float pitch) {
        p.eyeHeightSneakOffset = 0.0f;
        p.setPositionAndAngles(x, feet, z, yaw, pitch);
    }

    /** True while a guest's move ticks its vehicle, which the world's own tick skips (rule vehicles.rider-tick). */
    public static boolean tickingVehicle;

    /** The official server ticks the vehicle a player rides in that player's move, then places the rider. */
    private static void tickVehicle(GuestPlayer p) {
        net.minecraft.entity.Entity vehicle = p.vehicle;
        tickingVehicle = true;
        try {
            p.world.tickEntity(vehicle, true);
        } finally {
            tickingVehicle = false;
        }
        if (p.vehicle != null) {
            p.vehicle.updateRiderPositon();
        }
    }

    /**
     * The official server's flying kick ({@code allow-flight=false}): every move that leaves the
     * player with nothing but air in its box grown by 0.0625 and reaching 0.55 lower counts, and the
     * 81st in a row kicks. Its vertical-speed test always sees 0 (a speed between -0.5 and 0.5 is
     * zeroed by a test that holds for every speed), so a long fall counts too, as there.
     */
    private static boolean floatedTooLong(Guest g) {
        GuestPlayer p = g.player;
        if (g.host.settings.allowFlight || !onlyAir(p.world, p.shape.copy().grown(0.0625, 0.0625, 0.0625)
                .expanded(0.0, -0.55, 0.0)) || ModBodies.modBodyIn(p, p.shape.copy().grown(1.0, 1.0, 1.0))
                || p.rider != null) { // a mod's creature on its head, which may well glide with it
            g.floating = 0;
            return false;
        }
        if (++g.floating <= 80) {
            return false;
        }
        g.host.log(g.name + " was kicked for floating too long!");
        g.kick("Flying is not enabled on this server");
        return true;
    }

    /** True when no block of the box is a block ({@code World.containsNonAir} of the official server, negated). */
    static boolean onlyAir(net.minecraft.world.World world, net.minecraft.util.math.Box box) {
        int x0 = floor(box.minX) - (box.minX < 0 ? 1 : 0);
        int y0 = floor(box.minY) - (box.minY < 0 ? 1 : 0);
        int z0 = floor(box.minZ) - (box.minZ < 0 ? 1 : 0);
        int x1 = floor(box.maxX + 1.0);
        int y1 = floor(box.maxY + 1.0);
        int z1 = floor(box.maxZ + 1.0);
        for (int x = x0; x < x1; x++) {
            for (int y = y0; y < y1; y++) {
                for (int z = z0; z < z1; z++) {
                    if (net.minecraft.block.Block.BY_ID[world.getBlock(x, y, z)] != null) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    private static int floor(double v) {
        return net.minecraft.util.math.MathHelper.floor(v);
    }

    /** Sneaking, standing up, leaving a bed. */
    static void action(Guest g, int action) {
        GuestPlayer p = g.player;
        if (action == 1) {
            p.input.sneaking = true;
            p.setFlag(1, true); // the official server sets the sneaking flag its watchers see at once
        } else if (action == 2) {
            p.input.sneaking = false;
            p.setFlag(1, false);
        } else if (action == 3) {
            p.wakeUp(false, true, true);
        }
    }
}
