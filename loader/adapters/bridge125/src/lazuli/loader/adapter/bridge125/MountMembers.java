package lazuli.loader.adapter.bridge125;

import java.util.Map;

/**
 * The redirects of the 1.2.5 members Dragon Mounts and Extra Bees reach on shared game classes: a vector's dot
 * product, the world's nearest entity of a type in a box, a particle's sprite, a stack's use action, a mob's armor
 * value and move speed. Keys and helpers as in {@link Era125Members}.
 */
final class MountMembers {
    private MountMembers() {
    }

    static void into(Map<String, String> redirects) {
        String[][] members = {{"bo.b(Lbo;)D", "Maths.dot"}, {"xd.a(Ljava/lang/Class;Lwu;Lnn;)Lnn;", "Skies.nearestEntity"},
            {"rt.s()I", "Views.sprite"}, {"aan.m()Laaq;", "Players.useAction"}, {"acq.au()I", "Mobs.armorProtection"},
            {"acq.bt F", "Mobs.moveSpeed"}};
        for (String[] member : members) {
            redirects.put(member[0], member[1]);
        }
    }
}
