package lazuria.tests.accept.guest.together.evening;

import net.minecraft.entity.Entity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.item.ItemStack;

/**
 * Mo'Creatures and More Creeps: a horse tamed with an apple, named in the screen that opens, saddled and ridden across its
 * pen; then a wild wolf and a mummy, which hurt the one player, are killed by it, and leave what the other picks up.
 */
final class CreaturesLeg implements Leg {
    private static final int Y = Workshop.Y;
    /** The pen's walls, from and to. */
    private static final int[] PEN = {-12, 26, 12, 46};
    private static final double[] MIDDLE = {0.5, 34.5};
    private static final String HORSE = "EntityHorse";
    private static final String NAME = "polly";
    private static final int FORWARD = 17;
    /** The wild ones leave a player alone by day. */
    private static final long NIGHT = 18000L;

    @Override
    public String name() {
        return "creatures";
    }

    @Override
    public void build(Workshop w) {
        w.make("item.HorseSaddle", 1);
        w.make("item.swordIron", 1);
        w.h.then(() -> { // the pen and the horse are the world's own
            for (int x = PEN[0]; x <= PEN[2]; x++) {
                for (int z = PEN[1]; z <= PEN[3]; z++) {
                    boolean wall = x == PEN[0] || x == PEN[2] || z == PEN[1] || z == PEN[3];
                    w.h.scene(x, Y - 1, z, 1, 0);
                    for (int y = Y; wall && y < Y + 3; y++) {
                        w.h.scene(x, y, z, 1, 0);
                    }
                }
            }
        });
        w.stand(MIDDLE[0] + 2.0, MIDDLE[1]);
        w.h.rest(20);
        w.h.then(() -> {
            Entity horse = spawn(w, HORSE);
            Mods.call(horse, "setType", 1);
            Mods.set(horse, "adult", true);
            net.minecraft.nbt.NbtCompound saved = new net.minecraft.nbt.NbtCompound(); // its speed comes with its save alone
            horse.writeNbtWithoutId(saved);
            horse.readNbt(saved);
            w.have("260:0", 1);
            w.hold("260:0");
        });
        w.h.rest(10);
        touch(w);
        w.h.then(() -> {
            String screen = w.h.act(Workshop.BUILDER, "why");
            if (!Boolean.TRUE.equals(Mods.get(horse(w), "tamed")) || !screen.contains("MoCGUI")) {
                w.h.fail("an apple left the horse tamed " + Mods.get(horse(w), "tamed") + " and the screen " + screen);
            }
            for (char c : NAME.toCharArray()) {
                w.h.act(Workshop.BUILDER, "type 0 " + (int) c);
            }
            w.h.act(Workshop.BUILDER, "button 0");
        });
        w.h.rest(5);
        w.h.then(() -> {
            w.h.act(Workshop.BUILDER, "close");
            w.hold(w.thing("item.HorseSaddle"));
        });
        w.h.rest(3);
        touch(w);
        w.h.then(() -> named(w, NAME));
        ride(w);
        rename(w, Workshop.OTHER, "molly");
        for (int i = 0; i < 3; i++) {
            wild(w, "EntityWWolf");
            wild(w, "CREEPSEntityMummy");
        }
    }

    @Override
    public void again(Workshop w) {
        w.stand(MIDDLE[0] + 2.0, MIDDLE[1]);
        w.h.rest(20);
        w.h.then(() -> named(w, "molly"));
        ride(w);
        rename(w, Workshop.BUILDER, "dolly");
    }

    private static void named(Workshop w, String name) {
        Entity horse = horse(w);
        String is = horse == null ? "no horse" : Mods.get(horse, "name") + ", tamed " + Mods.get(horse, "tamed") + ", saddled "
                + Mods.get(horse, "rideable");
        if (is.equals(name + ", tamed true, saddled true")) {
            w.h.ok("creatures: the horse is " + is);
        } else {
            w.h.fail("the horse is " + is);
        }
    }

