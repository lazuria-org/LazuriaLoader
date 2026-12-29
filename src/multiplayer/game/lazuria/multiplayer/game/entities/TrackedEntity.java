package lazuria.multiplayer.game.entities;

import java.util.LinkedHashSet;
import java.util.Set;
import lazuria.multiplayer.game.guest.Guest;
import lazuria.multiplayer.game.modcode.SideSplit;
import net.minecraft.entity.Entity;
import net.minecraft.entity.FallingBlockEntity;
import net.minecraft.entity.FishingBobberEntity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.PrimedTntEntity;
import net.minecraft.entity.decoration.PaintingEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.entity.mob.water.SquidEntity;
import net.minecraft.entity.projectile.ArrowEntity;
import net.minecraft.entity.projectile.EggEntity;
import net.minecraft.entity.projectile.FireballEntity;
import net.minecraft.entity.projectile.SnowballEntity;
import net.minecraft.entity.vehicle.BoatEntity;
import net.minecraft.entity.vehicle.MinecartEntity;
import net.minecraft.network.packet.EntityMovePacket;
import net.minecraft.network.packet.EntityMovePacket__Angles;
import net.minecraft.network.packet.EntityMovePacket__Position;
import net.minecraft.network.packet.EntityMovePacket__PositionAndAngles;
import net.minecraft.network.packet.EntityTeleportPacket;
import net.minecraft.network.packet.EntityVelocityPacket;
import net.minecraft.network.packet.Packet;
import net.minecraft.util.math.MathHelper;

/**
 * One entity in the host's tracker, as the original server's tracked entity keeps it: its range,
 * update interval and whether its velocity travels, by kind; who watches it; the last place,
 * angles and velocity sent, from which the next update's packets follow; and where it was when its
 * watchers were last worked out. Like the original's, it hashes and equals by the entity's id, so
 * a hash set of them iterates in the original tracker's order.
 */
public final class TrackedEntity {
    private static final java.util.Map<Class<?>, Boolean> OF_MOD = new java.util.concurrent.ConcurrentHashMap<>();
    public final Entity entity;
    final EntityFields fields;
    final CreatureState state;
    final PileCount count;
    final int range;
    final int interval;
    private final boolean syncVelocity;
    final Set<Guest> watchers = new LinkedHashSet<>();
    /** The last place and angles sent, in the protocol's units (1/32 block, 1/256 turn). */
    private int lastX;
    private int lastY;
    private int lastZ;
    private int lastYaw;
    private int lastPitch;
    private int ticks;
    private int ticksSinceTeleport;
    private final double[] velocity = new double[3];
    /** This update's place and angles, and whether they count as moved and turned. */
    private final int[] now = new int[5];
    private boolean moved;
    private boolean turned;
    int vehicle = -1;
    /** Whether what it rode at the last update was a player: a mod's creature on a head. */
    boolean onPlayer;
    /** Where the watchers were last worked out; none before the first update. */
    private boolean scanned;
    private double scanX;
    private double scanY;
    private double scanZ;

    TrackedEntity(Entity entity) {
        this.entity = entity;
        this.fields = new EntityFields(entity);
        this.state = new CreatureState(entity);
        this.count = new PileCount(entity);
        int[] kind = kind(entity);
        this.range = kind[0];
        this.interval = kind[1];
        this.syncVelocity = kind[2] != 0;
        place(now);
        lastX = now[0];
        lastY = now[1];
        lastZ = now[2];
        lastYaw = now[3];
        lastPitch = now[4];
    }

