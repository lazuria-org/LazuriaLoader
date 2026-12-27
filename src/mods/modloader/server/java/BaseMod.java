import java.util.Random;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.World;

/** ModLoader's mod base class (server API), reimplemented by the lazuria-loader modloader adapter. */
public abstract class BaseMod {
    public int AddFuel(int itemId) {
        return 0;
    }

    public boolean DispenseEntity(World world, double x, double y, double z, int dx, int dz, ItemStack stack) {
        return false;
    }

    public void GenerateNether(World world, Random random, int blockX, int blockZ) {
    }

    public void GenerateSurface(World world, Random random, int blockX, int blockZ) {
    }

    public void OnTickInGame(MinecraftServer server) {
    }

    public void ModsLoaded() {
    }

    public void TakenFromCrafting(PlayerEntity player, ItemStack stack) {
    }

    public void TakenFromFurnace(PlayerEntity player, ItemStack stack) {
    }

    public void OnItemPickup(PlayerEntity player, ItemStack stack) {
    }

    /** The class name, a space and {@link #Version()}; ModLoaderMP hashes it into the mod id. */
    @Override
    public String toString() {
        return getClass().getName() + " " + Version();
    }

    public abstract String Version();
}
