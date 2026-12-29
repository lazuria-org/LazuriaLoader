package lazuria.multiplayer.game.entities;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lazuria.hooks.b173.Access;
import lazuria.multiplayer.game.guest.Guest;
import lazuria.multiplayer.game.guest.GuestBody;
import lazuria.multiplayer.game.guest.GuestPlayer;
import lazuria.multiplayer.game.menus.StackData;
import lazuria.multiplayer.game.modcode.GuestReplay;
import lazuria.multiplayer.game.server.Host;
import lazuria.multiplayer.game.server.TickThread;
import net.minecraft.entity.Entity;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.network.packet.EntityDataPacket;
import net.minecraft.network.packet.EntityEquipmentPacket;
import net.minecraft.network.packet.EntityEventPacket;
import net.minecraft.network.packet.EntityPickupPacket;
import net.minecraft.network.packet.EntityVelocityPacket;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.RemoveEntityPacket;
import net.minecraft.network.packet.RideEntityPacket;
import net.minecraft.util.math.MathHelper;

/**
 * The host's entity tracker, as the original server's: which guest sees which entity, by the original
 * tracker's range (at most the view distance less one chunk) and update interval per kind
 * ({@link TrackedEntity}). An entity is tracked the moment it joins the world: the guests in range get
 * its spawn at once, and a joining guest gets the spawn of every entity in its range. Each tick, in
 * the original's hash order, an entity that moved 4 blocks since its watchers were worked out has
 * them worked out again, and on its interval its moves, velocity, synced data, rider and equipment
 * go out; then every entity is checked against each guest that so moved. A guest is in range of the
 * last place sent of the entity (rule {@code entities.tracking}).
 */
public final class EntityViews {
    private final Host host;
    private final net.minecraft.world.World world;
    private final Map<Integer, TrackedEntity> byId = new HashMap<>();
    /** The tracked entities in the original tracker's iteration order (a hash set by entity id). */
    private final Set<TrackedEntity> tracked = new HashSet<>();
    private final TickThread thread = new TickThread();

    public EntityViews(Host host, net.minecraft.world.World world) {
        this.host = host;
        this.world = world;
    }

    /** The y of an entity's feet: a player's y is its feet plus its eye height (none for a guest's). */
    public static double feet(Entity e) {
        return e instanceof PlayerEntity ? e.y - e.eyeHeight : e.y;
    }

    /** The y the official server sends for an entity: a guest's is its y, as the official server's player's. */
    static double wireY(Entity e) {
        return e instanceof GuestPlayer ? e.y : feet(e);
    }

    /** An entity joins the world: tracked, and seen at once by the guests in range. */
    public void add(Entity e) {
        if (thread.defer(() -> add(e), e, "joined") || e == host.hidden || byId.containsKey(e.networkId)) {
            return;
        }
        TrackedEntity t = new TrackedEntity(e);
        byId.put(e.networkId, t);
        tracked.add(t);
        for (Guest g : guests()) {
            watch(t, g);
        }
        if (e instanceof GuestPlayer) {
            for (TrackedEntity other : new ArrayList<>(tracked)) {
                watch(other, ((GuestPlayer) e).guest);
            }
        }
    }

    /** Drops an entity's view; a respawned player that took the id over keeps its own. */
    public void remove(Entity e) {
        if (thread.defer(() -> remove(e), e, "left")) {
            return;
        } else if (e instanceof GuestPlayer && ((GuestPlayer) e).guest.player == e) {
            // as the official tracker: a player that leaves stops watching first, then its watchers lose it
            forget(((GuestPlayer) e).guest);
        }
        TrackedEntity t = byId.remove(e.networkId);
        if (t != null && t.entity == e) {
            tracked.remove(t);
            RemoveEntityPacket packet = removal(e.networkId);
            for (Guest g : t.watchers) {
                g.send(packet);
            }
        } else if (t != null) {
            byId.put(e.networkId, t);
        }
    }

    public Entity byId(int id) {
        TrackedEntity t = byId.get(id);
        return t == null ? null : t.entity;
    }

    /** A guest's act on it: its client did the same to its own copy, so all of it is told again, taken or not. */
    public void touched(Entity e) {
        TrackedEntity t = byId.get(e.networkId);
        if (t != null) {
            t.state.forget();
        }
    }

