package lazuria.mods.bridge125.translate;

import java.util.Map;

/**
 * The redirects of 1.2.5's mob AI members on its living entity ({@code EntityLiving}, {@code acq}), which Beta's
 * mob lacks: the goal selectors, the path navigation and the controls (made per mob from the classes translated out of
 * the player's 1.2.5 JAR), whether the AI is enabled and its tick, the attack and revenge targets, the head's yaw, the
 * AI speed, the experience dropped and the village house. Each goes to {@code api/era/MobAi} or {@code MobTargets}
 * (keys and helpers as in {@link Era125Members}).
 */
public final class MobAiMembers {
    private MobAiMembers() {
    }

    static void into(Map<String, String> redirects) {
        String[][] members = {{"bT Lnb;", "MobAi.goals"}, {"bU Lnb;", "MobAi.targetGoals"},
            {"aM()Lrh;", "MobAi.navigation"}, {"ar Lrh;", "MobAi.navigation"}, {"aJ()Lvz;", "MobAi.look"},
            {"an Lvz;", "MobAi.look"}, {"aK()Lj;", "MobAi.movement"}, {"ao Lj;", "MobAi.movement"},
            {"aL()Laej;", "MobAi.jump"}, {"ap Laej;", "MobAi.jump"}, {"aN()Labk;", "MobAi.visibility"},
            {"at Labk;", "MobAi.visibility"}, {"aq Lvh;", "MobAi.body"}, {"b_()Z", "MobAi.aiEnabled"}, {"s_()V", "MobAi.serverTickAi"},
            {"g()V", "MobAi.mobAiTick"},
            {"aT()Lacq;", "MobTargets.getAttackTarget"}, {"c(Lacq;)V", "MobTargets.setAttackTarget"},
            {"as Lacq;", "MobTargets.attackTarget"}, {"aP()Lacq;", "MobTargets.getAttacker"},
            {"a(Lacq;)V", "MobTargets.setAttacker"}, {"b Lacq;", "MobTargets.attacker"},
            {"aQ()Lacq;", "MobTargets.getLastAttackedMob"}, {"l(Lnn;)V", "MobTargets.setLastAttackedMob"},
            {"bf F", "MobTargets.headYaw"}, {"bg F", "MobTargets.lastHeadYaw"}, {"aS()F", "MobTargets.getSpeed"},
            {"g(F)V", "MobTargets.setSpeed"}, {"h(F)V", "MobTargets.setForwardSpeed"},
            {"i(Z)V", "MobTargets.setJumping"}, {"aO()Ljava/util/Random;", "MobTargets.getRandom"},
            {"bI I", "MobTargets.xpDrop"}, {"bQ I", "MobTargets.stuckArrows"}, {"aU()Z", "MobTargets.canReachHouse"},
            {"f(III)Z", "MobTargets.canReachHouse"}, {"aY()Z", "MobTargets.hasHouse"},
            {"aW()F", "MobTargets.getMaxHouseDistance"}, {"b(IIII)V", "MobTargets.setVillagerHousePos"},
            {"aX()V", "MobTargets.removeHouse"}, {"v()V", "MobTargets.eatGrass"}, {"aR()I", "MobTargets.age"},
            {"a(Ljava/lang/Class;)Z", "MobTargets.canAttackClass"}};
        for (String[] member : members) {
            redirects.put("acq." + member[0], member[1]);
        }
        // the navigation's path asks, with flags Beta's path finder lacks
        redirects.put("xd.a(Lnn;Lnn;FZZZZ)Lvu;", "Skies.pathTo");
        redirects.put("xd.a(Lnn;IIIFZZZZ)Lvu;", "Skies.pathToPlace");
        // the members of 1.2.5's path that Beta's lacks (api/era/Paths)
        String[][] path = {{"a(I)Le;", "Paths.node"}, {"c()Le;", "Paths.last"}, {"d()I", "Paths.length"},
            {"b(I)V", "Paths.length"}, {"e()I", "Paths.index"}, {"c(I)V", "Paths.index"},
            {"a(Lnn;)Lbo;", "Paths.position"}, {"a(Lnn;I)Lbo;", "Paths.position"}, {"a(Lvu;)Z", "Paths.same"},
            {"a(Lbo;)Z", "Paths.endsAt"}};
        redirects.put("pb.b(Lali;III)Z", "Paths.walkThrough");
        for (String[] member : path) {
            redirects.put("vu." + member[0], member[1]);
        }
    }
}
