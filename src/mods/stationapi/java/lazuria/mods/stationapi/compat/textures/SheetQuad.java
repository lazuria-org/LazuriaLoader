package lazuria.mods.stationapi.compat.textures;

/** The vertices of a quad in the tessellator's buffer, from a sheet of 16 by 16 sprites to an atlas. */
public final class SheetQuad {
    /** The ints of one vertex, and where its coordinates are. */
    static final int VERTEX = 8;
    private static final int U = 3;
    private static final int V = 4;
    private static final int ROW = 16;
    private static final float SLACK = 0.01F;

    private SheetQuad() {
    }

    /** The index of the one sprite the vertices from {@code start} to {@code end} lie in, also below the sheet; else -1. */
    public static int index(int[] buffer, int start, int end) {
        float left = Float.MAX_VALUE;
        float top = Float.MAX_VALUE;
        float right = -Float.MAX_VALUE;
        float bottom = -Float.MAX_VALUE;
        for (int at = start; at < end; at += VERTEX) {
            float u = Float.intBitsToFloat(buffer[at + U]) * ROW;
            float v = Float.intBitsToFloat(buffer[at + V]) * ROW;
            left = Math.min(left, u);
            right = Math.max(right, u);
            top = Math.min(top, v);
            bottom = Math.max(bottom, v);
        }
        int column = (int) Math.floor((left + right) / 2);
        int row = (int) Math.floor((top + bottom) / 2);
        boolean one = column >= 0 && column < ROW && row >= 0 && left >= column - SLACK
                && right <= column + 1 + SLACK && top >= row - SLACK && bottom <= row + 1 + SLACK;
        return one ? row * ROW + column : -1;
    }

    /** Moves the coordinates from sprite {@code index} of a sheet to {@code corners}: least and most u, then v. */
    public static void move(int[] buffer, int start, int end, int index, float[] corners) {
        for (int at = start; at < end; at += VERTEX) {
            float u = Float.intBitsToFloat(buffer[at + U]) * ROW - index % ROW;
            float v = Float.intBitsToFloat(buffer[at + V]) * ROW - index / ROW;
            buffer[at + U] = Float.floatToRawIntBits(corners[0] + u * (corners[1] - corners[0]));
            buffer[at + V] = Float.floatToRawIntBits(corners[2] + v * (corners[3] - corners[2]));
        }
    }
}