    /**
     * Range, interval and whether velocity is sent ({@code 1}), as the original tracker sets them per
     * kind (its animals and monsters are every other mob here: the client lacks their marker
     * interface). The original tracks no other entity; a mod's entity gets a mob's range and interval, with
     * its velocity, since its spawn carries no motion of its own.
     */
    private static int[] kind(Entity e) {
        if (e instanceof PlayerEntity) {
            return new int[] {512, 2, 0};
        }
        if (e instanceof FishingBobberEntity) {
            return new int[] {64, 5, 1};
        }
        if (e instanceof ArrowEntity) {
            return new int[] {64, 20, 0};
        }
        if (e instanceof FireballEntity) {
            return new int[] {64, 10, 0};
        }
        if (e instanceof SnowballEntity || e instanceof EggEntity) {
            return new int[] {64, 10, 1};
        }
        if (e instanceof ItemEntity) {
            return new int[] {64, 20, 1};
        }
        if (e instanceof MinecartEntity || e instanceof BoatEntity) {
            return new int[] {160, 5, 1};
        }
        if (e instanceof SquidEntity) {
            return new int[] {160, 3, 1};
        }
        if (e instanceof MobEntity) {
            return new int[] {160, 3, 0};
        }
        if (e instanceof PrimedTntEntity) {
            return new int[] {160, 10, 1};
        }
        if (e instanceof FallingBlockEntity) {
            return new int[] {160, 20, 1};
        }
        if (e instanceof PaintingEntity) {
            return new int[] {160, Integer.MAX_VALUE, 0};
        }
        return new int[] {160, 3, 1};
    }

    @Override
    public int hashCode() {
        return entity.networkId;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof TrackedEntity && ((TrackedEntity) other).entity.networkId == entity.networkId;
    }

    /** The last place sent, in whole blocks as the original's range test takes it: an int division, toward zero. */
    double sentX() {
        return lastX / 32;
    }

    double sentZ() {
        return lastZ / 32;
    }

    /**
     * Whether the watchers are due again: at the first update, and whenever the entity moved more than
     * 4 blocks from where they were last worked out.
     */
    boolean rescan() {
        double dx = entity.x - scanX;
        double dy = entity.y - scanY;
        double dz = entity.z - scanZ;
        if (scanned && dx * dx + dy * dy + dz * dz <= 16.0) {
            return false;
        }
        scanned = true;
        scanX = entity.x;
        scanY = entity.y;
        scanZ = entity.z;
        return true;
    }

    /** Counts a tick; whether this tick is an update, as the original counts them per entity. */
    boolean due() {
        ticksSinceTeleport++;
        return ++ticks % interval == 0;
    }

    private void place(int[] out) {
        out[0] = MathHelper.floor(entity.x * 32.0);
        out[1] = MathHelper.floor(EntityViews.wireY(entity) * 32.0);
        out[2] = MathHelper.floor(entity.z * 32.0);
        out[3] = MathHelper.floor(entity.yaw * 256.0f / 360.0f);
        out[4] = MathHelper.floor(entity.pitch * 256.0f / 360.0f);
    }

