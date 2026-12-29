package lazuria.mods.bridge125;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import java.util.function.Consumer;
import lazuria.api.AdapterContext;
import lazuria.api.Severity;
import lazuria.mods.bridge125.translate.GameCall;

/**
 * Which of a guest's messages a host hands to the mods' own readers (rule {@code payloads.guest-asks}). A 1.2.5 mod has a
 * build for a client and one for a server, and a host runs the client's: its reader takes every message for one of its
 * server's, and does what it says. Forestry's lays the stack it names into the chest it names. No guest is anybody's
 * server, so what one sends reaches no such reader. What a guest may ask, the mod's patch reads ({@code mods/patches},
 * {@code GuestMessages}); the bridge's own channels say on their own what they take from a guest; and the owner of a host
 * may open a channel for a mod whose one build answers both ({@code host.guest_channels}).
 */
final class GuestWords {
    /** The bridge's own channels begin so. */
    private static final String OWN = "Lazuria125";
    /** The one of them that carries what mods' own packets say, and so is theirs. */
    private static final String PACKETS = "Lazuria125Packet";
    /** So many channels are named in the log: a guest makes up as many names as it likes. */
    private static final int NAMED = 32;
    private final Set<String> open;
    private final Set<String> named = new HashSet<>();
    private final Consumer<String> log;

    /** {@code open}: the channels the owner opened, with commas between them. */
    GuestWords(String open, Consumer<String> log) {
        this.open = new HashSet<>(Arrays.asList(open.trim().split("\\s*,\\s*")));
        this.log = log;
    }

    /** Hands each payload to the bridge's channels, a guest's only when it goes on. */
    static void listen(AdapterContext context, GameCall channels) {
        GuestWords words = new GuestWords(context.environment().property("host.guest-channels", ""),
                line -> context.diagnostics().log(Severity.INFO, line));
        context.events().on("hosting.payload", 0, e -> {
            // with a result, a mod's patch did what its guest's message asks (mods/patches)
            if (e.result() == null && (e.arg(1) == null || words.goesOn((String) e.arg(2)))) {
                channels.call("received", e.arg(0), e.arg(1), e.arg(2), e.arg(3));
            }
        });
    }

    /** Whether a guest's message on the channel goes on to its reader. */
    boolean goesOn(String channel) {
        if (channel.startsWith(OWN) && !channel.equals(PACKETS) || open.contains(channel)) {
            return true;
        }
        if (named.size() < NAMED && named.add(channel)) {
            log.accept("what guests send on channel " + channel.replaceAll("[^ -~]", "?") + " is left: the mod's client "
                    + "build reads it as its server's word (host.guest_channels opens a channel)");
        }
        return false;
    }
}
