package lazuria.tests.accept.guest.together;

import java.util.List;
import lazuria.multiplayer.game.server.Host;
import lazuria.tests.accept.guest.together.evening.Evening;
import lazuria.tests.accept.guest.together.evening.Hands;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.world.World;

/**
 * What two players do of an evening ({@link Evening}): out of raw things alone one makes what each mod has of the first
 * hours, at a real table by clicks, sets it down, runs it and takes out what it made; the other looks on and uses it. Then
 * the host starts again and all of it still works. What cannot be made, or needs a hand no player has, fails.
 */
final class EveningPlay extends Script {
    private static final int WIDE = 24;
    /** The floor's depth, for what digs. */
    private static final int DEEP = 6;

    EveningPlay(Host host, List<Mate> mates) {
        super(host, mates);
        boolean again = Boolean.getBoolean("accept.again");
        if (!again) {
            then(this::ground);
        }
        join(mates.get(0), 0.5, 0.5);
        join(mates.get(1), 2.5, -1.5);
        if (!again) {
            then(this::ground);
        }
        rest(70);
        then(() -> new Evening(new Mine()).play(again, System.getenv("EVENING_LEGS")));
    }

    /** What was built stands where the floor would be laid anew. */
    @Override
    boolean laid() {
        return Boolean.getBoolean("accept.again") ? world.block(0, Y - 1, 0) == 1 : super.laid();
    }

    private void ground() {
        for (int x = -WIDE; x <= WIDE; x++) {
            for (int z = -WIDE; z <= WIDE; z++) {
                for (int y = Y - DEEP; y < Y + 12; y++) {
                    if (world.block(x, y, z) != (y < Y ? 1 : 0)) {
                        world.setBlock(x, y, z, y < Y ? 1 : 0, 0);
                    }
                }
            }
        }
    }

    /** This play, as the builders have it. What an act throws fails that act, and the evening goes on. */
    private final class Mine implements Hands {
        @Override
        public void then(Act act) {
            EveningPlay.this.then(() -> {
                try {
                    act.run();
                } catch (Mate.Lost gone) {
                    throw gone;
                } catch (RuntimeException | LinkageError error) {
                    error.printStackTrace(System.out);
                    fail("threw: " + error);
                }
            });
        }

        @Override
        public void rest(int ticks) {
            EveningPlay.this.rest(ticks);
        }

        @Override
        public void until(int most, Until until, Act late) {
            EveningPlay.this.until(most, until::met, late::run);
        }

        @Override
        public String act(int guest, String line) {
            return mates.get(guest).act(line);
        }

        @Override
        public PlayerEntity player(int guest) {
            return mates.get(guest).player();
        }

        @Override
        public void stand(int guest, double x, double y, double z) {
            new HostedGame(host, mates.get(guest)).stand(x, y, z, 0.0F, 30.0F);
        }

        @Override
        public void use(int guest, int x, int y, int z, int side) {
            new HostedGame(host, mates.get(guest)).use(x, y, z, side);
        }

        @Override
        public void give(int guest, int slot, int[] stack) {
            new HostedGame(host, mates.get(guest)).give(slot, stack);
        }

        @Override
        public World world() {
            return host.world;
        }

        @Override
        public void scene(int x, int y, int z, int id, int meta) {
            world.setBlock(x, y, z, id, meta);
        }

        @Override
        public String seesOther(int guest) {
            return Script.seesOther(mates.get(guest));
        }

        @Override
        public void ok(String what) {
            Script.ok(what);
        }

        @Override
        public void fail(String what) {
            Script.fail(what);
        }

        @Override
        public void note(String what) {
            System.out.println("PLAY note " + what);
        }
    }
}
