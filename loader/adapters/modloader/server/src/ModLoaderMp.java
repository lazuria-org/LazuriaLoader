import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lazuli.loader.adapter.modloader.server.Network;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.command.handler.CommandHandler;
import net.minecraft.command.source.CommandSource;
import net.minecraft.entity.Entity;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.network.packet.ChatMessagePacket;
import net.minecraft.network.packet.Packet;
import net.minecraft.server.EntityMap;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.entity.mob.player.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.world.World;

/** ModLoaderMP's server API, reimplemented from its behaviour by the lazuli-loader. */
public class ModLoaderMp {
    public static final String NAME = "ModLoaderMP";
    public static final String VERSION = "Beta 1.6.6v4 (lazuli-loader)";
    /** Iterated when an entity starts being tracked: registration order, every run. */
    private static final Map<Class<?>, Pair> TRACKERS = new LinkedHashMap<>();
    private static final Map<Class<?>, EntityTrackerEntry2> ENTRIES = new HashMap<>();
    static final List<String> BANNED = new ArrayList<>();
    private static boolean initialized;

    public static void InitModLoaderMp() {
        if (!initialized) {
            initialized = true;
            Network.registerPacket(Packet230ModLoader.class, BANNED);
            Log("ModLoaderMP " + VERSION + " Initialized");
        }
    }

    public static void RegisterEntityTracker(Class<?> type, int range, int rate) {
        InitModLoaderMp();
        if (TRACKERS.containsKey(type)) {
            System.out.println("RegisterEntityTracker error: entityClass already registered.");
        } else {
            TRACKERS.put(type, new Pair(range, rate));
        }
    }

    public static void RegisterEntityTrackerEntry(Class<?> type, int id) {
        RegisterEntityTrackerEntry(type, false, id);
    }

    public static void RegisterEntityTrackerEntry(Class<?> type, boolean hasOwner, int id) {
        InitModLoaderMp();
        if (id > 255) {
            System.out.println("RegisterEntityTrackerEntry error: entityId cannot be greater than 255.");
        }
        if (ENTRIES.containsKey(type)) {
            System.out.println("RegisterEntityTrackerEntry error: entityClass already registered.");
        } else {
            ENTRIES.put(type, new EntityTrackerEntry2(id, hasOwner));
        }
    }

    /** At login: the mod check (mod id "ModLoaderMP", type 0), then each MP mod's HandleLogin. */
    public static void HandleAllLogins(ServerPlayerEntity player) {
        InitModLoaderMp();
        Packet230ModLoader check = new Packet230ModLoader();
        check.modId = NAME.hashCode();
        check.packetType = 0;
        player.networkHandler.sendPacket(check);
        for (BaseMod mod : new ArrayList<>(ModLoader.MODS)) {
            if (mod instanceof BaseModMp) {
                ((BaseModMp) mod).HandleLogin(player);
            }
        }
    }

    public static void HandleAllPackets(Packet230ModLoader packet, ServerPlayerEntity player) {
        InitModLoaderMp();
        if (packet.modId == NAME.hashCode()) {
            if (packet.packetType == 0) {
                LazuliModCheck.response(packet, player);
            } else if (packet.packetType == 1) {
                LazuliModCheck.sendKey(packet, player);
            }
            return;
        }
        for (BaseMod mod : new ArrayList<>(ModLoader.MODS)) {
            if (mod instanceof BaseModMp && ((BaseModMp) mod).getId() == packet.modId) {
                ((BaseModMp) mod).HandlePacket(packet, player);
                return;
            }
        }
    }

    /** Starts tracking an entity of the first registered class it is an instance of. */
    public static void HandleEntityTrackers(EntityMap tracker, Entity entity) {
        InitModLoaderMp();
        for (Map.Entry<Class<?>, Pair> entry : TRACKERS.entrySet()) {
            if (entry.getKey().isInstance(entity)) {
                Pair pair = entry.getValue();
                tracker.startTracking(entity, (Integer) pair.getLeft(), (Integer) pair.getRight(), true);
                return;
            }
        }
    }

