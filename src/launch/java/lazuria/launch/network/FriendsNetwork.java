package lazuria.launch.network;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.SocketException;
import java.util.Collections;
import java.util.Enumeration;
import java.util.Set;
import java.util.TreeSet;

/** One binding per server start, shared by the early port check and the actual listener. */
public final class FriendsNetwork {
    private static final String LOCAL = "127.0.0.1";
    public final String bind;
    public final boolean tls;
    private final String notice;

    private FriendsNetwork(String bind, boolean tls, String notice) {
        this.bind = bind;
        this.tls = tls;
        this.notice = notice;
    }

    public static FriendsNetwork detect(String choice, String address) {
        String mode = choice == null ? "auto" : choice.trim();
        String ip = address.trim();
        if (!mode.equals("auto") || LOCAL.equals(ip) || ip.equalsIgnoreCase("localhost")) {
            return choose(mode, ip, Collections.emptySet());
        }
        try {
            return choose(mode, ip, addresses());
        } catch (SocketException | SecurityException unavailable) {
            if (!ip.isEmpty()) {
                throw new IllegalArgumentException("Cannot verify the VPN adapter for server-ip=" + ip, unavailable);
            }
            return new FriendsNetwork(LOCAL, false, "Could not inspect VPN adapters. ");
        }
    }

    private static Set<String> addresses() throws SocketException {
        Set<String> found = new TreeSet<>();
        Enumeration<NetworkInterface> all = NetworkInterface.getNetworkInterfaces();
        while (all != null && all.hasMoreElements()) {
            NetworkInterface adapter = all.nextElement();
            if (!adapter.isUp() || adapter.isLoopback()) continue;
            Enumeration<InetAddress> ips = adapter.getInetAddresses();
            while (ips.hasMoreElements()) {
                InetAddress address = ips.nextElement();
                if (!(address instanceof Inet4Address)) continue;
                String ip = address.getHostAddress();
                if (GameSocket.vpnAdapter(ip, ip, adapter.getName(), adapter.getDisplayName())) found.add(ip);
            }
        }
        return found;
    }

    static FriendsNetwork choose(String mode, String ip, Set<String> detected) {
        if (mode.equals("tls")) return new FriendsNetwork(ip.isEmpty() ? "0.0.0.0" : ip, true, "");
        boolean local = LOCAL.equals(ip) || ip.equalsIgnoreCase("localhost");
        if (mode.equals("local") && (local || ip.isEmpty()) || mode.equals("auto") && local) {
            return new FriendsNetwork(LOCAL, false, "");
        }
        if (mode.equals("auto") && ip.isEmpty()) {
            if (detected.isEmpty()) return new FriendsNetwork(LOCAL, false, "No active VPN recognized. ");
            if (detected.size() > 1) {
                return new FriendsNetwork(LOCAL, false, "Multiple VPN addresses. Set server-ip to one of "
                        + detected + " and restart to share. ");
            }
            ip = detected.iterator().next();
        }
        if (GameSocket.vpnAddress(ip) && (mode.equals("vpn") || mode.equals("auto") && detected.contains(ip))) {
            return new FriendsNetwork(ip, false, mode.equals("auto") ? "VPN detected. " : "VPN only. ");
        }
        throw new IllegalArgumentException("Check server.properties. Leave server-ip empty for automatic selection,"
                + " choose an active VPN IPv4 or 127.0.0.1, or set lazuria-network=tls for internet hosting.");
    }

    public String message(int port) {
        String join = bind + (port == 25565 ? "" : ":" + port);
        if (LOCAL.equals(bind)) return notice + "Local only. Join " + join;
        return notice + "Join " + join + " over your active encrypted VPN. Game TLS is OFF. Never forward this port.";
    }
}
