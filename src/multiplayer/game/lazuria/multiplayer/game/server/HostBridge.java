package lazuria.multiplayer.game.server;

import lazuria.api.AdapterContext;
import lazuria.api.Severity;
import lazuria.hooks.b173.Access;
import lazuria.launch.LoginFeatures;
import lazuria.multiplayer.game.console.ChatCommands;
import lazuria.multiplayer.game.console.CommandSource;
import lazuria.multiplayer.game.guest.GuestActions;
import lazuria.multiplayer.game.guest.GuestBody;
import lazuria.multiplayer.game.guest.GuestMotion;
import lazuria.multiplayer.game.guest.GuestPlayer;
import lazuria.multiplayer.game.joined.GuestDeath;
import lazuria.multiplayer.game.joined.FailedGame;
import lazuria.multiplayer.game.joined.GuestSync;
import lazuria.multiplayer.game.joined.ScreenLines;
import lazuria.multiplayer.game.joined.GuestWorld;
import lazuria.multiplayer.game.joined.OwnJumps;
import lazuria.multiplayer.game.joined.LanDiscovery;
import lazuria.multiplayer.game.menus.GuestMenus;
import lazuria.multiplayer.game.menus.HostScreens;
import lazuria.multiplayer.game.modcode.GuestReplay;
import lazuria.multiplayer.game.modcode.SideSplit;
import lazuria.multiplayer.game.proof.Proof;
import lazuria.multiplayer.game.wire.Payloads;
import lazuria.multiplayer.game.wire.SyncPacket;
import lazuria.multiplayer.game.world.ChunkResidency;
import lazuria.multiplayer.game.world.HostExplosions;
import lazuria.multiplayer.game.world.HostSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.entity.Entity;
import net.minecraft.network.packet.LoginPacket;

/** The host adapter's game-linked half: routes the hook events to the running host or guest side. */
public final class HostBridge extends ReplayHooks {
    private static HostSettings settings;
    /** The host itself writes to the local chat: the chat-line hook lets it through. */
    static boolean passChat;
    /** Whether the game's start has ended. */
    static boolean begun;

    @Override
    public void started(AdapterContext context, Object minecraft) {
        begun = true;
        settings = new HostSettings(context);
        SyncPacket.register(settings, context);
        ChatCommands.start(context);
        SideSplit.start(context);
        if (settings.hosting()) {
            SideSplit.install(settings);
        }
        GuestSync.settings = settings;
        GuestSync.minecraft = (Minecraft) minecraft;
        Proof.start(settings, (Minecraft) minecraft);
        LanDiscovery.start(settings, (Minecraft) minecraft);
        FailedGame.listen(context);
        context.diagnostics().log(Severity.INFO, "host side channel packet " + settings.packet + " registered");
    }

    @Override
    public void tick(Object minecraft) {
        if (settings == null) {
            return;
        }
        GuestWorld.tick();
        HostSounds.displaying = false;
        if (settings.hosting()) {
            Host.tick((Minecraft) minecraft, settings);
        }
        if (settings.join) {
            GuestSync.tick((Minecraft) minecraft);
        }
        Host host = Host.running;
        if (host == null) {
            Proof.tick((Minecraft) minecraft);
        } else {
            host.stats.notCounting(() -> Proof.tick((Minecraft) minecraft));
        }
    }

    @Override
    public boolean screen(Object minecraft, Object screen) {
        Host host = Host.running;
        if (host == null) {
            HostScreens.opens((Screen) screen);
            return false;
        }
        return GuestMenus.captured(host, (Screen) screen);
    }

    @Override
    public boolean screenInput(Object screen, int kind, int a, int b, int c) {
        return HostScreens.input((Screen) screen, kind, a, b, c);
    }

    @Override
    public boolean screenRemoved(Object screen) {
        return HostScreens.closing((Screen) screen);
    }

    @Override
    public boolean slotReceived(Object handler, Object packet) {
        return GuestSync.slot((net.minecraft.network.packet.InventoryMenuSlotContentPacket) packet);
    }

    @Override
    public boolean rideReceived(Object packet) {
        return GuestWorld.rides((net.minecraft.network.packet.RideEntityPacket) packet);
    }

    @Override
    public boolean skipsEntityTick(Object world, Object entity) {
        Host host = Host.running;
        if (host == null) {
            return false;
        }
        DedicatedHost.cull(host.settings, (net.minecraft.entity.Entity) entity);
        return ((net.minecraft.entity.Entity) entity).rider instanceof GuestPlayer && !GuestMotion.tickingVehicle;
    }

    @Override
    public boolean saving(Object world) {
        return DedicatedHost.saving(Host.running, (net.minecraft.world.World) world);
    }

    @Override
    public Boolean prepareWorld(Object minecraft) {
        DedicatedHost.loadStartRegion(((Minecraft) minecraft).world);
        return Boolean.TRUE;
    }

    @Override
    public Boolean explosionBlocks(Object explosion, Object world) {
        Host host = Host.running;
        Realms.Realm realm = host == null ? null : host.realms.of((net.minecraft.world.World) world);
        if (realm == null || GuestReplay.muted()) {
            return null;
        }
        HostExplosions.blocks(host, realm.world, (net.minecraft.world.explosion.Explosion) explosion);
        return Boolean.TRUE;
    }

    @Override
    public Boolean lightsBetweenTicks() {
        return DedicatedHost.ticking ? null : Boolean.TRUE;
    }

    @Override
    public Object chunk(Object cache, int x, int z) {
        return ChunkResidency.get(cache, x, z);
    }

