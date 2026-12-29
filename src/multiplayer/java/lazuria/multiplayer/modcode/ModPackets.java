package lazuria.multiplayer.modcode;

import java.nio.charset.StandardCharsets;
import java.util.function.BiPredicate;
import lazuria.api.AdapterContext;
import lazuria.api.ClassTransform;
import lazuria.api.Mappings;

/**
 * The mods' own packets on a host (rule {@code packets.guest-asks}): each packet class of a mod asks, as it is about to be
 * handled, whether the host has done with it. It is asked there and not in the game's connection, whose call other mods
 * change: StationAPI takes it over, and a site at that call kept every guest from a host with StationAPI.
 */
public final class ModPackets {
    /** The running host's answer for a packet and the connection's handler; null while no host runs. */
    public static volatile BiPredicate<Object, Object> host;
    private static final String SELF = "lazuria/multiplayer/modcode/ModPackets";

    private ModPackets() {
    }

    /** The head of a mod packet's {@code handle(handler)}: true when its own code is not to run. */
    public static boolean handled(Object packet, Object handler) {
        BiPredicate<Object, Object> asked = host;
        return asked != null && asked.test(packet, handler);
    }

    static byte[] asking(byte[] bytes, String handle, String desc) {
        return !names(bytes, desc) ? null : ModMessages.rewrite(bytes, new String[][] {{handle, desc, "handled"}}, SELF);
    }

    /** Whether the class names a method that takes a handler at all: few of a pack's thousands do. */
    private static boolean names(byte[] bytes, String desc) {
        // each byte a char, so a name in the class's constants is found as it is written there
        return new String(bytes, StandardCharsets.ISO_8859_1).contains(desc);
    }

    public static void register(AdapterContext context) {
        if (context.environment().property("host.mode", "off").equals("off")) {
            return;
        }
        Mappings names = context.mappings();
        String handle = names.mapMethod("official", "ki", "a", "(Lti;)V");
        String desc = "(L" + names.mapClass("official", "ti") + ";)V";
        context.transforms().register("mod-packets", ClassTransform.Phase.PATCH, 0, ClassTransform.Scope.MOD, null,
                (name, bytes) -> name.startsWith("lazuria/") ? null : asking(bytes, handle, desc));
    }
}
