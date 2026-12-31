package lazuria.probes;

import lazuria.multiplayer.game.guest.Guest;
import lazuria.multiplayer.game.server.Host;
import lazuria.multiplayer.game.server.PlayerDirectory;
import lazuria.multiplayer.plugins.api.ServerPlugin;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.Vec3i;
import net.minecraft.world.World;

/** Test-only setup and independent observation. The guests themselves use the chest over protocol 14. */
public final class MenuProbe implements ServerPlugin {
    private static final int Y = 110;
    private int x, z;
    private boolean ready;

    public void enable(Context context) {
        context.command("arena", "", (sender, args) -> {
            if (sender.console()) return;
            Host host = Host.running;
            if (!ready) setup(host.world);
            for (Guest guest : host.playing()) {
                if (!guest.name.equals(sender.name())) continue;
                double offset = sender.name().equals("Owner") ? 1.5 : -0.5;
                PlayerDirectory.teleport(guest.player, x + offset, Y, z + 2.5, 180, 0);
                sender.reply("ARENA " + x + " " + Y + " " + z);
            }
        });
        context.command("checkbag", "", (sender, args) -> {
            for (Guest guest : Host.running.playing()) {
                if (!guest.name.equals(sender.name())) continue;
                int torches = 0, bread = 0, picks = 0;
                for (ItemStack stack : guest.player.inventory.items) {
                    if (stack == null) continue;
                    if (stack.id == 50) torches += stack.size;
                    else if (stack.id == 297) bread += stack.size;
                    else if (stack.id == 270) picks += stack.size;
                }
                sender.reply("BAG " + torches + " " + bread + " " + picks);
            }
        });
        context.command("checkchest", "", (sender, args) -> {
            Host host = Host.running;
            Inventory chest = (Inventory) host.world.getBlockEntity(x, Y, z);
            ItemStack stone = chest.getItem(0);
            if (stone == null || stone.id != 1 || stone.size != 1) throw new AssertionError("stone lost");
            for (Guest guest : host.playing()) {
                if (guest.name.equals(sender.name())) {
                    sender.reply("CHEST one stone, " + (guest.player.menu == guest.player.playerMenu ? "closed" : "open"));
                }
            }
        });
    }

    private void setup(World world) {
        Vec3i spawn = world.getSpawnPoint();
        x = (spawn.x & ~15) + 8;
        z = (spawn.z & ~15) + 8;
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -1; dz <= 3; dz++) {
                world.setBlock(x + dx, Y - 1, z + dz, 1);
                for (int dy = 0; dy <= 3; dy++) world.setBlock(x + dx, Y + dy, z + dz, 0);
            }
        }
        world.setBlock(x, Y, z, 54);
        Inventory chest = (Inventory) world.getBlockEntity(x, Y, z);
        chest.setItem(0, new ItemStack(1, 1, 0));
        ready = true;
    }
}
