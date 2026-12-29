package lazuria.multiplayer.game.entities;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import lazuria.multiplayer.game.modcode.SideSplit;
import lazuria.multiplayer.game.wire.SyncPacket;
import lazuria.multiplayer.modcode.HostNamed;
import lazuria.multiplayer.modcode.UnchangedSave;
import net.minecraft.entity.Entities;
import net.minecraft.entity.Entity;
import net.minecraft.entity.FallingBlockEntity;
import net.minecraft.entity.FishingBobberEntity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.PrimedTntEntity;
import net.minecraft.entity.decoration.PaintingEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.entity.projectile.ArrowEntity;
import net.minecraft.entity.projectile.EggEntity;
import net.minecraft.entity.projectile.FireballEntity;
import net.minecraft.entity.projectile.SnowballEntity;
import net.minecraft.entity.vehicle.BoatEntity;
import net.minecraft.entity.vehicle.MinecartEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.packet.AddEntityPacket;
import net.minecraft.network.packet.AddItemPacket;
import net.minecraft.network.packet.AddMobPacket;
import net.minecraft.network.packet.AddPaintingPacket;
import net.minecraft.network.packet.AddPlayerPacket;
import net.minecraft.network.packet.Packet;
import net.minecraft.util.math.MathHelper;

/**
 * The spawn packet of an entity: the original server's packet for the base game's entities, and for
 * any other registered entity the side channel's spawn, which carries the entity's own save data
 * (a mob packet would carry only its synced data). {@code null}: nothing a guest can build.
 */
public final class SpawnPackets {
    /** The base game's mob keys; mobs registered by mods travel with their save data. */
    private static final Set<String> GAME_MOBS = new HashSet<>(Arrays.asList("Mob", "Monster", "Creeper",
            "Skeleton", "Spider", "Giant", "Zombie", "Slime", "Ghast", "PigZombie", "Pig", "Sheep", "Cow", "Chicken",
            "Squid", "Wolf"));

    /** The save-data key naming an unregistered entity's class in a host spawn message. */
    public static final String CLASS = "lazuria:class";

    private SpawnPackets() {
    }

    /** A guest's copy of a mod's unregistered entity, from its class and save data; null when it cannot be built. */
    public static Entity unregistered(net.minecraft.world.World world, NbtCompound nbt) {
        try {
            Class<?> type = HostNamed.kind(nbt.getString(CLASS), Entity.class, of -> SideSplit.modClass(of)
                    && !PlayerEntity.class.isAssignableFrom(of), SpawnPackets.class.getClassLoader());
            if (type == null) {
                return null;
            }
            // the world constructor, else the world and place one (projectiles), else any taking the world first
            java.lang.reflect.Constructor<?>[] all = type.getDeclaredConstructors();
            java.util.Arrays.sort(all, java.util.Comparator.comparingInt(c -> rank(c.getParameterTypes())));
            for (int i = 0; i < 2 * all.length; i++) { // at first with nothing for an object, then with an empty one
                java.lang.reflect.Constructor<?> c = all[i % all.length];
                Class<?>[] p = c.getParameterTypes();
                if (p.length == 0 || !net.minecraft.world.World.class.isAssignableFrom(p[0])) {
                    continue;
                }
                try {
                    c.setAccessible(true);
                    Entity entity = (Entity) c.newInstance(arguments(world, p, i >= all.length));
                    EntityFields.take(nbt, entity); // before its place is set: a beam's box is worked out of its ends
                    entity.readNbt(nbt);
                    return entity;
                } catch (ReflectiveOperationException | RuntimeException e) {
                    // this constructor needs more than defaults: the next one
                }
            }
        } catch (RuntimeException | LinkageError e) {
            // no constructor of its can be found
        }
        return null;
    }

    /** Zeros and nulls; {@code empty}: an object of a mod's class as its constructor without arguments makes it. */
    private static Object[] arguments(net.minecraft.world.World world, Class<?>[] p, boolean empty)
            throws ReflectiveOperationException {
        Object[] args = new Object[p.length];
        args[0] = world;
        for (int i = 1; i < p.length; i++) {
            args[i] = p[i] == double.class ? 0.0 : p[i] == float.class ? 0.0f : p[i] == int.class ? 0
                    : p[i] == boolean.class ? Boolean.FALSE : p[i].isPrimitive() ? (byte) 0
                    : empty && SideSplit.modClass(p[i]) ? p[i].getConstructor().newInstance() : null;
        }
        return args;
    }