    /** The guest leaves this world's tracker: it stops watching every entity, without packets. */
    public void forget(Guest guest) {
        for (TrackedEntity t : tracked) {
            t.watchers.remove(guest);
        }
    }

    /** The guest's player is replaced (a respawn): each entity it watched is removed from its client. */
    public void unwatchAll(Guest guest) {
        for (TrackedEntity t : tracked) {
            if (t.watchers.remove(guest)) {
                guest.send(removal(t.entity.networkId));
            }
        }
    }

    /**
     * Each tick: an entity that left the world without the world's removal callback (a mod that takes
     * it out of the entity list itself, as pipes do with the items they carry) is dropped and its
     * watchers told, as a removal through the callback would; then the original tracker's tick. One
     * marked removed is dropped when the world drops it, on its next tick, as there.
     */
    public void tick() {
        thread.tick(host);
        TickThread.dropGone(tracked, world.entities, e -> remove((Entity) e));
        List<Guest> moved = new ArrayList<>();
        // a copy, in the set's order: an entity that joins during this pass (a mod's code run by a spawn or a move)
        // is tracked from its join and updated from the next tick (rule entities.tracker-pass)
        List<TrackedEntity> pass = new ArrayList<>(tracked);
        for (TrackedEntity t : pass) {
            Packet count = t.count.update();
            if (count != null) {
                send(t, count, false);
            }
            if (t.rescan()) {
                for (Guest g : guests()) {
                    watch(t, g);
                }
                if (t.entity instanceof GuestPlayer) {
                    moved.add(((GuestPlayer) t.entity).guest);
                }
            }
            if (t.due()) {
                update(t);
            } else {
                knockback(t);
            }
        }
        for (Guest g : moved) {
            for (TrackedEntity t : pass) {
                watch(t, g);
            }
        }
    }

    /** The guests in this world, in the order their players joined it. */
    private List<Guest> guests() {
        List<Guest> out = new ArrayList<>();
        for (Object o : world.players) {
            if (o instanceof GuestPlayer && ((GuestPlayer) o).guest.playing() && ((GuestPlayer) o).guest.player == o) {
                out.add(((GuestPlayer) o).guest);
            }
        }
        return out;
    }

    /** Whether {@code g} sees the entity now: spawned when it came in range, removed when it left. */
    private void watch(TrackedEntity t, Guest g) {
        Entity e = t.entity;
        if (g.player == e) {
            return;
        }
        int range = Math.min(t.range, host.settings.viewDistance * 16 - 16);
        double dx = g.player.x - t.sentX();
        double dz = g.player.z - t.sentZ();
        boolean in = dx >= -range && dx <= range && dz >= -range && dz <= range;
        if (in && t.watchers.add(g)) {
            spawn(t, g);
        } else if (!in && t.watchers.remove(g)) {
            g.send(removal(e.networkId));
        }
    }

    private void spawn(TrackedEntity t, Guest g) {
        Packet spawn = host.faults.call(t.entity, () -> "the spawn data of " + t.entity.getClass().getName() + " #"
                + t.entity.networkId, host.ticks, () -> SpawnPackets.of(t.entity));
        if (spawn == null) {
            return;
        }
        g.send(spawn);
        if (t.entity instanceof net.minecraft.entity.ItemEntity) {
            StackData.ground(g, (net.minecraft.entity.ItemEntity) t.entity); // rule menus.stack-data
        }
        Packet velocity = t.spawnVelocity();
        if (velocity != null) {
            g.send(velocity);
        }
        g.ride(host.settings.showRiders && t.entity.vehicle != null || lazuria.multiplayer.game.joined.HeadMob.on(t.entity)
                ? t.entity : null);
        if (t.entity instanceof PlayerEntity) {
            PlayerEntity p = (PlayerEntity) t.entity;
            g.ride(p.rider); // a mod's creature on its head, which the guest may have got first
            for (int slot = 0; slot < 5; slot++) {
                // a guest's: the equipment last sent, as the official server's player keeps it
                g.send(equipment(p, slot, p instanceof GuestPlayer ? ((GuestPlayer) p).shownEquipment[slot] : stack(p, slot)));
            }
            if (p.isSleeping()) { // the official tracker shows a sleeping player in its bed to a new watcher
                g.send(GuestBody.sleep(p, (int) Math.floor(p.x), (int) Math.floor(wireY(p)), (int) Math.floor(p.z)));
            }
        }
    }

