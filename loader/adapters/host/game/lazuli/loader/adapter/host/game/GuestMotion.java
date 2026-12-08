package lazuli.loader.adapter.host.game;

import lazuli.loader.adapter.host.MoveChecks;
import net.minecraft.network.packet.PlayerMovePacket;

/** A guest's movement: trusted within the original server's limits, then the guest's own tick. */
final class GuestMotion {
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
        MoveChecks.Verdict verdict = MoveChecks.judge(p.vehicle != null, p.isSleeping(), packet.hasPos, packet.x,
                packet.minY, packet.y, packet.z);
        if (verdict == MoveChecks.Verdict.RIDE) {
            ride(g, packet);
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
        double feet = EntityViews.feet(p);
        double x = p.x;
        double z = p.z;
        if (verdict == MoveChecks.Verdict.PLACE) {
            double dx = packet.x - p.x;
            double dy = packet.minY - feet;
            double dz = packet.z - p.z;
            if (dx * dx + dy * dy + dz * dz > 100.0) {
                g.host.log(g.name + " moved too quickly!");
                g.place();
                return;
            }
            x = packet.x;
            z = packet.z;
            p.checkFallDamage(packet.minY - feet, packet.onGround);
            feet = packet.minY;
        }
        float yaw = packet.hasAngles ? packet.yaw : p.yaw;
        float pitch = packet.hasAngles ? packet.pitch : p.pitch;
        p.movedTick();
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
        p.setPositionAndAngles(x, feet, z, yaw, pitch);
        if (floatedTooLong(g)) {
            return;
        }
        p.onGround = packet.onGround;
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
        float yaw = packet.hasAngles ? packet.yaw : p.yaw;
        float pitch = packet.hasAngles ? packet.pitch : p.pitch;
        double feet = EntityViews.feet(p);
        double x = p.x;
        double z = p.z;
        p.onGround = packet.onGround;
        p.movedTick();
        if (g.placement.pending()) {
            return;
        }
        if (p.vehicle == null) {
            p.setPositionAndAngles(p.x, EntityViews.feet(p), p.z, yaw, pitch);
            return;
        }
        p.setPositionAndAngles(x, feet, z, yaw, pitch);
        p.velocityX = riderInput ? packet.x : 0.0;
        p.velocityZ = riderInput ? packet.z : 0.0;
        p.heldRiderMotion = true;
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
                .expanded(0.0, -0.55, 0.0))) {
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
        } else if (action == 2) {
            p.input.sneaking = false;
        } else if (action == 3) {
            p.wakeUp(false, true, true);
        }
    }
}