    private static int rank(Class<?>[] p) {
        return p.length == 1 ? 0 : p.length == 4 && p[1] == double.class ? 1 : 2 + p.length;
    }

    static Packet of(Entity e) {
        // a mod's subclass of a game kind (a thrown donut is a dropped item) is the mod's own entity: the game
        // kind's packet would build the plain game entity on the guest (rule entities.spawn-data)
        boolean game = !SideSplit.modClass(e.getClass());
        if (game && e instanceof ItemEntity) {
            return new AddItemPacket((ItemEntity) e);
        }
        if (e instanceof PlayerEntity) {
            AddPlayerPacket packet = new AddPlayerPacket((PlayerEntity) e);
            packet.y = MathHelper.floor(EntityViews.wireY(e) * 32.0);
            return packet;
        }
        if (game && e instanceof PaintingEntity) {
            return new AddPaintingPacket((PaintingEntity) e);
        }
        String key = Entities.getKey(e);
        if (e instanceof MobEntity && GAME_MOBS.contains(key)) {
            return new AddMobPacket((MobEntity) e);
        }
        Packet vehicle = game ? vehicle(e) : null;
        if (vehicle != null) {
            return vehicle;
        }
        NbtCompound nbt = new NbtCompound();
        // the save runs for the host's sync alone: what a mod's save code changes in its entity is put back
        // (rule entities.save-unchanged)
        if (key == null) {
            // a mod's entity it never registered (a projectile, a ray): its class and its save data, so a
            // guest builds it as single player has it (rule entities.unregistered)
            UnchangedSave.call(e, SideSplit::modClass, () -> {
                e.writeNbtWithoutId(nbt);
                return null;
            });
            nbt.putString(CLASS, e.getClass().getName());
            EntityFields.put(nbt, e);
            return SyncPacket.spawn(e.networkId, SyncPacket.nbt(nbt));
        }
        boolean saved = UnchangedSave.call(e, SideSplit::modClass, () -> e.writeNbt(nbt));
        return saved ? SyncPacket.spawn(e.networkId, SyncPacket.nbt(nbt)) : null;
    }

    /** The original server's vehicle and projectile spawns, by type and data. */
    private static Packet vehicle(Entity e) {
        if (e instanceof MinecartEntity) {
            return add(e, 10 + ((MinecartEntity) e).type, 0);
        }
        if (e instanceof BoatEntity) {
            return add(e, 1, 0);
        }
        if (e instanceof FishingBobberEntity) {
            // the official server names no angler: the client takes its nearest player (rule entities.spawn-data)
            return add(e, 90, 0);
        }
        if (e instanceof ArrowEntity) {
            MobEntity shooter = ((ArrowEntity) e).shooter;
            // no shooter (a dispenser's): the official tracker names the arrow itself, so its motion goes out
            return add(e, 60, shooter == null ? e.networkId : shooter.networkId);
        }
        if (e instanceof SnowballEntity) {
            return add(e, 61, 0);
        }
        if (e instanceof EggEntity) {
            return add(e, 62, 0);
        }
        if (e instanceof FireballEntity) {
            FireballEntity f = (FireballEntity) e;
            AddEntityPacket packet = add(e, 63, f.shooter == null ? 0 : f.shooter.networkId);
            packet.velocityX = (int) (f.accelerationX * 8000.0);
            packet.velocityY = (int) (f.accelerationY * 8000.0);
            packet.velocityZ = (int) (f.accelerationZ * 8000.0);
            return packet;
        }
        if (e instanceof PrimedTntEntity) {
            return add(e, 50, 0);
        }
        if (e instanceof FallingBlockEntity) {
            int block = ((FallingBlockEntity) e).block;
            return block == 12 ? add(e, 70, 0) : block == 13 ? add(e, 71, 0) : null;
        }
        return null;
    }

    private static AddEntityPacket add(Entity e, int type, int data) {
        AddEntityPacket packet = new AddEntityPacket();
        packet.id = e.networkId;
        packet.x = MathHelper.floor(e.x * 32.0);
        packet.y = MathHelper.floor(e.y * 32.0);
        packet.z = MathHelper.floor(e.z * 32.0);
        packet.type = type;
        packet.data = data;
        if (data > 0) {
            packet.velocityX = (int) (clamp(e.velocityX) * 8000.0);
            packet.velocityY = (int) (clamp(e.velocityY) * 8000.0);
            packet.velocityZ = (int) (clamp(e.velocityZ) * 8000.0);
        }
        return packet;
    }

    private static double clamp(double v) {
        return Math.max(-3.9, Math.min(3.9, v));
    }
}
