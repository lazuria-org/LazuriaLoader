package lazuria.multiplayer.rules;

import java.util.function.BiConsumer;
import java.util.function.Predicate;
import java.util.function.Supplier;

/** A mod's update can cost a deflate per watcher. Build it on the first hit and keep it only for this send. */
public final class WatchedPackets {
    private WatchedPackets() {
    }

    public static <G, P> void send(Iterable<G> guests, Predicate<G> watches, boolean share, Supplier<P> make,
            BiConsumer<G, P> send) {
        P packet = null;
        for (G guest : guests) {
            if (watches.test(guest)) {
                if (!share || packet == null) {
                    packet = make.get();
                }
                send.accept(guest, packet);
            }
        }
    }
}
