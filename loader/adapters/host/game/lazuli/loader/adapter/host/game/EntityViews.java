package lazuli.loader.adapter.host.game;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import lazuli.loader.hooks.b173.Access;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.data.SyncedData;
import net.minecraft.entity.decoration.PaintingEntity;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.network.packet.EntityDataPacket;
import net.minecraft.network.packet.EntityEquipmentPacket;
import net.minecraft.network.packet.EntityEventPacket;
import net.minecraft.network.packet.EntityPickupPacket;
import net.minecraft.network.packet.EntityTeleportPacket;
import net.minecraft.network.packet.EntityVelocityPacket;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.RemoveEntityPacket;
import net.minecraft.network.packet.RideEntityPacket;
import net.minecraft.util.math.MathHelper;

/**
 * The host's entity tracker: which guest sees which entity, by the original tracker's range and
 * update interval per kind. A guest gets the spawn when the entity comes in range, then absolute
 * moves, velocity, synced data, rider and equipment changes, and the removal.
 */
final class EntityViews {
    private final Host host;
    private final net.minecraft.world.World world;
    private final Map<Integer, Tracked> tracked = new LinkedHashMap<>();

    private static final class Tracked {
        final Entity entity;
        final int range;
        final int interval;
        final Set<Guest> watchers = new LinkedHashSet<>();
        int[] at = new int[5];
        double[] velocity = new double[3];
        byte[] data;
        int vehicle = -1;
        int[] equipment = new int[10];

        Tracked(Entity entity, int range, int interval) {
            this.entity = entity;
            this.range = range;
            this.interval = interval;
        }
    }

    EntityViews(Host host, net.minecraft.world.World world) {
        this.host = host;
        this.world = world;
    }

    /** The y of an entity's feet: players keep their eye height in y on the client side. */
    static double feet(Entity e) {
        return e instanceof PlayerEntity ? e.y - e.eyeHeight : e.y;
    }

    void add(Entity e) {
        if (e != host.hidden && !tracked.containsKey(e.networkId)) {
            int[] kind = kind(e);
            tracked.put(e.networkId, new Tracked(e, kind[0], kind[1]));
        }
    }

    void remove(Entity e) {
        Tracked t = tracked.remove(e.networkId);
        if (t != null) {
            RemoveEntityPacket packet = removal(e.networkId);
            for (Guest g : t.watchers) {
                g.send(packet);
            }
        }
    }

    Entity byId(int id) {
        Tracked t = tracked.get(id);
        return t == null ? null : t.entity;
    }

    void forget(Guest guest) {
        for (Tracked t : tracked.values()) {
            t.watchers.remove(guest);
        }
    }

    /** Range and interval as the original tracker sets them per kind. */
    private static int[] kind(Entity e) {
        if (e instanceof PlayerEntity) {
            return new int[] {512, 2};
        }
        if (e instanceof ItemEntity) {
            return new int[] {64, 20};
        }
        if (e instanceof PaintingEntity) {
            return new int[] {160, Integer.MAX_VALUE};
        }
        return new int[] {160, 3};
    }

    void tick() {
        int limit = host.settings.viewDistance * 16;
        for (Tracked t : new ArrayList<>(tracked.values())) {
            Entity e = t.entity;
            for (Guest g : host.playingIn(world)) {
                double dx = g.player.x - e.x;
                double dz = g.player.z - e.z;
                int range = Math.min(t.range, limit);
                boolean in = g.player != e && !e.removed && Math.abs(dx) <= range && Math.abs(dz) <= range
                        && g.view.hasBlock(MathHelper.floor(e.x), MathHelper.floor(e.z));
                if (in && t.watchers.add(g)) {
                    spawn(t, g);
                } else if (!in && t.watchers.remove(g)) {
                    g.send(removal(e.networkId));
                }
            }
            if (t.interval != Integer.MAX_VALUE && host.ticks % t.interval == 0) {
                update(t);
            }
        }
    }

    private void spawn(Tracked t, Guest g) {
        Packet spawn = SpawnPackets.of(t.entity);
        if (spawn == null) {
            return;
        }
        g.send(spawn);
        if (t.entity.vehicle != null) {
            g.send(ride(t.entity));
        }
        if (t.entity instanceof PlayerEntity) {
            PlayerEntity p = (PlayerEntity) t.entity;
            for (int slot = 0; slot < 5; slot++) {
                g.send(equipment(p, slot));
            }
        }
    }

