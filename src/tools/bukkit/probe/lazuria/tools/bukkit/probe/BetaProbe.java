package lazuria.tools.bukkit.probe;

import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.event.Event;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockListener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerListener;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.java.JavaPlugin;

/** Compile once, run the same archive on both hosts. No Poseidon-specific calls. */
public final class BetaProbe extends JavaPlugin {
    public void onEnable() {
        PluginManager manager = getServer().getPluginManager();
        manager.registerEvent(Event.Type.PLAYER_JOIN, new PlayerListener() {
            public void onPlayerJoin(PlayerJoinEvent event) {
                System.out.println("BETA_PROBE join " + event.getPlayer().getName());
            }
        }, Event.Priority.Normal, this);
        manager.registerEvent(Event.Type.BLOCK_BREAK, new BlockListener() {
            public void onBlockBreak(BlockBreakEvent event) {
                if ((event.getBlock().getX() & 15) == 7) {
                    event.setCancelled(true);
                    System.out.println("BETA_PROBE denied local x=7");
                }
            }
        }, Event.Priority.Normal, this);
        getServer().getScheduler().scheduleSyncDelayedTask(this, () -> System.out.println("BETA_PROBE task"), 2L);
        System.out.println("BETA_PROBE enabled");
    }

    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        sender.sendMessage("Beta probe OK");
        System.out.println("BETA_PROBE command op=" + sender.isOp());
        return true;
    }

    public void onDisable() { System.out.println("BETA_PROBE disabled"); }
}
