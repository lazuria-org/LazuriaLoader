package lazuria.tools.bukkit;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import java.util.function.BiFunction;
import lazuria.multiplayer.plugins.api.ServerPlugin;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Server;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.permissions.Permission;

final class Views {
    private final ServerPlugin.Context context;
    private final Server server;
    private final Map<String, Player> players = new HashMap<>();
    private final Map<Integer, World> worlds = new HashMap<>();
    boolean failed;

    Views(ServerPlugin.Context host, Server server) {
        context = host;
        this.server = server;
    }

    static <T> T proxy(Class<T> type, String label, BiFunction<String, Object[], Object> calls) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (object, method, args) -> {
            switch (method.getName()) {
                case "toString": return label;
                case "equals": return object == args[0];
                case "hashCode": return System.identityHashCode(object);
                default: return calls.apply(method.getName(), args == null ? new Object[0] : args);
            }
        }));
    }

    UnsupportedOperationException unsupported(String method) {
        failed = true;
        return new UnsupportedOperationException("Unsupported Beta Bukkit call " + method);
    }

    Player player(String name) {
        return players.computeIfAbsent(name, key -> proxy(Player.class, key,
                (method, args) -> sender(key, null, null, method, args)));
    }

    void left(String name) { players.remove(name); }

    Player actor(ServerPlugin.Change change) {
        if (change.cause == ServerPlugin.Cause.PLAYER) return player(change.actor);
        String name = change.owner.isEmpty() ? "[" + change.cause + "]" : change.owner;
        return proxy(Player.class, name, (method, args) -> sender(name, null, change, method, args));
    }

    CommandSender console(ServerPlugin.Sender source) {
        return proxy(CommandSender.class, source.name(), (method, args) -> sender(source.name(), source, null, method, args));
    }

    private Object sender(String name, ServerPlugin.Sender source, ServerPlugin.Change change, String method, Object[] args) {
        switch (method) {
            case "getName": case "getDisplayName": return name;
            case "getServer": return server;
            case "getWorld": return world(change == null ? context.dimension(name) : change.dimension);
            case "isOnline": return change == null && context.online().contains(name);
            case "isPlayer": return source == null;
            case "isOp": return source != null || change == null && context.op(name);
            case "hasPermission":
                String node = args[0] instanceof Permission ? ((Permission) args[0]).getName() : (String) args[0];
                return source != null || change == null && context.has(name, node);
            case "sendMessage":
                if (source != null) source.reply((String) args[0]);
                else if (change == null) context.tell(name, (String) args[0]);
                return null;
            default: throw unsupported("CommandSender." + method);
        }
    }

    World world(int dimension) {
        return worlds.computeIfAbsent(dimension, dim -> {
            String name = dim == 0 ? "world" : "world_" + dim;
            return proxy(World.class, name, (method, args) -> {
                switch (method) {
                    case "getName": return name;
                    case "getBlockAt": case "getBlockTypeIdAt":
                        int x = (Integer) args[0], y = (Integer) args[1], z = (Integer) args[2];
                        int id = context.block(dim, x, y, z);
                        if (id < 0) throw unsupported("World.getBlockAt in unloaded terrain");
                        return method.equals("getBlockAt") ? block(dim, x, y, z, id) : id;
                    default: throw unsupported("World." + method);
                }
            });
        });
    }

    Block block(ServerPlugin.Change edit, int id) {
        return block(edit.dimension, edit.x, edit.y, edit.z, id);
    }

    private Block block(int dim, int x, int y, int z, int id) {
        String position = dim + "/" + x + "," + y + "," + z;
        return proxy(Block.class, position, (method, args) -> {
            switch (method) {
                case "getState": return proxy(BlockState.class, position, (op, values) ->
                        op.equals("getBlock") ? block(dim, x, y, z, id) : read(dim, x, y, z, id, op));
                case "setTypeId": return context.setBlock(dim, x, y, z, (Integer) args[0], 0);
                default: return read(dim, x, y, z, id, method);
            }
        });
    }

    private Object read(int dim, int x, int y, int z, int id, String method) {
        switch (method) {
            case "getWorld": return world(dim);
            case "getX": return x;
            case "getY": return y;
            case "getZ": return z;
            case "getLocation": return new Location(world(dim), x, y, z);
            case "getType": return Material.getMaterial(id);
            case "getTypeId": return id;
            default: throw unsupported("Block." + method);
        }
    }
}
