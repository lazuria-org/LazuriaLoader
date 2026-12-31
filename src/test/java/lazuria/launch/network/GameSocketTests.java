package lazuria.launch.network;

import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.util.concurrent.FutureTask;

/** Only loopback is contacted. A rejecting peer records the first byte and any retry. */
public final class GameSocketTests {
    private GameSocketTests() { }

    public static void testFriendsAutomaticListenerUsesOnlyOneRecognizedAddress() {
        String ts = "100.80.12.34", ham = "25.30.40.50";
        java.util.Set<String> active = new java.util.TreeSet<>();
        if (!FriendsNetwork.choose("auto", "", active).bind.equals("127.0.0.1")) throw new AssertionError();
        active.add(ts);
        FriendsNetwork only = FriendsNetwork.choose("auto", "", active);
        if (only.tls || !only.bind.equals(ts) || only.message(25565).contains(":25565")
                || !only.message(25570).contains(ts + ":25570")) throw new AssertionError();
        if (!FriendsNetwork.choose("auto", "127.0.0.1", active).bind.equals("127.0.0.1")
                || !FriendsNetwork.choose("local", "", active).bind.equals("127.0.0.1")) throw new AssertionError();
        active.add(ham);
        FriendsNetwork multiple = FriendsNetwork.choose("auto", "", active);
        if (!multiple.bind.equals("127.0.0.1") || !multiple.message(25565).contains("server-ip")
                || !FriendsNetwork.choose("auto", ham, active).bind.equals(ham)) throw new AssertionError();
        if (!FriendsNetwork.choose("tls", "", active).tls) throw new AssertionError();
        if (!FriendsNetwork.choose("vpn", ts, java.util.Collections.emptySet()).bind.equals(ts)) throw new AssertionError();
        for (String bad : new String[] {"0.0.0.0", "192.168.0.2", "25.1.2.3", "100.64.1.2", "example.org"}) {
            try {
                FriendsNetwork.choose("auto", bad, active);
                throw new AssertionError(bad);
            } catch (IllegalArgumentException expected) {
                if (!expected.getMessage().contains("server-ip")) throw expected;
            }
        }
    }

    public static void testFriendsSelectsTheVpnOfTheConnectedSocket() {
        String ts = "100.80.12.34", source = "100.120.8.9";
        String ham = "25.30.40.50", local = "25.1.1.2";
        if (!GameSocket.vpnAdapter(ts, source, "tailscale0", null)
                || !GameSocket.vpnAdapter(ts, source, "eth7", "Tailscale Tunnel")
                || !GameSocket.vpnAdapter(ham, local, "ham0", null)
                || !GameSocket.vpnAdapter(ham, local, "eth2", "LogMeIn Hamachi Virtual Ethernet Adapter #2")) {
            throw new AssertionError("supported VPN interface");
        }
        if (GameSocket.vpnAdapter(ts, source, "eth0", "Ethernet")
                || GameSocket.vpnAdapter(ts, source, "utun3", null)
                || GameSocket.vpnAdapter(ts, source, "wlan0", "Not a Tailscale Tunnel")
                || GameSocket.vpnAdapter(ts, "192.168.0.3", "tailscale0", null)
                || GameSocket.vpnAdapter(ts, local, "tailscale0", null)
                || GameSocket.vpnAdapter(ham, local, "tailscale0", null)
                || GameSocket.vpnAdapter(ham, source, "ham0", null)
                || GameSocket.vpnAdapter("play.example.org", source, "tailscale0", null)
                || GameSocket.vpnAdapter("tls+" + ts, source, "tailscale0", null)
                || GameSocket.vpnAdapter("192.0.2.3", source, "tailscale0", null)) {
            throw new AssertionError("unconfirmed VPN");
        }
    }

    public static void testFriendsKeepsExplicitVpnAddresses() throws IOException {
        for (String ip : new String[] {"100.64.0.1", "100.127.255.254", "25.20.10.3"}) {
            if (GameSocket.encrypted("vpn+" + ip, "friends") || !GameSocket.encrypted(ip, "friends")
                    || !GameSocket.encrypted("vpn+" + ip, "required")) throw new AssertionError(ip);
        }
        for (String ip : new String[] {"0.0.0.0", "100.63.0.5", "100.128.1.1", "25.2.3.999", "25.2.3.04",
                "100.80.0.1.example", "127.0.0.1", "25.1", "play.test", "192.0.2.1"}) {
            if (GameSocket.vpnAddress(ip)) throw new AssertionError(ip);
            try {
                GameSocket.open("vpn+" + ip, 0, "friends");
                throw new AssertionError(ip);
            } catch (IOException error) {
                if (!error.getMessage().contains("VPN connections")) throw error;
            }
        }
    }

    public static void testRemoteAddressesRequireTlsBeforeDns() {
        for (String host : new String[] {"play.example.org", "192.0.2.7", "192.168.1.3", "10.0.0.2",
                "localhost.example", "127.0.0.1.example", "localhost.", "127.1"}) {
            if (!GameSocket.encrypted(host, "auto")) throw new AssertionError(host);
        }
    }

    public static void testLocalProfileAndExplicitOverrides() {
        for (String host : new String[] {"127.0.0.1", "LOCALHOST", "::1"}) {
            if (GameSocket.encrypted(host, "auto") || !GameSocket.encrypted(host, "required")
                    || !GameSocket.encrypted("TLS+" + host, "legacy")) throw new AssertionError(host);
        }
        if (GameSocket.encrypted("play.example.org", "legacy")) throw new AssertionError();
        if (!GameSocket.encrypted("tls+localhost", "auto")) throw new AssertionError();
    }

    public static void testInvalidModesAndMissingHostsStopBeforeConnect() throws IOException {
        try {
            GameSocket.open("127.0.0.1", 0, "prefer");
            throw new AssertionError("unknown mode");
        } catch (IllegalArgumentException expected) {
            if (!expected.getMessage().contains("join_tls")) throw expected;
        }
        for (String name : new String[] {"", "tls+", " "}) {
            try {
                GameSocket.open(name, 0);
                throw new AssertionError("no host");
            } catch (IOException expected) {
                if (!expected.getMessage().contains("Missing server name")) throw expected;
            }
        }
    }

    public static void testTlsRefusalNeverRetriesInPlaintext() throws Exception {
        try (ServerSocket server = new ServerSocket(0, 2, InetAddress.getByName("127.0.0.1"))) {
            server.setSoTimeout(5000);
            FutureTask<Integer> first = new FutureTask<>(() -> {
                try (Socket peer = server.accept()) {
                    peer.setSoTimeout(5000);
                    return peer.getInputStream().read();
                }
            });
            new Thread(first, "Reject TLS").start();
            try (Socket unexpected = GameSocket.dial("127.0.0.1", server.getLocalPort(), 4000, "required")) {
                throw new AssertionError("Accepted a failed handshake " + unexpected);
            } catch (IOException expected) {
                if (first.get() != 22) throw new AssertionError("Expected a TLS handshake");
            }
            server.setSoTimeout(200);
            try (Socket retry = server.accept()) {
                throw new AssertionError("Unexpected second connection " + retry);
            } catch (SocketTimeoutException expected) {
                // The client returned without retrying.
            }
        }
    }
}
