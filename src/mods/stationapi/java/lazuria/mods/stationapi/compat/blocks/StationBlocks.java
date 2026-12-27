package lazuria.mods.stationapi.compat.blocks;

import java.util.Collections;
import java.util.Set;
import java.util.TreeSet;

/**
 * Which loader answers for a block where Forge and StationAPI both change how it is mined
 * ({@link ForgeMining}): StationAPI for a block whose class a StationAPI (Fabric) mod defines,
 * Forge for the game's blocks and the blocks of jar-mods and classic mods. Called from the game's
 * code at run time; the classic mods' class names are set at boot.
 */
public final class StationBlocks {
    private static volatile Set<String> classic = Collections.emptySet();
    private static final ClassValue<Boolean> DECIDES = new ClassValue<Boolean>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            String name = type.getName();
            return !name.startsWith("net.minecraft.") && !classic.contains(name);
        }
    };

    private StationBlocks() {
    }

    /** Whether StationAPI's answer stands for this block: its class comes from a StationAPI mod. */
    public static boolean decides(Object block) {
        return block != null && DECIDES.get(block.getClass());
    }

    /** Whether the class is a jar-mod's, a classic mod's or a bridged 1.2.5 mod's. */
    public static boolean ofClassic(String name) {
        return classic.contains(name) || name.startsWith("era125.");
    }

    /** The binary names of the classes jar-mods and classic mods define, set once at boot. */
    public static void classic(Set<String> names) {
        classic = Collections.unmodifiableSet(new TreeSet<>(names));
    }
}
