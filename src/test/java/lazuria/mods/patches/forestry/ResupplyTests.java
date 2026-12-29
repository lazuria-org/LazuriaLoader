package lazuria.mods.patches.forestry;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public final class ResupplyTests {
    public static final class mod_Forestry {
        final List<Object> turns = new ArrayList<>();

        public boolean onTickInGame(float partial, ResupplyTests game) {
            turns.add(game.player);
            return true;
        }
    }

    private Object player;

    public static void testResupplyGetsOneTurnWithEachGuestsView() throws Exception {
        ResupplyTests game = new ResupplyTests();
        mod_Forestry bags = new mod_Forestry();
        ResupplyPatch patch = new ResupplyPatch();
        patch.find(Arrays.asList(new Object(), bags));
        List<String> players = Arrays.asList("first", "second", "third");
        for (String name : players) {
            game.player = name;
            patch.guestTick(name, game);
        }
        if (!players.equals(bags.turns)) {
            throw new AssertionError("backpack turn missed or repeated");
        }
    }
}
