package lazuria.multiplayer.game.world;

import lazuria.multiplayer.game.server.Host;
import lazuria.multiplayer.game.server.Realms;
import lazuria.multiplayer.modcode.ModQuietSets;
import net.minecraft.world.World;

/** A mod's quiet set of a block ({@link ModQuietSets}): the guests that have its chunk get it with the tick's changes. */
public final class QuietBlocks implements ModQuietSets.Setter {
    @Override
    public boolean set(Object world, int x, int y, int z, int id) {
        return told((World) world, x, y, z, ((World) world).setBlockQuietly(x, y, z, id));
    }

    @Override
    public boolean set(Object world, int x, int y, int z, int id, int metadata) {
        return told((World) world, x, y, z, ((World) world).setBlockWithMetadataQuietly(x, y, z, id, metadata));
    }

    /** Only a change is told: a mod may set the same each tick. */
    @Override
    public boolean setMetadata(Object world, int x, int y, int z, int metadata) {
        World in = (World) world;
        boolean other = in.getBlockMetadata(x, y, z) != metadata;
        boolean set = in.setBlockMetadataQuietly(x, y, z, metadata);
        if (other) {
            told(in, x, y, z, set);
        }
        return set;
    }

    private static boolean told(World world, int x, int y, int z, boolean set) {
        Host host = set ? Host.running : null;
        Realms.Realm realm = host == null ? null : host.realms.of(world);
        if (realm != null) {
            realm.changes.notifyBlockChanged(x, y, z);
        }
        return set;
    }
}