    @Override
    public void saved(Object world) {
        DedicatedHost.saved(Host.running, world);
    }

    @Override
    public boolean chatSend(Object player, Object text) {
        Host host = Host.running;
        String line = (String) text;
        if (host == null) {
            return false;
        }
        if (host.context != null && player == host.context) {
            if (line.startsWith("/")) {
                return host.console.commands.player(CommandSource.guest(host, host.context.guest), line);
            }
            host.console.chat(host.context.guest, line);
            return true;
        }
        return player == host.mc.player && host.hidden == null && host.console.localChat(line);
    }

    @Override
    public boolean chatLine(Object text) {
        Host host = Host.running;
        if (passChat || host == null || host.context == null) {
            return GuestDeath.running || ScreenLines.waits((String) text); // a joined client's own: the host's run says it
        }
        host.context.guest.send(new net.minecraft.network.packet.ChatMessagePacket((String) text));
        return true;
    }

    @Override
    public void mobSpawns(Object world) {
        Host host = Host.running;
        if (host != null && host.realms.of((net.minecraft.world.World) world) != null && settings.dedicated()) {
            Access.world_hostile_spawns_set(world, settings.spawnMonsters);
            Access.world_peaceful_spawns_set(world, settings.spawnAnimals);
        }
    }

    @Override
    public void entityEvent(Object world, Object entity, byte event) {
        Host host = Host.running;
        Realms.Realm realm = host == null ? null : host.realms.of((net.minecraft.world.World) world);
        if (realm != null && !(event == 3 && GuestBody.dying)) {
            realm.entities.entityEvent((Entity) entity, event);
        }
    }

    @Override
    public void blockEvent(Object world, int x, int y, int z, int type, int data) {
        Host host = Host.running;
        Realms.Realm realm = host == null ? null : host.realms.of((net.minecraft.world.World) world);
        if (realm != null) {
            realm.changes.blockEvent(x, y, z, type, data);
        }
    }

    @Override
    public boolean worldSet(Object minecraft, Object world, Object message, Object player) {
        Host host = Host.running;
        if (host != null) {
            return DimensionTravel.worldSet(host, (net.minecraft.world.World) world, (String) message,
                    (net.minecraft.entity.mob.player.PlayerEntity) player);
        }
        return settings != null && settings.join && GuestSync.worldSet((Minecraft) minecraft,
                (net.minecraft.world.World) world);
    }

    @Override
    public boolean payloadSend(Object world, int x, int z, String channel, byte[] data) {
        return world == null ? Payloads.send(channel, data) : Payloads.toSeers(world, x, z, channel, data);
    }

    @Override
    public boolean asGuest(Object player, Runnable action) {
        return GuestActions.as(player, action);
    }

    @Override
    public boolean addPlayer(Object handler, Object packet) {
        return GuestSync.addPlayer((net.minecraft.network.packet.AddPlayerPacket) packet);
    }

    @Override
    public boolean holdMining() {
        return Proof.digging();
    }

    @Override
    public boolean localBlockChange(Object world, int x, int y, int z) {
        return GuestWorld.refuse(world, x, y, z);
    }

    @Override
    public void forcing(Object entity) {
        GuestWorld.forcing(entity);
    }

    @Override
    public boolean localSpawn(Object world, Object entity) {
        return GuestWorld.refuseSpawn(world, entity);
    }

    @Override
    public void blockPacket(boolean begin) {
        GuestWorld.blockPacket(begin);
    }

    @Override
    public boolean blockEntitySet(Object world, int x, int y, int z, Object blockEntity) {
        return GuestWorld.keepBlockEntity(world, x, y, z, blockEntity);
    }

    @Override
    public void predicting(boolean begin) {
        GuestWorld.predicting(begin);
    }

    /**
     * A host's positional sound goes to its guests nearby, except where each client plays its own:
     * a guest's action (its client predicted it), the host's own player's action or a block event
     * (guests get the event and play it), the random display ticks around the host's player.
     */
    @Override
    public boolean sound(Object world, double x, double y, double z, Object name, float volume, float pitch) {
        if (GuestReplay.sound((String) name, x, y, z, volume, pitch)) {
            return true;
        }
        HostSounds.played((net.minecraft.world.World) world, (String) name, x, y, z, volume, pitch);
        return false;
    }

    @Override
    public boolean spawnProtected(Object world, Object player, int x, int z) {
        Host host = Host.running;
        return host != null && player instanceof GuestPlayer
                && GuestActions.protectedBucket(((GuestPlayer) player).guest, (net.minecraft.world.World) world, x, z);
    }

    @Override
    public void ownTick(Object player, boolean begin) {
        if (begin) {
            OwnJumps.begins((net.minecraft.entity.mob.player.PlayerEntity) player);
        } else {
            OwnJumps.ends((net.minecraft.entity.mob.player.PlayerEntity) player);
        }
    }

    @Override
    public void displayTicks(boolean begin) {
        HostSounds.displaying = begin;
    }

    @Override
    public void loginRequest(Object packet) {
        LoginPacket login = (LoginPacket) packet;
        login.seed = LoginFeatures.request(login.seed, Payloads.login());
    }

    @Override
    public boolean keepsWorld(Object world) {
        return Host.running != null && Host.running.realms.of((net.minecraft.world.World) world) != null;
    }

    @Override
    public void chunkSaved(Object chunk) {
        Realms.Realm realm = Host.running == null ? null
                : Host.running.realms.of(((net.minecraft.world.chunk.WorldChunk) chunk).world);
        if (realm != null) {
            realm.saves.written(chunk);
        }
    }
}
