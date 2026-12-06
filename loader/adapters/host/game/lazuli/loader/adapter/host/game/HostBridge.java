package lazuli.loader.adapter.host.game;

import lazuli.loader.adapter.host.HostHooks;
import lazuli.loader.core.net.LoginFeatures;
import lazuli.loader.hooks.b173.Access;
import lazuli.loader.spi.AdapterContext;
import lazuli.loader.spi.Severity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.entity.Entity;
import net.minecraft.network.packet.LoginPacket;

/** The host adapter's game-linked half: routes the hook events to the running host or guest side. */
public final class HostBridge implements HostHooks {
    private static HostSettings settings;

    @Override
    public void started(AdapterContext context, Object minecraft) {
        settings = new HostSettings(context.environment(), context.diagnostics());
        try {
            Access.registry_packet(settings.packet, true, true, SyncPacket.class);
        } catch (RuntimeException error) {
            throw context.diagnostics().fatal("host.packet-id", String.valueOf(settings.packet), "packet id "
                    + settings.packet + " is taken by another mod (" + error.getMessage()
                    + "); set host.packet to a free id on the host and every guest");
        }
        GuestSync.settings = settings;
        GuestSync.minecraft = (Minecraft) minecraft;
        Proof.start(settings, (Minecraft) minecraft);
        if (settings.discover) {
            LanDiscovery.start(settings, (Minecraft) minecraft);
        }
        context.diagnostics().log(Severity.INFO, "host side channel packet " + settings.packet + " registered");
    }

    @Override
    public void tick(Object minecraft) {
        Minecraft mc = (Minecraft) minecraft;
        if (settings == null) {
            return;
        }
        if (settings.hosting()) {
            Host.tick(mc, settings);
        }
        if (settings.join) {
            GuestSync.tick(mc);
        }
        Proof.tick(mc);
    }

    @Override
    public boolean screen(Object minecraft, Object screen) {
        Host host = Host.running;
        return host != null && GuestMenus.captured(host, (Screen) screen);
    }

    @Override
    public void saving(Object world) {
        Host host = Host.running;
        if (host != null && host.world == world) {
            host.saving();
        }
    }

    @Override
    public void entityEvent(Object world, Object entity, byte event) {
        Host host = Host.running;
        if (host != null && host.world == world) {
            host.entities.entityEvent((Entity) entity, event);
        }
    }

    @Override
    public void blockEvent(Object world, int x, int y, int z, int type, int data) {
        Host host = Host.running;
        if (host != null && host.world == world) {
            host.changes.blockEvent(x, y, z, type, data);
        }
    }

    @Override
    public void worldSet(Object minecraft, Object world) {
        GuestSync.worldSet((Minecraft) minecraft, (net.minecraft.world.World) world);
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
    public void loginRequest(Object packet) {
        LoginPacket login = (LoginPacket) packet;
        login.seed = LoginFeatures.request(login.seed, LoginFeatures.HOST_SYNC);
    }
}