    /** The original tracker's update: movement and velocity ({@link TrackedEntity}), synced data, rider, equipment. */
    private void update(TrackedEntity t) {
        Entity e = t.entity;
        Packet fields = t.fields.update(); // before its move, which a beam works its box out in
        if (fields != null) {
            send(t, fields, false);
        }
        Packet state = host.faults.call(e, () -> "what " + e.getClass().getName() + " #" + e.networkId + " saves", host.ticks, t.state::update);
        if (state != null) {
            send(t, state, false);
        }
        Packet velocity = t.velocity();
        if (velocity != null) {
            send(t, velocity, false);
        }
        Packet move = t.move();
        if (move != null && !t.fields.placed) {
            send(t, move, false);
        }
        java.util.List<Object> changed = TrackedEntity.changedData(e.getSyncedData());
        if (changed != null) {
            EntityDataPacket packet = new EntityDataPacket();
            packet.id = e.networkId;
            Access.entity_data_packet_entries_set(packet, changed);
            send(t, packet, true);
        }
        int vehicle = e.vehicle == null ? -1 : e.vehicle.networkId;
        if (vehicle != t.vehicle) {
            t.vehicle = vehicle;
            // the official tracker tells no one who rides what (rule entities.riders); a guest's own mount goes to
            // it alone, as the official server's player sends it ({@link GuestPlayer#startRiding})
            boolean on = lazuria.multiplayer.game.joined.HeadMob.on(e);
            if (!(e instanceof GuestPlayer) && (host.settings.showRiders || on || t.onPlayer)) {
                send(t, ride(e), true);
            }
            t.onPlayer = on;
        }
        t.sent();
        knockback(t);
    }

    /** Every tick, as the original tracker: a hit's velocity to everyone, the entity included. */
    private void knockback(TrackedEntity t) {
        Entity e = t.entity;
        if (e.damaged) {
            e.damaged = false;
            send(t, new EntityVelocityPacket(e), true);
        }
    }

    private static void send(TrackedEntity t, Packet packet, boolean self) {
        for (Guest g : t.watchers) {
            g.send(packet);
        }
        if (self && t.entity instanceof GuestPlayer) {
            ((GuestPlayer) t.entity).guest.send(packet);
        }
    }

    /** A packet to everyone who sees the entity, and to the entity itself when it is a guest. */
    public void toWatchers(Entity e, Packet packet, boolean self) {
        TrackedEntity t = byId.get(e.networkId);
        if (t != null) {
            send(t, packet, self);
        }
    }

    /** A guest's pickup, as the official player's: the collect to the item's watchers, then its menu's changes. */
    public void pickedUp(Entity item, GuestPlayer player) {
        if (GuestReplay.pickupMuted(item)) {
            return;
        }
        EntityPickupPacket packet = new EntityPickupPacket();
        packet.id = item.networkId;
        packet.collectorId = player.networkId;
        toWatchers(item, packet, false);
        lazuria.multiplayer.game.menus.MenuUpdates.tell(player, player.menu);
    }

    public void entityEvent(Entity e, byte event) {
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

    public static RideEntityPacket ride(Entity e) {
        RideEntityPacket packet = new RideEntityPacket();
        packet.id = e.networkId;
        packet.mountId = e.vehicle == null ? -1 : e.vehicle.networkId;
        return packet;
    }

    public static ItemStack stack(PlayerEntity p, int slot) {
        return slot == 0 ? p.inventory.getSelectedItem() : p.inventory.armor[slot - 1];
    }

    public static EntityEquipmentPacket equipment(PlayerEntity p, int slot, ItemStack stack) {
        EntityEquipmentPacket packet = new EntityEquipmentPacket();
        packet.id = p.networkId;
        packet.slot = slot;
        packet.item = stack == null ? -1 : stack.id;
        packet.metadata = stack == null ? 0 : stack.getMetadata();
        return packet;
    }
}
