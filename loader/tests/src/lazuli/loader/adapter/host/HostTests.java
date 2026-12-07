package lazuli.loader.adapter.host;

import java.util.HashSet;
import java.util.Set;

/** The host's chunk pacing, without a game. */
public final class HostTests {
    private HostTests() {
    }

    /** A connection whose send queue holds the given announcements and whose chunk queue holds {@code waiting} packets. */
    private static final class FakeLink implements ChunkPacing.Link {
        final Set<Long> queued = new HashSet<>();
        int waiting;

        @Override
        public boolean announced(long key) {
            return !queued.contains(key);
        }

        @Override
        public int waiting() {
            return waiting;
        }
    }

    public static void testChunkDataFollowsItsAnnouncementOnALaterTick() {
        ChunkPacing pacing = new ChunkPacing(2);
        FakeLink link = new FakeLink();
        ChunkPacing.Plan first = pacing.tick(10, -4, 6, link);
        check(first.announce.size() == 25, "the whole 5x5 square is announced at once: " + first.announce.size());
        check(first.announce.get(0) == ChunkPacing.key(10, -4), "the guest's own chunk first");
        check(first.data.isEmpty(), "no data in the tick its chunk is announced");
        check(pacing.has(ChunkPacing.key(11, -3)) && !pacing.filled(ChunkPacing.key(11, -3)), "announced, not filled");
        ChunkPacing.Plan second = pacing.tick(10, -4, 6, link);
        check(second.announce.isEmpty(), "nothing announced twice");
        check(second.data.size() == ChunkPacing.MAX_IN_FLIGHT, "data waits for the chunk queue: " + second.data.size());
        check(second.data.get(0) == ChunkPacing.key(10, -4), "the guest's own chunk's data first");
        check(pacing.filled(ChunkPacing.key(10, -4)), "own chunk filled");
    }

    public static void testChunkDataWaitsForItsAnnouncementToLeaveTheSendQueue() {
        ChunkPacing pacing = new ChunkPacing(1);
        FakeLink link = new FakeLink();
        pacing.tick(0, 0, 9, link);
        link.queued.add(ChunkPacing.key(0, 0));
        ChunkPacing.Plan plan = pacing.tick(0, 0, 9, link);
        check(!plan.data.contains(ChunkPacing.key(0, 0)), "data sent while its announcement still waits");
        link.queued.clear();
        plan = pacing.tick(0, 0, 9, link);
        check(plan.data.contains(ChunkPacing.key(0, 0)), "data once the announcement left");
    }

    public static void testChunkDataKeepsFewerThanFourPacketsWaiting() {
        ChunkPacing pacing = new ChunkPacing(3);
        FakeLink link = new FakeLink();
        pacing.tick(0, 0, 49, link);
        link.waiting = 3;
        check(pacing.tick(0, 0, 49, link).data.size() == 1, "one more chunk while three wait");
        link.waiting = ChunkPacing.MAX_IN_FLIGHT;
        check(pacing.tick(0, 0, 49, link).data.isEmpty(), "no chunk while four wait");
    }

    public static void testAChunkThatLeftTheSquareIsUnloadedAndNotSent() {
        ChunkPacing pacing = new ChunkPacing(1);
        FakeLink link = new FakeLink();
        link.waiting = ChunkPacing.MAX_IN_FLIGHT;
        pacing.tick(0, 0, 9, link);
        ChunkPacing.Plan moved = pacing.tick(5, 0, 9, link);
        check(moved.unload.size() == 9 && moved.announce.size() == 9, "the old square unloads, the new one is announced");
        link.waiting = 0;
        ChunkPacing.Plan later = pacing.tick(5, 0, 9, link);
        for (long k : later.data) {
            check(ChunkPacing.x(k) >= 4, "data for a chunk that left: " + ChunkPacing.x(k));
        }
        ChunkPacing.Plan back = pacing.tick(0, 0, 9, link);
        check(back.announce.contains(ChunkPacing.key(0, 0)), "a chunk that comes back is announced again");
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
