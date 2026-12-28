package lazuria.tests.accept.guest.together.evening;

import java.util.Arrays;
import net.minecraft.entity.Entity;

/**
 * Better Than Wolves' windmill on an axle high over the ground: it turns, a blade is dyed, and it turns as fast and with the
 * same blades for both players as on the host. A water wheel beside it turns in a channel, and stops as its water goes.
 */
final class MillLeg implements Leg {
    private static final int[] POST = {10, 110, -21};
    private static final int[] AXLE = {10, 110, -20};
    private static final double[] LOFT = {10.5, 108.0, -16.5};
    private static final String MILL = "FCEntityWindMill";
    private static final String WHEEL = "FCEntityWaterWheel";
    /** The wheel's axle, over a channel from west to east. */
    private static final int[] WHEEL_POST = {-4, 104, -21};
    private static final int[] WHEEL_AXLE = {-4, 104, -20};

    @Override
    public String name() {
        return "mill";
    }

    @Override
    public void build(Workshop w) {
        w.h.then(() -> { // hemp is a plant a player grows, and its fibres the millstone's
            w.book.raw(w.thing("item.fcHempFibers"), 2);
            w.book.raw(w.thing("item.fcGlue"), 2); // of its cauldron
            w.book.raw("246:1", 2); // half a plank, of its saw
            w.book.reckon();
        });
        w.make("item.fcWindMillItem", 1);
        w.make("item.fcWaterWheelItem", 1);
        w.make("tile.fcAxle", 2);
        w.h.then(() -> {
            for (int y = 100; y <= POST[1]; y++) {
                w.h.scene(POST[0], y, POST[2], 1, 0);
            }
            for (int at = 0; at < 9; at++) {
                w.h.scene((int) LOFT[0] - 1 + at % 3, (int) LOFT[1] - 1, -18 + at / 3, 1, 0);
            }
        });
        w.h.rest(5);
        up(w);
        w.set("tile.fcAxle", AXLE[0], AXLE[1], AXLE[2], POST, 3);
        w.h.then(() -> {
            if (w.hold(w.thing("item.fcWindMillItem"))) {
                w.h.use(Workshop.BUILDER, AXLE[0], AXLE[1], AXLE[2], 3);
            }
        });
        w.h.rest(60);
        same(w, MILL, "as it was set up");
        w.h.then(() -> {
            w.have("351:4", 1);
            w.hold("351:4");
        });
        w.h.rest(3);
        w.h.then(() -> w.h.act(Workshop.BUILDER, "interact " + mill(w, MILL).x + " " + mill(w, MILL).y + " " + mill(w, MILL).z));
        w.h.rest(60);
        w.h.then(() -> {
            int[] colours = (int[]) Mods.get(mill(w, MILL), "iBladeColors");
            if (Arrays.stream(colours).distinct().count() < 2) {
                w.h.fail("the dye coloured no blade: " + Arrays.toString(colours));
            }
        });
        same(w, MILL, "with a blade dyed");
        wheel(w);
    }

    @Override
    public void again(Workshop w) {
        up(w);
        w.h.rest(60);
        same(w, MILL, "as the host started again");
        w.stand(-3.5, -15.5);
        w.h.rest(60);
        same(w, WHEEL, "as the host started again");
        w.h.then(() -> w.h.scene(WHEEL_AXLE[0] - 3, WHEEL_AXLE[1] - 2, WHEEL_AXLE[2], 1, 0));
        w.h.rest(200);
        w.h.then(() -> {
            if (speed(look(w, WHEEL, 2)) != 0.0F) {
                w.h.fail("the wheel turns on without its water: " + look(w, WHEEL, 2));
            }
            for (int guest = 0; guest < 2; guest++) {
                if (speed(look(w, WHEEL, guest)) != 0.0F) {
                    w.h.fail("guest " + guest + " has the wheel turning on without its water: " + look(w, WHEEL, guest));
                }
            }
        });
    }

