package lazuria.tests.accept.guest.together;

import java.util.List;
import lazuria.multiplayer.game.server.Host;

/** Two guests' item lists: each shows every kind the 1.2.5 mods give, under its own name ({@link ItemLists}). */
final class ListPlay extends Script {
    ListPlay(Host host, List<Mate> mates) {
        super(host, mates);
        then(this::floor);
        join(mates.get(0), 0.5, -1.5);
        join(mates.get(1), 2.5, -1.5);
        rest(20);
        for (Mate mate : mates) {
            then(() -> {
                String[] told = mate.act("lists items.tsv").split(" ", 4);
                String all = told[1] + " kinds of 1.2.5 mods, of " + told[0] + " in the item list of " + mate.name;
                if (told[2].equals("0")) {
                    ok(all);
                } else {
                    fail(all + ": " + told[2] + " missing or without their name: " + told[3]);
                }
            });
        }
    }
}