    /**
     * The update's move: a teleport when the move does not fit a byte or 400 ticks passed since the
     * last one, else a relative move, look, or both. As in the original, the moved test reads the
     * place itself, not the move: anywhere past 1/4 block from 0 counts as moved, so a relative
     * move goes out on every update; a look needs an angle turned by 8 steps.
     */
    Packet move() {
        place(now);
        int dx = now[0] - lastX;
        int dy = now[1] - lastY;
        int dz = now[2] - lastZ;
        moved = Math.abs(now[0]) >= 8 || Math.abs(now[1]) >= 8 || Math.abs(now[2]) >= 8;
        turned = Math.abs(now[3] - lastYaw) >= 8 || Math.abs(now[4] - lastPitch) >= 8;
        if (dx < -128 || dx >= 128 || dy < -128 || dy >= 128 || dz < -128 || dz >= 128 || ticksSinceTeleport > 400) {
            ticksSinceTeleport = 0;
            // as the official tracker, the place it sends becomes the entity's own (its fields, not its box):
            // the entity's next steps start from the 1/32 grid (rule entities.teleport-snap); a mod's entity keeps its
            // place, which its machine reads: the official server tracks none
            if (!OF_MOD.computeIfAbsent(entity.getClass(), SideSplit::modClass)) {
                double above = entity.y - EntityViews.wireY(entity);
                entity.x = now[0] / 32.0;
                entity.y = now[1] / 32.0 + above;
                entity.z = now[2] / 32.0;
            }
            EntityTeleportPacket teleport = new EntityTeleportPacket();
            teleport.id = entity.networkId;
            teleport.x = now[0];
            teleport.y = now[1];
            teleport.z = now[2];
            teleport.yaw = (byte) now[3];
            teleport.pitch = (byte) now[4];
            return teleport;
        }
        if (!moved && !turned) {
            return null;
        }
        EntityMovePacket relative = moved && turned ? new EntityMovePacket__PositionAndAngles()
                : moved ? new EntityMovePacket__Position() : new EntityMovePacket__Angles();
        relative.id = entity.networkId;
        relative.dx = (byte) dx;
        relative.dy = (byte) dy;
        relative.dz = (byte) dz;
        relative.yaw = (byte) now[3];
        relative.pitch = (byte) now[4];
        relative.hasAngles = turned;
        return relative;
    }

    /** After the update's packets went out: the place and angles they carried become the last sent. */
    void sent() {
        if (moved) {
            lastX = now[0];
            lastY = now[1];
            lastZ = now[2];
        }
        if (turned) {
            lastYaw = now[3];
            lastPitch = now[4];
        }
    }

    /**
     * With the spawn, as the original tracker sends it to a new watcher: the velocity of a kind that
     * syncs it (a thrown egg or snowball, whose spawn carries none), else the first update, up to its
     * interval later, finds a projectile that fell straight down on the guest's client meanwhile.
     */
    Packet spawnVelocity() {
        if (!syncVelocity) {
            return null;
        }
        return new EntityVelocityPacket(entity.networkId, entity.velocityX, entity.velocityY, entity.velocityZ);
    }

    /** The velocity of a kind that syncs it, once it changed by more than 0.02 or came to rest. */
    Packet velocity() {
        if (!syncVelocity) {
            return null;
        }
        double vx = entity.velocityX - velocity[0];
        double vy = entity.velocityY - velocity[1];
        double vz = entity.velocityZ - velocity[2];
        double change = vx * vx + vy * vy + vz * vz;
        boolean still = entity.velocityX == 0.0 && entity.velocityY == 0.0 && entity.velocityZ == 0.0;
        if (change <= 0.02 * 0.02 && !(change > 0.0 && still)) {
            return null;
        }
        velocity[0] = entity.velocityX;
        velocity[1] = entity.velocityY;
        velocity[2] = entity.velocityZ;
        return new EntityVelocityPacket(entity.networkId, velocity[0], velocity[1], velocity[2]);
    }

    /**
     * The synced data changed since the last look, as the original's: every entry not yet sent in a
     * data packet or changed since, in id order, or null when nothing changed. The entries' and the
     * data's own change flags are the ones the game keeps.
     */
    @SuppressWarnings("unchecked")
    static java.util.List<Object> changedData(net.minecraft.entity.data.SyncedData data) {
        if (!(Boolean) lazuria.hooks.b173.Access.synced_data_dirty(data)) {
            return null;
        }
        java.util.List<Object> out = new java.util.ArrayList<>();
        for (Object entry : ((java.util.Map<Object, Object>) lazuria.hooks.b173.Access.synced_data_entries(data)).values()) {
            if ((Boolean) lazuria.hooks.b173.Access.synced_data_entry_dirty(entry)) {
                lazuria.hooks.b173.Access.synced_data_entry_dirty_set(entry, Boolean.FALSE);
                out.add(entry);
            }
        }
        lazuria.hooks.b173.Access.synced_data_dirty_set(data, Boolean.FALSE);
        return out;
    }
}
