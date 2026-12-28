package lazuria.tests.accept.guest.together.evening;

import java.io.IOException;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.world.World;

/** What the evening's builders have of the play they are in: two guests, the host's world, and its order of acts and rests. */
public interface Hands {
    /** Something done at once. */
    interface Act {
        void run() throws IOException;
    }

    /** What a rest waits for. */
    interface Until {
        boolean met() throws IOException;
    }

    void then(Act act);

    void rest(int ticks);

    void until(int most, Until until, Act late);

    /** A line to the guest's client, handled on both sides when it answers. */
    String act(int guest, String line);

    PlayerEntity player(int guest);

    void stand(int guest, double x, double y, double z);

    /** Uses a block with what the guest holds. */
    void use(int guest, int x, int y, int z, int side);

    /** Puts a raw thing in the guest's inventory, on the host and on its client. */
    void give(int guest, int slot, int[] stack);

    World world();

    /** A block of the scene, which no player sets: ground, an ore, a hive. */
    void scene(int x, int y, int z, int id, int meta);

    /** What the guest sees otherwise than the host in its menu, inventory and cursor, or null. */
    String seesOther(int guest);

    void ok(String what);

    void fail(String what);

    void note(String what);
}
