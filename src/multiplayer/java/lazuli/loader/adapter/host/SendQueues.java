package lazuli.loader.adapter.host;

/**
 * One guest connection's two send queues as the official server's ticks see them (rule
 * {@code chunks.pacing}): its writer, woken in each tick, runs once the tick is over and sends one
 * packet of each queue per call until neither sends, and the delayed queue (chunk data, block
 * changes, signs, maps) waits for the writer's warm-up of 50 calls, less the one its thread runs when
 * it starts. The host's own writer thread drains its queues whenever it gets the processor, so the
 * real queue a move would count changes with the machine's load; the pacing counts this one.
 */
public final class SendQueues {
    /** The delayed queue's warm-up left after the writer thread's first loop. */
    public static final int WARM_UP = 49;
    private int data;
    private int delayed;
    private int warmUp = WARM_UP;

    /** An official packet went into the connection's {@code delayed} queue, else its data queue. */
    public void queued(boolean delayed) {
        if (delayed) {
            this.delayed++;
        } else {
            data++;
        }
    }

    /** The official packets waiting in the delayed queue. */
    public int delayed() {
        return delayed;
    }

    /** The end of the host's tick: the woken writer's loop, one packet of each queue per call. */
    public void drain() {
        for (boolean sent = true; sent;) {
            sent = false;
            if (data > 0) {
                data--;
                sent = true;
            }
            if (warmUp-- <= 0 && delayed > 0) {
                delayed--;
                warmUp = 0;
                sent = true;
            }
        }
    }
}
