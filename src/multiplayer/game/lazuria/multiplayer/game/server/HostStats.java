package lazuria.multiplayer.game.server;

/**
 * The host's load, logged every {@code host.stats-every} ticks (1200 by default, 0 for never): ticks
 * per second over the window, the processor time a tick took (a host keeps 20 ticks per second while it is below 50 ms),
 * heap in use after the window, packets and bytes sent to guests per
 * second, guests, entities and loaded chunks per world.
 */
public final class HostStats {
    private final Host host;
    private long windowStart = System.nanoTime();
    private long windowTicks;
    private long windowWork = work();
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

    void tick() {
        int every = host.settings.statsEvery;
        if (every <= 0 || ++windowTicks < every) {
            return;
        }
        long now = System.nanoTime();
        long work = work();
        double seconds = (now - windowStart) / 1e9;
        Runtime rt = Runtime.getRuntime();
        StringBuilder worlds = new StringBuilder();
        for (Realms.Realm r : host.realms.all()) {
            worlds.append(" dim").append(r.world.dimension.id).append(" entities=").append(r.world.entities.size())
                    .append(" chunks=").append(r.world.getChunkSource().getDebugInfo().replaceAll("[^0-9 ]", "").trim()
                    .split(" +")[0]);
        }
        host.log(String.format("stats tps=%.2f tick=%.1fms heap=%dMB packets/s=%.0f kB/s=%.1f guests=%d%s", windowTicks / seconds,
                (work - windowWork) / 1e6 / windowTicks,
                (rt.totalMemory() - rt.freeMemory()) >> 20, packets / seconds, bytes / seconds / 1024.0,
                host.playing().size(), worlds));
        windowStart = now;
        windowWork = work;
        windowTicks = 0;
        packets = 0;
        bytes = 0;
    }
}
