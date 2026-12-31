package lazuria.multiplayer.game.server;

/**
 * The host's load, logged every {@code host.stats-every} ticks (1200 by default, 0 for never): ticks
 * per second over the window, the processor time a tick took (a host keeps 20 ticks per second while it is below 50 ms)
 * and the longest one's, which guests feel as a stop, heap in use after the window, packets and bytes sent to guests per
 * second, guests, entities and loaded chunks per world.
 */
public final class HostStats {
    private final Host host;
    private long windowStart = System.nanoTime();
    private long windowTicks;
    private long windowWork = work();
    private long lastWork = windowWork;
    private long longest;
    private boolean started;
    private final long[] samples = new long[4096];
    private int sampleCount;
    long packets;
    long bytes;

    HostStats(Host host) {
        this.host = host;
    }

    public void sent(net.minecraft.network.packet.Packet packet) {
        packets++;
        bytes += packet.getSize() + 1;
    }

    /** The processor time this thread, the one that ticks, has used, in nanoseconds; 0 where Java does not count it. */
    private static long work() {
        java.lang.management.ThreadMXBean threads = java.lang.management.ManagementFactory.getThreadMXBean();
        return threads.isCurrentThreadCpuTimeSupported() ? threads.getCurrentThreadCpuTime() : 0;
    }

    /** Work on this thread that is not the host's: a play's own, which a test does between two ticks. */
    void notCounting(Runnable other) {
        long before = work();
        other.run();
        long took = work() - before;
        windowWork += took;
        lastWork += took;
    }

    void tick() {
        int every = host.settings.statsEvery;
        if (every <= 0) {
            return;
        }
        long work = work();
        longest = started ? Math.max(longest, work - lastWork) : 0; // the first has the making of the world in it
        if (started) samples[sampleCount++ % samples.length] = Math.max(0, work - lastWork);
        started = true;
        lastWork = work;
        if (++windowTicks < every) {
            return;
        }
        long now = System.nanoTime();
        double seconds = (now - windowStart) / 1e9;
        Runtime rt = Runtime.getRuntime();
        StringBuilder worlds = new StringBuilder();
        for (Realms.Realm r : host.realms.all()) {
            worlds.append(" dim").append(r.world.dimension.id).append(" entities=").append(r.world.entities.size())
                    .append(" chunks=").append(r.world.getChunkSource().getDebugInfo().replaceAll("[^0-9 ]", "").trim()
                    .split(" +")[0]);
        }
        long[] sorted = java.util.Arrays.copyOf(samples, Math.min(sampleCount, samples.length));
        java.util.Arrays.sort(sorted);
        sampleCount = 0;
        host.log(String.format(java.util.Locale.ROOT, "stats tps=%.2f tick=%.1fms heap=%dMB packets/s=%.0f kB/s=%.1f"
                + " guests=%d%s longest=%.0fms cpu-p95=%.2fms cpu-p99=%.2fms", windowTicks / seconds,
                (work - windowWork) / 1e6 / windowTicks,
                (rt.totalMemory() - rt.freeMemory()) >> 20, packets / seconds, bytes / seconds / 1024.0,
                host.playing().size(), worlds, longest / 1e6, percentile(sorted, 95), percentile(sorted, 99)));
        windowStart = now;
        windowWork = work;
        windowTicks = 0;
        longest = 0;
        packets = 0;
        bytes = 0;
    }

    private static double percentile(long[] sorted, int pct) {
        return sorted.length == 0 ? 0 : sorted[(sorted.length * pct - 1) / 100] / 1e6;
    }
}
