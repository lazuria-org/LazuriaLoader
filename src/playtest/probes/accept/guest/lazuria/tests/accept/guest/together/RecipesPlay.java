package lazuria.tests.accept.guest.together;

import java.util.List;
import lazuria.multiplayer.game.server.Host;

/**
 * How Many Items on a guest's client shows how each thing of the 1.2.5 mods is made and what it is used for ({@code guests125
 * --play=recipes}, {@link RecipeList}).
 */
final class RecipesPlay extends Script {
    RecipesPlay(Host host, List<Mate> mates) {
        super(host, mates);
        then(this::floor);
        join(mates.get(0), 0.5, -1.5);
        rest(20);
        then(() -> {
            for (String line : mates.get(0).act("recipes").split("\n")) {
                System.out.println("PLAY " + line);
            }
        });
    }
}
