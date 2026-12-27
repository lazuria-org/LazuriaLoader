package lazuli.loader.tool.worldkit.game;

import java.util.ArrayList;
import java.util.List;

/**
 * Packs lots into rows beside streets. A district spans {@code [xa, xb]} across and starts
 * {@code start} blocks from the hub in direction {@code dir} (+1 south, -1 north). Each row is a
 * three-wide street along x, then its lots, front rows facing the street. Streets reach the central
 * avenue (x = centre), so a bot walks hub, avenue, street, post in straight lines.
 */
final class Plan {
    static final int GAP = 3;
    final List<int[]> streets = new ArrayList<>();
    private final int cx;
    private final int xa;
    private final int xb;
    private final int dir;
    private final int floor;
    private final int avenue;
    private int s;
    private int x;
    private int rowDepth;

    /** {@code xa}, {@code xb}, {@code start}: relative to the centre {@code (cx, cz)}. */
    Plan(int cx, int cz, int floor, int xa, int xb, int start, int dir, int avenue) {
        this.cx = cx;
        this.xa = cx + xa;
        this.xb = cx + xb;
        this.dir = dir;
        this.floor = floor;
        this.avenue = avenue;
        this.s = cz + dir * start;
        newRow();
    }

    private void newRow() {
        x = xa + 1;
        rowDepth = 0;
        streets.add(new int[] {Math.min(xa, cx), Math.max(xb, cx), s, s + 2 * dir});
    }

    /** Places a lot, opening a new row when the current one is full. */
    void place(Lot lot) {
        if (x + lot.width >= xb || crossesAvenue(x, lot.width)) {
            if (crossesAvenue(x, lot.width) && cx + avenue + 2 + lot.width < xb && x < cx + avenue + 2) {
                x = cx + avenue + 2;
            } else {
                s += dir * (3 + rowDepth + 2);
                newRow();
                if (crossesAvenue(x, lot.width)) {
                    x = cx + avenue + 2;
                }
            }
        }
        lot.x0 = x;
        lot.dir = dir;
        lot.floor = floor;
        lot.streetZ = s + dir;
        lot.zFront = s + 3 * dir;
        x += lot.width + GAP;
        rowDepth = Math.max(rowDepth, lot.depth);
    }

    /** Where the next lot would go, for {@link #rewind}. */
    int[] mark() {
        return new int[] {x, s, rowDepth, streets.size()};
    }

    /** Takes back every lot placed since {@code mark}, and any street opened for them. */
    void rewind(int[] mark) {
        x = mark[0];
        s = mark[1];
        rowDepth = mark[2];
        while (streets.size() > mark[3]) {
            streets.remove(streets.size() - 1);
        }
    }

    /** A lot whose depth was only known after it was built widens its row. */
    void grow(Lot lot) {
        rowDepth = Math.max(rowDepth, lot.depth);
    }

    private boolean crossesAvenue(int from, int width) {
        return from - 1 <= cx + avenue && from + width >= cx - avenue;
    }

    /** How far the district reaches from the centre, past its last row. */
    int reach(int cz) {
        return Math.abs(s + dir * (3 + rowDepth + 1) - cz);
    }
}
