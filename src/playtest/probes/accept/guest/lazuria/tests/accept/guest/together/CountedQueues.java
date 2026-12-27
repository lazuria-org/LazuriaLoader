package lazuria.tests.accept.guest.together;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import net.minecraft.network.Connection;

/**
 * One end of a game connection whose packets are counted: how many this side queued to send, and how many its reader
 * thread took off the wire. The two processes tell each other their counts, so one waits for exactly what the other
 * sent, whatever the machine's load, and handles it on its own game thread as the game does.
 */
final class CountedQueues {
    private final Connection connection;
    private final AtomicLong read = new AtomicLong();
    private final AtomicLong sent = new AtomicLong();
    private final List<Object> waiting;
    private final List<Object> queued;
    private final List<Object> later;

    /** Counts from now on: nothing may be on the wire as it starts. */
    CountedQueues(Connection connection) {
        this.connection = connection;
        List<Field> lists = new ArrayList<>(); // the game declares them in this order: read, to send, to send later
        for (Field field : Connection.class.getDeclaredFields()) {
            if (field.getType() == List.class) {
                field.setAccessible(true);
                lists.add(field);
            }
        }
        if (lists.size() != 3) {
            throw new IllegalStateException("a connection with " + lists.size() + " queues");
        }
        waiting = counted(lists.get(0), read);
        queued = counted(lists.get(1), sent);
        later = counted(lists.get(2), sent);
    }

    private List<Object> counted(Field field, AtomicLong count) {
        try {
            @SuppressWarnings("unchecked")
            List<Object> old = (List<Object>) field.get(connection);
            List<Object> list = Collections.synchronizedList(new Counting(count));
            list.addAll(old);
            count.set(0);
            field.set(connection, list);
            return list;
        } catch (IllegalAccessException error) {
            throw new IllegalStateException(error);
        }
    }

    /**
     * What this side queued so far, on its way: the game's writer thread sleeps 100 ms between writing its queues and
     * flushing them, so it is woken until they are empty and once more to flush.
     */
    long sent() {
        do {
            connection.interrupt();
            java.util.concurrent.locks.LockSupport.parkNanos(50_000L);
        } while (!queued.isEmpty() || !later.isEmpty());
        connection.interrupt();
        return sent.get();
    }

    /** Waits until this side read {@code count} packets; a peer that stopped sending is an error after 30 s. */
    void await(long count) {
        for (long end = System.nanoTime() + 30_000_000_000L; read.get() < count;) {
            if (System.nanoTime() > end) {
                throw new IllegalStateException("read " + read.get() + " packets of " + count + " in 30 s");
            }
            java.util.concurrent.locks.LockSupport.parkNanos(200_000L);
        }
    }

    boolean unhandled() {
        return !waiting.isEmpty();
    }

    private static final class Counting extends ArrayList<Object> {
        private static final long serialVersionUID = 1L;
        private final transient AtomicLong count;

        Counting(AtomicLong count) {
            this.count = count;
        }

        @Override
        public boolean add(Object packet) {
            boolean added = super.add(packet);
            count.incrementAndGet();
            return added;
        }
    }
}
