package lazuli.loader.adapter.bridge125.api.era;

/** 1.2.5's {@code MathHelper} members Beta's lacks: a value held within bounds and a fast floor. */
public final class Maths {
    private Maths() {
    }

    /** {@code clamp_float(value, least, most)}: the value, raised to the least or lowered to the most. */
    public static float clamp(float value, float least, float most) {
        return value < least ? least : value > most ? most : value;
    }

    /** {@code clamp_int(value, least, most)}. */
    public static int clamp(int value, int least, int most) {
        return value < least ? least : value > most ? most : value;
    }

    /**
     * 1.2.5's fast floor ({@code b(D)I}): it truncates after shifting the value by 1024, so it rounds down from -1024
     * up and toward zero below that.
     */
    public static int fastFloor(double value) {
        return (int) (value >= -1024.0 ? Math.floor(value) : Math.ceil(value));
    }

    /** 1.2.5's {@code Vec3D.dotProduct(other)}. */
    public static double dot(net.minecraft.util.math.Vec3d a, net.minecraft.util.math.Vec3d b) {
        return a.x * b.x + a.y * b.y + a.z * b.z;
    }
}
