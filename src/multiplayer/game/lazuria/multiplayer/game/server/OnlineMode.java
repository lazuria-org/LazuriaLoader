package lazuria.multiplayer.game.server;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Random;
import lazuria.multiplayer.game.guest.Guest;
import lazuria.multiplayer.rules.NameCheck;
import net.minecraft.network.packet.LoginPacket;

/**
 * {@code online-mode} as the official server does it. The handshake answers a random key in hex
 * (with the mode off, {@code -}); the login is checked on its own thread against
 * {@code checkserver.jsp} for that key, after the version check, and ends as the official verifier
 * ends (rule {@code login.name-check}). A LAN host is offline unless {@code online_mode} is set; a
 * dedicated host reads {@code server.properties}.
 */
public final class OnlineMode {
    private static final Random RANDOM = new Random();

    private OnlineMode() {
    }

    /** At start, with names checked: the check's service is the 2011 one, so say what that means. */
    static void announce(Host host) {
        if (host.accounts != null) {
            host.log("Lazuria player authentication enabled. " + (host.settings.playerTls
                    ? "TLS 1.3 required." : "Beta chat is plaintext. Use a trusted network."));
            return;
        }
        if (!host.settings.onlineMode && host.settings.dedicated()) {
            for (String line : NameCheck.unchecked(host.lists.operators())) {
                host.log(lazuria.api.Severity.WARNING, line);
            }
        }
        if (host.settings.onlineMode && host.net != null) {
            host.log("online-mode is on: player names are checked at minecraft.net/game/checkserver.jsp, as the "
                    + "official server checks them; that service no longer answers, so every login fails until "
                    + "online-mode=false");
        }
    }

    static String planAnswer() {
        StringBuilder out = new StringBuilder("lazuria-plan");
        for (String line : System.getProperty("lazuria.resolve.agreement", "").split("\n")) {
            if (line.startsWith("plan conflict mods.same-mod ")) {
                out.append('\n').append(line);
            }
        }
        return out.toString();
    }

    /** The handshake's answer: a new key when names are checked, {@code -} when they are not. */
    public static String handshake(Guest g) {
        if (!g.host.settings.onlineMode) {
            return "-";
        }
        synchronized (RANDOM) {
            g.key = Long.toHexString(RANDOM.nextLong());
        }
        return g.key;
    }

    /** True when the login goes ahead now; otherwise its check runs and {@link #poll} finishes it. */
    public static boolean admit(Guest g, LoginPacket packet) {
        if (!g.host.settings.onlineMode || packet.gameVersion != 14) {
            return true;
        }
        if (g.checking) {
            return false; // one check for a connection: each has a thread of its own
        }
        g.checking = true;
        String key = g.key == null ? "" : g.key;
        Thread check = new Thread(() -> g.verdict = verdict(packet, key), "Host login check");
        check.setDaemon(true);
        check.start();
        return false;
    }

    private static Object verdict(LoginPacket packet, String key) {
        try {
            URL url = new URL("http://www.minecraft.net/game/checkserver.jsp?user="
                    + URLEncoder.encode(packet.username, "UTF-8") + "&serverId=" + URLEncoder.encode(key, "UTF-8"));
            try (BufferedReader in = new BufferedReader(new InputStreamReader(url.openStream(), StandardCharsets.UTF_8))) {
                return NameCheck.admits(in.readLine()) ? packet : NameCheck.REFUSAL;
            }
        } catch (Exception error) {
            return NameCheck.failedCheck(error);
        }
    }

    /** On the game thread: a finished check logs the guest in or refuses it. */
    public static void poll(Guest g) {
        Object verdict = g.verdict;
        if (verdict == null || g.player != null || g.closed) {
            return;
        }
        g.verdict = null;
        if (verdict instanceof LoginPacket) {
            g.host.logins.login(g, (LoginPacket) verdict);
        } else {
            g.kick((String) verdict);
        }
    }
}
