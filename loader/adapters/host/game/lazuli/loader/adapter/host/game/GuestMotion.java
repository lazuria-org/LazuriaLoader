package lazuli.loader.adapter.host.game;

import net.minecraft.network.packet.PlayerMovePacket;

/** A guest's movement: trusted within the original server's limits, then the guest's own tick. */
final class GuestMotion {
    private GuestMotion() {
    }

    static void moved(Guest g, PlayerMovePacket packet) {
        GuestPlayer p = g.player;
        if (!g.placement.accepts(packet.hasPos, packet.x, packet.minY, packet.z)) {
            return;
        }
        double feet = EntityViews.feet(p);
        double x = p.x;
        double z = p.z;
        if (packet.hasPos) {
            if (!finite(packet.x, packet.minY, packet.y, packet.z) || Math.abs(packet.x) > 3.2E7
                    || Math.abs(packet.z) > 3.2E7) {
                g.kick("Illegal position");
                return;
            }
            double stance = packet.y - packet.minY;
            if (!p.isSleeping() && (stance > 1.65 || stance < 0.1)) {
                g.kick("Illegal stance");
                return;
            }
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
        if (p.vehicle == null) {
            p.setPositionAndAngles(x, feet, z, yaw, pitch);
        } else {
            p.yaw = yaw;
            p.pitch = pitch;
        }
        p.onGround = packet.onGround;
    }

    private static boolean finite(double... values) {
        for (double v : values) {
            if (Double.isNaN(v) || Double.isInfinite(v)) {
                return false;
            }
        }
        return true;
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