    /** That player names the tamed horse anew, with a book in its hand. */
    private static void rename(Workshop w, int guest, String name) {
        w.h.then(() -> {
            Entity horse = horse(w);
            w.h.stand(guest, beside(horse), Y, horse.z);
            w.h.give(guest, 0, new int[] {340, 0, 1});
            w.h.act(guest, "close");
            w.h.act(guest, "select 0");
        });
        w.h.rest(5);
        w.h.then(() -> {
            Entity horse = horse(w);
            w.h.act(guest, "interact " + horse.x + " " + horse.y + " " + horse.z);
        });
        w.h.rest(5);
        w.h.then(() -> {
            String shown = w.h.act(guest, "why");
            if (!shown.contains("MoCGUI")) {
                w.h.fail("a book on the tamed horse opens guest " + guest + " " + shown);
                return;
            }
            for (int i = 0; i < 6; i++) {
                w.h.act(guest, "type 14 8"); // the letters there are go first
            }
            for (char c : name.toCharArray()) {
                w.h.act(guest, "type 0 " + (int) c);
            }
            w.h.act(guest, "button 0");
        });
        w.h.rest(5);
        w.h.then(() -> {
            w.h.act(guest, "close");
            named(w, name);
        });
    }

    /** The builder mounts, rides on with the forward key held, and gets down. */
    private static void ride(Workshop w) {
        double[] from = new double[2];
        w.h.then(() -> {
            w.emptyHand(Workshop.BUILDER);
        });
        w.h.rest(3);
        touch(w);
        w.h.then(() -> {
            Entity horse = horse(w);
            from[0] = horse.x;
            from[1] = horse.z;
            if (w.h.player(Workshop.BUILDER).vehicle != horse) {
                w.h.fail("the builder is not on the horse but on " + w.h.player(Workshop.BUILDER).vehicle);
            }
            w.h.act(Workshop.BUILDER, "key " + FORWARD + " true");
        });
        w.h.rest(20);
        w.h.rest(40);
        w.h.then(() -> {
            w.h.act(Workshop.BUILDER, "key " + FORWARD + " false");
            Entity horse = horse(w);
            double far = Math.hypot(horse.x - from[0], horse.z - from[1]);
            if (far > 1.5) {
                w.h.ok("creatures: the horse went " + far + " blocks to " + horse.x + " " + horse.z);
            } else {
                w.h.fail("the horse went " + far + " blocks in 60 ticks");
            }
        });
        w.h.rest(40);
        w.h.then(() -> {
            Entity horse = horse(w);
            String[] own = w.h.act(Workshop.BUILDER, "where").split("[, ]");
            double off = Math.hypot(horse.x - Double.parseDouble(own[0]), horse.z - Double.parseDouble(own[2]));
            if (off > 1.5) {
                w.h.fail("standing again the horse is " + off + " blocks from where its rider's client has it, " + own[0] + " " + own[2]);
            }
            String at = HORSE + "@" + (int) Math.floor(horse.x) + "," + (int) Math.floor(horse.z);
            String seen = w.h.act(Workshop.OTHER, "entities");
            if (!seen.contains(at)) {
                w.h.fail("the other player sees no " + at + " but " + seen);
            }
        });
        touch(w);
        w.h.then(() -> {
            if (w.h.player(Workshop.BUILDER).vehicle != null) {
                w.h.fail("the builder does not get down from the horse");
            }
        });
    }

    /** A host with spawn-monsters off is peaceful, where Beta removes every monster at once: for a while it is as with it on. */
    private static void easy(boolean on) {
        Mods.set(lazuria.multiplayer.game.server.Host.running.settings, "spawnMonsters", on);
    }