    public static EntityTrackerEntry2 HandleEntityTrackerEntries(Entity entity) {
        InitModLoaderMp();
        return ENTRIES.get(entity.getClass());
    }

    public static void SendPacketToAll(BaseModMp mod, Packet230ModLoader packet) {
        InitModLoaderMp();
        packet.modId = require(mod, "SendPacketToAll").getId();
        Network.toAll(packet);
    }

    public static void SendPacketTo(BaseModMp mod, ServerPlayerEntity player, Packet230ModLoader packet) {
        InitModLoaderMp();
        packet.modId = require(mod, "SendPacketTo").getId();
        player.networkHandler.sendPacket(packet);
    }

    public static void Log(String message) {
        MinecraftServer.LOGGER.info(message);
        ModLoader.getLogger().fine(message);
        System.out.println(message);
    }

    public static World GetPlayerWorld(PlayerEntity player) {
        for (ServerWorld world : ModLoader.getMinecraftServerInstance().worlds) {
            if (world.players.contains(player)) {
                return world;
            }
        }
        return null;
    }

    public static void getCommandInfo(CommandSource source) {
        for (BaseMod mod : new ArrayList<>(ModLoader.MODS)) {
            if (mod instanceof BaseModMp) {
                ((BaseModMp) mod).GetCommandInfo(source);
            }
        }
    }

    public static boolean handleCommand(String command, String sender, CommandSource source, CommandHandler handler) {
        boolean handled = false;
        for (BaseMod mod : new ArrayList<>(ModLoader.MODS)) {
            if (mod instanceof BaseModMp && ((BaseModMp) mod).HandleCommand(command, sender, source, handler)) {
                handled = true;
            }
        }
        return handled;
    }

    public static void sendChatToAll(String sender, String message) {
        sendChatToAll(sender + ": " + message);
    }

    public static void sendChatToAll(String message) {
        Network.toAll(new ChatMessagePacket(message));
        MinecraftServer.LOGGER.info(message);
    }

    public static void sendChatToOps(String sender, String message) {
        sendChatToOps("§7(" + sender + ": " + message + ")");
    }

    public static void sendChatToOps(String message) {
        Network.toOps(new ChatMessagePacket(message));
        MinecraftServer.LOGGER.info(message);
    }

    /** A tile entity's description packet: ModLoaderMP's type 1 with the mod id and position first. */
    public static Packet GetTileEntityPacket(BaseModMp mod, int x, int y, int z, int type, int[] ints, float[] floats,
            String[] strings) {
        Packet230ModLoader packet = new Packet230ModLoader();
        packet.modId = NAME.hashCode();
        packet.packetType = 1;
        packet.shouldDelay = true;
        int extra = ints == null ? 0 : ints.length;
        int[] data = new int[extra + 5];
        data[0] = mod.getId();
        data[1] = x;
        data[2] = y;
        data[3] = z;
        data[4] = type;
        if (extra != 0) {
            System.arraycopy(ints, 0, data, 5, extra);
        }
        packet.dataInt = data;
        packet.dataFloat = floats;
        packet.dataString = strings;
        return packet;
    }

    public static void SendTileEntityPacket(BlockEntity tile) {
        Network.toAll(tile.createUpdatePacket());
    }

    public static BaseModMp GetModInstance(Class<?> type) {
        for (BaseMod mod : new ArrayList<>(ModLoader.MODS)) {
            if (mod instanceof BaseModMp && type.isInstance(mod)) {
                return (BaseModMp) mod;
            }
        }
        return null;
    }

    private static BaseModMp require(BaseModMp mod, String method) {
        if (mod == null) {
            throw new IllegalArgumentException("baseModMp cannot be null.");
        }
        return mod;
    }
}
