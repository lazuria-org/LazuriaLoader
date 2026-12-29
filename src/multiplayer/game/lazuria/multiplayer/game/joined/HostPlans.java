package lazuria.multiplayer.game.joined;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lazuria.multiplayer.game.modcode.SideSplit;
import lazuria.multiplayer.game.server.Registry;
import lazuria.multiplayer.modcode.ActFaults;
import lazuria.multiplayer.rules.PlainText;

/**
 * A joining client keeps the copy of each mod in several ecosystems its host runs (docs/resolver/README.md, "The
 * same mod"): at login it writes the host's same-mod lines to the record the launch names
 * ({@code lazuria.resolve.host-plan}), so its next launch runs the host's copies with no choice of its own.
 */
public final class HostPlans {
    private static final Pattern LINE = Pattern.compile(
            "plan conflict mods\\.same-mod ([\\w.:+-]{1,100}): one mod in [^:]*: the ([\\w.:+-]{1,100}) copy runs");

    /** Why this client refused the host, until it is shown. */
    private static String leaving;

    private HostPlans() {
    }

    /**
     * This client refused its host. The login packet behind the host's tables is read in the same tick and opens the
     * terrain screen, and the closed connection's handler shows nothing more: {@link #left} says why after the tick.
     */
    static void leave(String reason) {
        leaving = "This host's mods differ from yours: " + PlainText.logged(reason);
    }

    /** A mod whose reader or block entity fails at what an honest host told: that message is left, and the player stays. */
    private static final ActFaults MODS = new ActFaults(line -> GuestSync.settings.diagnostics.log(
            lazuria.api.Severity.WARNING, line), HostPlans::mod, ActFaults.HEARD);

    /** Whether a class of that name is a mod's. */
    static boolean mod(String name) {
        try {
            return SideSplit.modClass(Class.forName(name, false, HostPlans.class.getClassLoader()));
        } catch (ClassNotFoundException | LinkageError unknown) {
            return false;
        }
    }

    /**
     * A message of the host's failed here. A mod's code that threw in it is left at that, told of once; one this client
     * itself could not read ends the connection, with the stack in the log, and the player's game goes on.
     */
    public static void broken(net.minecraft.network.PacketHandler handler, int kind, Throwable error) {
        if (!MODS.left("the host", lazuria.multiplayer.game.wire.SyncPacket.class.getName(), error) && leaving == null) {
            GuestSync.settings.diagnostics.log(lazuria.api.Severity.ERROR, "left the host at its message of kind " + kind + ": "
                    + lazuria.multiplayer.game.server.ServerLog.stack(error));
            leaving = "This host sent what this game cannot take: " + PlainText.logged(String.valueOf(error));
            ((net.minecraft.client.network.handler.ClientNetworkHandler) handler).disconnect();
        }
    }

    /** At the end of a tick: the reason of a refusal on the game's disconnected screen, as a kick opens it. */
    static void left(net.minecraft.client.Minecraft mc) {
        if (leaving != null) {
            String reason = leaving;
            leaving = null;
            mc.setWorld(null);
            mc.openScreen(new net.minecraft.client.gui.screen.DisconnectedScreen("disconnect.disconnected",
                    "disconnect.genericReason", reason));
        }
    }

    /**
     * Why this guest leaves the host, or nothing: it runs other copies of a mod (after keeping the host's), an adapter
     * refused the host's numbers, or the id tables and plan lines differ.
     */
    static java.util.List<String> leaveReasons(String host, Object refused) {
        String follow = keepHostCopies(host, System.getProperty("lazuria.resolve.agreement", ""));
        return follow != null ? java.util.Collections.singletonList(follow)
                : refused instanceof String ? java.util.Collections.singletonList((String) refused)
                : Registry.differences(host, Registry.snapshot(), 8);
    }

    /** Records the host's copies; returns a note when this client runs others, else null. */
    static String keepHostCopies(String host, String mine) {
        Map<String, String> copies = new TreeMap<>();
        StringBuilder differ = new StringBuilder();
        for (String line : host.split("\n")) {
            Matcher m = LINE.matcher(line);
            if (m.matches()) {
                copies.put(m.group(1), m.group(2));
                if (!(mine + "\n").contains(line + "\n")) {
                    differ.append(differ.length() == 0 ? "" : ", ").append(m.group(1)).append("'s ").append(m.group(2));
                }
            }
        }
        String record = System.getProperty("lazuria.resolve.host-plan");
        if (record == null || copies.isEmpty()) {
            return null;
        }
        StringBuilder out = new StringBuilder("# the copies of the mods in several ecosystems the last host ran\n");
        copies.forEach((mod, family) -> out.append(mod).append(' ').append(family).append('\n'));
        try {
            Files.write(Paths.get(record), out.toString().getBytes(StandardCharsets.UTF_8));
        } catch (IOException error) {
            return "This host runs other copies of mods (" + differ + ") and " + record + " could not be written: " + error;
        }
        return differ.length() == 0 ? null
                : "This host runs " + differ + " copy: restart the game to follow it (resolver-host-plan.txt)";
    }
}
