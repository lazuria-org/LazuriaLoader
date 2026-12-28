package lazuria.multiplayer.modcode;

import lazuria.api.AdapterContext;
import lazuria.api.ClassTransform;

/**
 * Mods' keyboard and mouse checks: a guest's act on the host asks for that guest's own (rule {@code guest.held-keys}),
 * and a guest's client tells of the wheel its screen reads.
 */
public final class ModInput {
    private ModInput() {
    }

    public static void register(AdapterContext context) {
        context.transforms().register("guest-input", ClassTransform.Phase.PATCH, 0, ClassTransform.Scope.MOD, null,
                (name, bytes) -> mentions(bytes, "org/lwjgl/input/") ? PlayerTicks.rewrite(bytes, false) : null);
    }

    private static boolean mentions(byte[] bytes, String text) {
        byte[] needle = text.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        outer:
        for (int i = 0; i + needle.length <= bytes.length; i++) {
            for (int j = 0; j < needle.length; j++) {
                if (bytes[i + j] != needle[j]) {
                    continue outer;
                }
            }
            return true;
        }
        return false;
    }
}
