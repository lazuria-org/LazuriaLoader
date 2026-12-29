package lazuria.multiplayer.game.world;

import lazuria.api.AdapterContext;
import lazuria.multiplayer.WorldHooks;
import lazuria.multiplayer.game.modcode.ModTicks;
import lazuria.multiplayer.modcode.ModQuietSets;
import net.minecraft.world.World;

/** What mods do in a host's world, handed to its rules. */
public final class WorldBridge implements WorldHooks {
    public WorldBridge(AdapterContext context) {
        lazuria.multiplayer.game.modcode.SideSplit.start(context);
    }

    @Override
    public boolean blockEntityRuns(Object blockEntity) {
        return ModTicks.blockEntity(blockEntity);
    }

    @Override
    public boolean entityRuns(Object entity, boolean rides) {
        return ModTicks.entity(entity, rides);
    }

    @Override
    public void tickingChunks(Object world) {
        KeptChunks.active((World) world);
    }

    @Override
    public ModQuietSets.Setter quietSetter() {
        return new QuietBlocks();
    }
}
