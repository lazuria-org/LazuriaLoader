package lazuria.multiplayer.game.plugins;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import lazuria.multiplayer.game.entities.EntityViews;
import lazuria.multiplayer.game.guest.Guest;
import lazuria.multiplayer.game.guest.GuestPlayer;
import lazuria.multiplayer.game.server.Host;
import lazuria.multiplayer.game.server.Realms;
import lazuria.multiplayer.plugins.api.ServerPlugin;
import net.minecraft.block.Block;
import net.minecraft.network.packet.ChatMessagePacket;
import net.minecraft.world.World;

/** Keep game types on the game side of the class loader boundary. */
public final class PluginAccess implements ServerPlugin.Access {
    private final Host host;

    public PluginAccess(Host host) { this.host = host; }
    public void log(String line) { host.log(line); }
    public List<String> mods() { return host.settings.modFiles; }
    public boolean op(String player) { return host.lists.op(player); }

    public List<String> online() {
        List<String> names = new ArrayList<>();
        for (Guest guest : host.playing()) names.add(guest.name);
        return Collections.unmodifiableList(names);
    }

    public void tell(String name, String text) {
        for (Guest guest : host.playing()) {
            if (guest.name.equalsIgnoreCase(name)) guest.send(new ChatMessagePacket(text));
        }
    }

    private GuestPlayer player(String name) {
        for (Guest guest : host.playing()) if (guest.name.equalsIgnoreCase(name)) return guest.player;
        throw new IllegalArgumentException("offline player: " + name);
    }

    public ServerPlugin.Position spawn(String name) {
        return GuestServices.spawn(player(name).world);
    }

    public boolean travel(String name, ServerPlugin.Position destination) {
        return Host.running == host && GuestServices.travel(player(name), destination);
    }

    public boolean deliver(String name, List<ServerPlugin.Grant> items) {
        return Host.running == host && GuestServices.deliver(player(name), items);
    }

    public ServerPlugin.Position position(String name) {
        GuestPlayer guest = player(name);
        return new ServerPlugin.Position(guest.world.dimension.id, (int) Math.floor(guest.x),
                (int) Math.floor(EntityViews.feet(guest)), (int) Math.floor(guest.z));
    }

    public int dimension(String name) {
        for (Guest guest : host.playing()) {
            if (guest.name.equalsIgnoreCase(name)) return guest.player.world.dimension.id;
        }
        throw new IllegalArgumentException("offline player: " + name);
    }

    private World world(int dimension) {
        for (Realms.Realm realm : host.realms.all()) {
            if (realm.world.dimension.id == dimension) return realm.world;
        }
        throw new IllegalArgumentException("inactive dimension: " + dimension);
    }

    public int block(int dimension, int x, int y, int z) {
        World world = world(dimension);
        return y < 0 || y >= 128 || !world.isChunkLoaded(x, y, z) ? -1 : world.getBlock(x, y, z);
    }

    public boolean setBlock(String owner, int dim, int x, int y, int z, int id, int metadata) {
        if (id < 0 || id >= Block.BY_ID.length || id != 0 && Block.BY_ID[id] == null
                || metadata < 0 || metadata > 15 || block(dim, x, y, z) < 0 || Host.running != host) return false;
        World world = world(dim);
        String previous = host.edits.plugin;
        host.edits.plugin = owner;
        try {
            return world.setBlockWithMetadata(x, y, z, id, metadata);
        } finally {
            host.edits.plugin = previous;
        }
    }
}
