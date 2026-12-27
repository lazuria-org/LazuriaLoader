import java.io.File;
import java.util.ArrayList;
import java.util.List;
import lazuli.loader.adapter.modloader.server.Props;
import lazuli.loader.adapter.modloader.server.SiteHandler;
import lazuli.loader.adapter.modloader.server.Stats;
import lazuli.loader.spi.AdapterContext;
import lazuli.loader.spi.LoaderException;
import net.minecraft.command.handler.CommandHandler;
import net.minecraft.entity.Entity;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.network.packet.AddEntityPacket;
import net.minecraft.server.EntityMap;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.PendingCommand;
import net.minecraft.server.entity.mob.player.ServerPlayerEntity;
import net.minecraft.world.World;
import net.minecraft.world.chunk.ChunkSource;

/** The lazuli-loader's bridge from hook events to ModLoader and ModLoaderMP (server). */
public final class LazuliModLoaderHooks implements SiteHandler {
    private final List<String> classes = new ArrayList<>();

    @Override
    public void prepare(AdapterContext context, File gameDir, List<String> modClasses) {
        ModLoader.context = context;
        ModLoader.gameDir = gameDir;
        classes.addAll(modClasses);
    }

    @Override
    public void begin(Object server) {
        ModLoader.Init((MinecraftServer) server);
        try {
            ModLoader.loadConfig();
        } catch (java.io.IOException error) {
            throw new LoaderException("modloader.config", error.toString(), error);
        }
        MinecraftServer.LOGGER.info(ModLoader.VERSION + " Initializing...");
    }

    @Override
    public void load() {
        for (String name : classes) {
            addMod(MinecraftServer.class.getClassLoader(), name + ".class");
        }
    }

    /**
     * ModLoader's addMod: one mod class by its entry name ({@code mod_Foo.class}), skipped when nested
     * or set to {@code no} or {@code off} in ModLoader.cfg, or when not a BaseMod; else its settings,
     * then its constructor.
     */
    static void addMod(ClassLoader loader, String entry) {
        String name = entry.split("\\.")[0];
        if (name.contains("$") || Props.disabled(ModLoader.props, name)) {
            return;
        }
        String previous = ModLoader.loading;
        ModLoader.loading = name;
        try {
            Class<?> type = loader.loadClass(name);
            if (!BaseMod.class.isAssignableFrom(type)) {
                return;
            }
            Props.setup(type, new File(ModLoader.gameDir, "config"), MLProp.class);
            BaseMod mod = (BaseMod) type.newInstance();
            ModLoader.MODS.add(mod);
            System.out.println("Mod Loaded: " + mod);
            MinecraftServer.LOGGER.info("Mod Loaded: " + mod);
        } catch (Throwable error) {
            System.out.println("Failed to load mod from \"" + entry + "\"");
            ModLoader.ThrowException("Exception occured in ModLoader", error);
        } finally {
            ModLoader.loading = previous;
        }
    }

    @Override
    public void finish() {
        ModLoader.props.setProperty("loggingLevel", ModLoader.cfgLoggingLevel.getName());
        for (BaseMod mod : new ArrayList<>(ModLoader.MODS)) {
            mod.ModsLoaded();
            if (!ModLoader.props.containsKey(mod.getClass().getName())) {
                ModLoader.props.setProperty(mod.getClass().getName(), "on");
            }
        }
        Stats.register();
        try {
            ModLoader.saveConfig();
        } catch (java.io.IOException error) {
            throw new LoaderException("modloader.config", error.toString(), error);
        }
    }

    @Override
    public void tick(Object server) {
        ModLoader.OnTick((MinecraftServer) server);
    }

    @Override
    public void populate(Object world, Object generator, int chunkX, int chunkZ) {
        ModLoader.PopulateChunk((ChunkSource) generator, chunkX << 4, chunkZ << 4, (World) world);
    }

    @Override
    public void login(Object player) {
        ModLoaderMp.HandleAllLogins((ServerPlayerEntity) player);
    }

    @Override
    public void tracked(Object tracker, Object entity) {
        ModLoaderMp.HandleEntityTrackers((EntityMap) tracker, (Entity) entity);
    }

    /**
     * A registered mod entity's spawn packet: its own packet (mod id "Spawn", type the entity id as
     * a signed byte) when it is {@link ISpawnable}, else the vehicle spawn packet with its id and,
     * when registered with an owner, the id of the entity in its public {@code owner} field.
     */
    @Override
    public Object spawnPacket(Object object) {
        Entity entity = (Entity) object;
        EntityTrackerEntry2 entry = ModLoaderMp.HandleEntityTrackerEntries(entity);
        if (entry == null) {
            return null;
        }
        if (entity instanceof ISpawnable) {
            Packet230ModLoader packet = ((ISpawnable) entity).getSpawnPacket();
            packet.modId = "Spawn".hashCode();
            packet.packetType = entry.entityId > 127 ? entry.entityId - 256 : entry.entityId;
            return packet;
        }
        if (!entry.entityHasOwner) {
            return new AddEntityPacket(entity, entry.entityId);
        }
        try {
            java.lang.reflect.Field field = entity.getClass().getField("owner");
            if (!Entity.class.isAssignableFrom(field.getType())) {
                throw new Exception(String.format("Entity's owner field must be of type Entity, but it is of type %s.",
                        field.getType()));
            }
            Entity owner = (Entity) field.get(entity);
            return new AddEntityPacket(entity, entry.entityId, owner == null ? entity.networkId : owner.networkId);
        } catch (Exception error) {
            ModLoader.getLogger().throwing("EntityTrackerEntry", "getSpawnPacket", error);
            ModLoader.ThrowException(String.format("Error sending spawn packet for entity of type %s.",
                    entity.getClass()), error);
            return null;
        }
    }

    @Override
    public int fuel(Object stack, int value) {
        return stack == null || value != 0 ? value : ModLoader.AddAllFuel(((ItemStack) stack).getItem().id);
    }

    @Override
    public void smelted(Object player, Object stack) {
        ModLoader.TakenFromFurnace((PlayerEntity) player, (ItemStack) stack);
    }

    @Override
    public boolean command(Object handler, Object pending) {
        PendingCommand command = (PendingCommand) pending;
        return ModLoaderMp.handleCommand(command.command, command.source.getCommandSourceName(), command.source,
                (CommandHandler) handler);
    }

    @Override
    public void setTime(Object world, long time) {
        ((World) world).setTime(time);
    }

    @Override
    public void crafted(Object player, Object stack) {
        ModLoader.TakenFromCrafting((PlayerEntity) player, (ItemStack) stack);
    }
}
