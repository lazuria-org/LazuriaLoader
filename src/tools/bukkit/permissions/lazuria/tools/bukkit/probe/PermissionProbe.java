package lazuria.tools.bukkit.probe;

import com.nijiko.permissions.PermissionHandler;
import com.nijikokun.bukkit.Permissions.Permissions;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

/** Optional disposable test. Supply the legacy Permissions plugin separately. */
public final class PermissionProbe extends JavaPlugin {
    public void onEnable() { }
    public void onDisable() { }

    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        Player player = (Player) sender;
        String world = player.getWorld().getName(), name = player.getName();
        Permissions perms = (Permissions) getServer().getPluginManager().getPlugin("Permissions");
        PermissionHandler handler = perms.getHandler();
        String node = "probe.temporary";
        if (handler.has(player, node)) throw new IllegalStateException("Expected an unprivileged account");
        handler.addUserPermission(world, name, node);
        try {
            if (!handler.has(player, node)) throw new IllegalStateException("Expected a grant");
        } finally {
            handler.removeUserPermission(world, name, node);
        }
        if (handler.has(player, node)) throw new IllegalStateException("Expected revocation");
        sender.sendMessage("Permission checks OK");
        return true;
    }
}
