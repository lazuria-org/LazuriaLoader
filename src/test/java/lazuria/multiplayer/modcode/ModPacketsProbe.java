package lazuria.multiplayer.modcode;

/** {@link ModPackets}' change of a class, for the tests of another package. */
public final class ModPacketsProbe {
    private ModPacketsProbe() {
    }

    public static byte[] asking(byte[] bytes) {
        return ModPackets.asking(bytes, "handle", "(Ljava/lang/String;)V");
    }
}