    private static void wild(Workshop w, String type) {
        int[] hurt = {0};
        Entity[] beast = new Entity[1];
        w.h.then(() -> {
            easy(true);
            w.h.world().setTime(NIGHT);
            w.h.stand(Workshop.BUILDER, MIDDLE[0] + 1.0, Y, MIDDLE[1]);
            w.h.stand(Workshop.OTHER, MIDDLE[0] + 5.0, Y, MIDDLE[1] - 4.0);
            w.hold(w.thing("item.swordIron"));
            beast[0] = spawn(w, type);
            hurt[0] = w.h.player(Workshop.BUILDER).health;
        });
        w.h.until(400, () -> w.h.player(Workshop.BUILDER).health < hurt[0], () -> w.h.note("the " + type
                + " never hurt the builder beside it"));
        int[] beat = {0};
        w.h.until(300, () -> {
            if (beat[0]++ % 12 == 0 && !beast[0].removed) {
                w.h.act(Workshop.BUILDER, "attack " + beast[0].x + " " + (beast[0].y + 0.5) + " " + beast[0].z);
            }
            return ((MobEntity) beast[0]).health <= 0;
        }, () -> w.h.fail("the " + type + " lives with " + ((MobEntity) beast[0]).health + " after 25 blows"));
        w.h.rest(25);
        w.h.then(() -> {
            if (((MobEntity) beast[0]).health > 0) {
                return;
            }
            w.h.ok("creatures: the " + type + " took " + (hurt[0] - w.h.player(Workshop.BUILDER).health) + " of the builder's health and is dead");
            w.h.stand(Workshop.OTHER, beast[0].x, Y, beast[0].z);
            easy(false);
        });
        w.h.rest(30);
        w.h.then(() -> {
            StringBuilder has = new StringBuilder();
            for (ItemStack stack : w.h.player(Workshop.OTHER).inventory.items) {
                has.append(stack == null ? "" : " " + Workshop.key(stack) + "*" + stack.size);
            }
            w.h.note("after the " + type + " the other has" + has);
            String other = w.h.seesOther(Workshop.OTHER);
            if (other != null) {
                w.h.fail("the other sees otherwise, having picked up: " + other);
            }
        });
    }

    /** The builder's right click on the horse. */
    private static void touch(Workshop w) {
        w.h.then(() -> {
            Entity horse = horse(w);
            if (horse == null) {
                w.h.fail("there is no horse");
                return;
            }
            if (w.h.player(Workshop.BUILDER).vehicle == null) {
                w.h.stand(Workshop.BUILDER, beside(horse), Y, horse.z);
            }
        });
        w.h.rest(4);
        w.h.then(() -> {
            Entity horse = horse(w);
            String did = horse == null ? "none" : w.h.act(Workshop.BUILDER, "interact " + horse.x + " " + horse.y + " " + horse.z);
            if (!did.equals("true")) {
                w.h.note("a click on the horse: " + did);
            }
        });
        w.h.rest(5);
    }

    private static Entity spawn(Workshop w, String type) {
        try {
            Entity made = (Entity) Mods.type(type).getConstructor(net.minecraft.world.World.class).newInstance(w.h.world());
            made.setPosition(MIDDLE[0], Y + 1.0, MIDDLE[1]);
            w.h.world().addEntity(made);
            return made;
        } catch (ReflectiveOperationException none) {
            throw new IllegalStateException(none);
        }
    }

    /** On its side towards the pen's middle: a horse at the wall leaves no room on the other. */
    private static double beside(Entity horse) {
        return horse.x + (horse.x > MIDDLE[0] + 1.0 ? -1.5 : 1.5);
    }

    /** The one in the pen: the world has horses of its own. */
    private static Entity horse(Workshop w) {
        for (Object each : w.h.world().entities) {
            Entity one = (Entity) each;
            if (each.getClass().getName().equals(HORSE) && !one.removed && one.x > PEN[0] && one.x < PEN[2] + 1 && one.z > PEN[1]
                    && one.z < PEN[3] + 1 && one.y > Y - 2) {
                return one;
            }
        }
        return null;
    }
}
