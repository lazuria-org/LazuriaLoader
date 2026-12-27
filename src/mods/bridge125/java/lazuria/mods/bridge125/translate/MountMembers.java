package lazuria.mods.bridge125.translate;

import java.util.Map;

/**
 * The redirects of the 1.2.5 members Dragon Mounts and Extra Bees reach on shared game classes: a vector's dot
 * product, the world's nearest entity of a type in a box, a particle's sprite, a stack's use action, a mob's armor
 * value and move speed, 1.2.5's model part tree, a mob's parts, death, attack and steps, a mob renderer's model
 * drawing, and a menu's retried click and its screen's click on a slot. Keys and helpers as in {@link Era125Members}.
 */
public final class MountMembers {
    private MountMembers() {
    }

    static void into(Map<String, String> redirects) {
        String[][] members = {{"bo.b(Lbo;)D", "Maths.dot"}, {"xd.a(Ljava/lang/Class;Lwu;Lnn;)Lnn;", "Skies.nearestEntity"},
            {"rt.s()I", "Views.sprite"}, {"aan.m()Laaq;", "Players.useAction"}, {"acq.au()I", "Mobs.armorProtection"},
            {"acq.bt F", "Mobs.moveSpeed"},
            // 1.2.5's model part tree: named boxes and their model's texture offsets, the box and child lists, the
            // part's name and texture size, which 1.2.5's translated Box reads (api/era/Pieces, EntityModels)
            {"ho.a(Ljava/lang/String;II)V", "EntityModels.setTextureOffset"},
            {"qp.a(Ljava/lang/String;FFFIII)Lqp;", "Pieces.addBox"}, {"qp.l Ljava/util/List;", "Pieces.boxes"},
            {"qp.m Ljava/util/List;", "Pieces.children"}, {"qp.n Ljava/lang/String;", "Pieces.name"},
            {"qp.a F", "Pieces.textureWidth"}, {"qp.b F", "Pieces.textureHeight"},
            // a mod mob's parts, death, attack and steps, and its renderer's model drawing (api/era/Mounts)
            {"nn.Z()[Lnn;", "Mounts.parts"}, {"nn.a(Lnn;)Z", "Mounts.same"}, {"acq.w_()V", "Mounts.death"},
            {"acq.c(Lnn;)Z", "Mounts.attack"}, {"nn.a(IIII)V", "Mounts.stepped"},
            {"fe.a(Lacq;FFFFFF)V", "Mounts.renderModel"},
            // a menu's retried shift-click and a menu screen's click on a slot (api/era/Menus)
            {"dd.b(IIZLyw;)V", "Menus.retrySlotClick"}, {"gb.a(Lyu;IIZ)V", "Menus.handleMouseClick"}};
        for (String[] member : members) {
            redirects.put(member[0], member[1]);
        }
    }
}
