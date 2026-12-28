package lazuria.multiplayer.rules;

import java.util.ArrayList;
import java.util.List;

/**
 * Where a guest may see a thing that is no creature (rule {@code players.use-entity}): the point of its box nearest the eye,
 * its corners and the middles of its faces, each a little inside it and within reach of the eye.
 */
public final class SightPoints {
    /** As far as the official server lets a player use an entity. */
    public static final double REACH = 6.0;
    private static final double INSIDE = 0.01;

    private SightPoints() {
    }

    /** {@code eye}: x, y, z; {@code box}: its least x, y, z, then its greatest. */
    public static List<double[]> of(double[] eye, double[] box) {
        double[][] at = new double[3][];
        double[] nearest = new double[3];
        for (int axis = 0; axis < 3; axis++) {
            double inside = Math.min(INSIDE, (box[axis + 3] - box[axis]) / 2.0);
            double least = box[axis] + inside;
            double most = box[axis + 3] - inside;
            at[axis] = new double[] {least, (least + most) / 2.0, most};
            nearest[axis] = Math.max(least, Math.min(most, eye[axis]));
        }
        List<double[]> out = new ArrayList<>();
        add(out, eye, nearest);
        for (int i = 0; i < 27; i++) {
            int[] which = {i % 3, i / 3 % 3, i / 9};
            int middles = (which[0] == 1 ? 1 : 0) + (which[1] == 1 ? 1 : 0) + (which[2] == 1 ? 1 : 0);
            if (middles == 0 || middles == 2) { // a corner, or the middle of a face
                add(out, eye, new double[] {at[0][which[0]], at[1][which[1]], at[2][which[2]]});
            }
        }
        return out;
    }

    private static void add(List<double[]> out, double[] eye, double[] point) {
        double far = 0.0;
        for (int axis = 0; axis < 3; axis++) {
            far += (point[axis] - eye[axis]) * (point[axis] - eye[axis]);
        }
        if (far < REACH * REACH) {
            out.add(point);
        }
    }
}