    private static float speed(String look) {
        return look.startsWith("none") ? 1.0F : Float.parseFloat(look.split(" ")[0]);
    }

    private static void wheel(Workshop w) {
        int x = WHEEL_AXLE[0];
        int y = WHEEL_AXLE[1];
        int z = WHEEL_AXLE[2];
        w.h.then(() -> {
            for (int up = 100; up <= y; up++) {
                w.h.scene(WHEEL_POST[0], up, WHEEL_POST[2], 1, 0);
            }
            for (int along = x - 4; along <= x + 6; along++) { // its bed, its sides, and the spring at the west end
                w.h.scene(along, y - 3, z, 1, 0);
                w.h.scene(along, y - 2, z - 1, 1, 0);
                w.h.scene(along, y - 2, z + 1, 1, 0);
            }
            w.h.scene(x - 4, y - 2, z, 1, 0);
            w.h.scene(x - 3, y - 2, z, 8, 0);
        });
        w.h.rest(100);
        w.stand(-3.5, -15.5);
        w.set("tile.fcAxle", x, y, z, WHEEL_POST, 3);
        w.h.then(() -> {
            if (w.hold(w.thing("item.fcWaterWheelItem"))) {
                w.h.use(Workshop.BUILDER, x, y, z, 3);
            }
        });
        w.h.rest(60);
        same(w, WHEEL, "as it was set up");
    }

    private static void up(Workshop w) {
        w.h.then(() -> {
            w.h.stand(Workshop.BUILDER, LOFT[0], LOFT[1], LOFT[2]);
            w.h.stand(Workshop.OTHER, LOFT[0] + 1.0, LOFT[1], LOFT[2]);
        });
        w.h.rest(10);
    }

    /** Its speed and blades on each side, and that it turned meanwhile. */
    private static void same(Workshop w, String type, String when) {
        String[] before = new String[3];
        w.h.then(() -> {
            for (int side = 0; side < 3 && mill(w, type) != null; side++) {
                before[side] = turned(w, type, side);
            }
        });
        w.h.rest(20);
        w.h.then(() -> {
            if (mill(w, type) == null) {
                w.h.fail("no " + type + " stands " + when);
                return;
            }
            String host = look(w, type, 2);
            for (int side = 0; side < 3; side++) {
                String is = look(w, type, side);
                String now = turned(w, type, side);
                if (!is.equals(host) || now.equals(before[side])) {
                    w.h.fail((side == 2 ? "the host" : "guest " + side) + " has the " + type + " " + when + " with " + is + ", turned from "
                            + before[side] + " to " + now + ", the host " + host + " at " + turned(w, type, 2));
                } else {
                    w.h.ok("mill: " + (side == 2 ? "the host" : "guest " + side) + " has " + type + " " + when + " with " + is + " turned to " + now);
                }
            }
        });
    }

    private static String look(Workshop w, String type, int side) {
        return type.equals(MILL) ? field(w, type, side, "fWindMillCurrentRotationSpeed") + " " + field(w, type, side, "iBladeColors")
                : field(w, type, side, "fWaterWheelCurrentRotationSpeed");
    }

    private static String turned(Workshop w, String type, int side) {
        return field(w, type, side, "fRotation");
    }

    private static String field(Workshop w, String type, int side, String name) {
        if (side == 2) {
            Object value = Mods.get(mill(w, type), name);
            if (value instanceof int[]) {
                StringBuilder all = new StringBuilder();
                for (int each : (int[]) value) {
                    all.append(each).append(',');
                }
                return all.toString();
            }
            return String.valueOf(value);
        }
        for (String line : w.h.act(side, "creature " + mill(w, type).networkId).split("\n")) {
            if (line.startsWith(name + "=")) {
                return line.substring(name.length() + 1);
            }
        }
        return "none";
    }

    private static Entity mill(Workshop w, String type) {
        for (Object each : w.h.world().entities) {
            if (each.getClass().getName().equals(type) && !((Entity) each).removed) {
                return (Entity) each;
            }
        }
        return null;
    }
}