    private void update(Tracked t) {
        Entity e = t.entity;
        int[] at = {MathHelper.floor(e.x * 32.0), MathHelper.floor(feet(e) * 32.0), MathHelper.floor(e.z * 32.0),
            MathHelper.floor(e.yaw * 256.0f / 360.0f), MathHelper.floor(e.pitch * 256.0f / 360.0f)};
        if (!Arrays.equals(at, t.at)) {
            t.at = at;
            EntityTeleportPacket move = new EntityTeleportPacket();
            move.id = e.networkId;
            move.x = at[0];
            move.y = at[1];
            move.z = at[2];
            move.yaw = (byte) at[3];
            move.pitch = (byte) at[4];
            send(t, move, false);
        }
        double dv = Math.abs(e.velocityX - t.velocity[0]) + Math.abs(e.velocityY - t.velocity[1])
                + Math.abs(e.velocityZ - t.velocity[2]);
        if (!(e instanceof PlayerEntity) && dv > 0.02) {
            t.velocity = new double[] {e.velocityX, e.velocityY, e.velocityZ};
            send(t, new EntityVelocityPacket(e), false);
        }
        if (e.damaged) {
            e.damaged = false;
            send(t, new EntityVelocityPacket(e), true);
        }
        if (e instanceof GuestPlayer) {
            // the guest's client owns its motion: a knockback is sent once, then spent, as the
            // original server's player loses it to friction; kept, every later hit would add to it
            e.velocityX = 0.0;
            e.velocityY = 0.0;
            e.velocityZ = 0.0;
        }
        byte[] data = serialize(e.getSyncedData());
        if (t.data != null && !Arrays.equals(data, t.data)) {
            EntityDataPacket packet = new EntityDataPacket();
            packet.id = e.networkId;
            Access.entity_data_packet_entries_set(packet, entries(data));
            send(t, packet, true);
        }
        t.data = data;
        int vehicle = e.vehicle == null ? -1 : e.vehicle.networkId;
        if (vehicle != t.vehicle) {
            t.vehicle = vehicle;
            send(t, ride(e), true);
        }
        if (e instanceof PlayerEntity) {
            for (int slot = 0; slot < 5; slot++) {
                ItemStack stack = stack((PlayerEntity) e, slot);
                int id = stack == null ? -1 : stack.id;
                int meta = stack == null ? 0 : stack.getMetadata();
                if (t.equipment[slot * 2] != id || t.equipment[slot * 2 + 1] != meta) {
                    t.equipment[slot * 2] = id;
                    t.equipment[slot * 2 + 1] = meta;
                    send(t, equipment((PlayerEntity) e, slot), false);
                }
            }
        }
    }

    private static void send(Tracked t, Packet packet, boolean self) {
        for (Guest g : t.watchers) {
            g.send(packet);
        }
        if (self && t.entity instanceof GuestPlayer) {
            ((GuestPlayer) t.entity).guest.send(packet);
        }
    }

    /** A packet to everyone who sees the entity, and to the entity itself when it is a guest. */
    void toWatchers(Entity e, Packet packet, boolean self) {
        Tracked t = tracked.get(e.networkId);
        if (t != null) {
            send(t, packet, self);
        }
    }

    void pickedUp(Entity item, PlayerEntity player) {
        EntityPickupPacket packet = new EntityPickupPacket();
        packet.id = item.networkId;
        packet.collectorId = player.networkId;
        toWatchers(item, packet, false);
        if (player instanceof GuestPlayer) {
            ((GuestPlayer) player).guest.send(packet);
        }
    }

    void entityEvent(Entity e, byte event) {
        EntityEventPacket packet = new EntityEventPacket();
        packet.id = e.networkId;
        packet.event = event;
        toWatchers(e, packet, true);
    }

    private static RemoveEntityPacket removal(int id) {
        RemoveEntityPacket packet = new RemoveEntityPacket();
        packet.id = id;
        return packet;
    }

    private static RideEntityPacket ride(Entity e) {
        RideEntityPacket packet = new RideEntityPacket();
        packet.id = e.networkId;
        packet.mountId = e.vehicle == null ? -1 : e.vehicle.networkId;
        return packet;
    }

    private static ItemStack stack(PlayerEntity p, int slot) {
        return slot == 0 ? p.inventory.getSelectedItem() : p.inventory.armor[slot - 1];
    }

    private static EntityEquipmentPacket equipment(PlayerEntity p, int slot) {
        ItemStack stack = stack(p, slot);
        EntityEquipmentPacket packet = new EntityEquipmentPacket();
        packet.id = p.networkId;
        packet.slot = slot;
        packet.item = stack == null ? -1 : stack.id;
        packet.metadata = stack == null ? 0 : stack.getMetadata();
        return packet;
    }

    private static byte[] serialize(SyncedData data) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(bytes)) {
            data.serialize(out);
        } catch (IOException error) {
            throw new IllegalStateException(error);
        }
        return bytes.toByteArray();
    }

    private static java.util.List<?> entries(byte[] data) {
        return SyncedData.readEntries(new DataInputStream(new ByteArrayInputStream(data)));
    }
}
