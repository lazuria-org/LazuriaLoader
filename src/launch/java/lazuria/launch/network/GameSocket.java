package lazuria.launch.network;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.Socket;
import java.net.SocketException;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;

/** The game and the resolver choose the transport before connecting. A failed handshake is final. */
public final class GameSocket {
    private GameSocket() { }

    public static Socket open(String address, int port) throws IOException {
        return open(address, port, "auto");
    }

    public static Socket open(String address, int port, String mode) throws IOException {
        return dial(address, port, 8000, mode);
    }

    public static String checkMode(String mode) {
        if ("auto".equals(mode) || "required".equals(mode) || "friends".equals(mode) || "legacy".equals(mode)) return mode;
        throw new IllegalArgumentException("Set host.join_tls to auto, required, friends or legacy");
    }

    /** Only a numeric address supplied by the player, never a name resolved through DNS.
     * An address range cannot prove that a private tunnel is active. */
    public static boolean vpnAddress(String ip) {
        String[] parts = ip.split("\\.", -1);
        if (parts.length != 4) return false;
        for (String part : parts) {
            if (!part.matches("0|[1-9][0-9]{0,2}") || Integer.parseInt(part) > 255) return false;
        }
        int a = Integer.parseInt(parts[0]), b = Integer.parseInt(parts[1]);
        return a == 100 && b >= 64 && b <= 127 || a == 25;
    }

    /** Inspect the connected socket before sending any bytes. A configured but unused VPN
     * must not affect a connection through an ordinary adapter, even for a shared-range IP. */
    private static boolean throughVpn(Socket tcp, String address, String mode) {
        if (!"friends".equals(mode) || !vpnAddress(address)
                || !address.equals(tcp.getInetAddress().getHostAddress())) return false;
        try {
            java.net.InetAddress source = tcp.getLocalAddress();
            NetworkInterface adapter = NetworkInterface.getByInetAddress(source);
            return adapter != null && adapter.isUp() && !adapter.isLoopback()
                    && vpnAdapter(address, source.getHostAddress(), adapter.getName(), adapter.getDisplayName());
        } catch (SocketException | SecurityException unavailable) {
            return false;
        }
    }

    static boolean vpnAdapter(String address, String source, String name, String display) {
        if (!vpnAddress(address) || !vpnAddress(source)) return false;
        boolean tailscale = address.startsWith("100.");
        if (tailscale != source.startsWith("100.")) return false;
        String pattern = tailscale ? "(?i)tailscale(?:[0-9]+| tunnel)?(?: #?[0-9]+)?"
                : "(?i)(?:ham[0-9]+|(?:logmein )?hamachi(?: virtual ethernet adapter)?)(?: #?[0-9]+)?";
        return name != null && name.matches(pattern) || display != null && display.matches(pattern);
    }

    static boolean encrypted(String address, String mode) {
        checkMode(mode);
        if (address.regionMatches(true, 0, "tls+", 0, 4) || mode.equals("required")) return true;
        if (mode.equals("legacy")) return false;
        if (mode.equals("friends") && address.startsWith("vpn+") && vpnAddress(address.substring(4))) return false;
        // A name that happens to resolve to loopback is still a TLS destination.
        return !address.equalsIgnoreCase("localhost") && !address.equals("127.0.0.1") && !address.equals("::1");
    }

    public static Socket dial(String address, int port, int timeout) throws IOException {
        return dial(address, port, timeout, "auto");
    }

    public static Socket dial(String address, int port, int timeout, String mode) throws IOException {
        boolean encrypted = encrypted(address, mode);
        String host = address.regionMatches(true, 0, "tls+", 0, 4) ? address.substring(4) : address;
        boolean vpn = address.startsWith("vpn+");
        if (vpn) {
            if (!mode.equals("friends") || encrypted) {
                throw new IOException("VPN connections require the friends profile and an explicit VPN IPv4 address");
            }
            host = address.substring(4);
        }
        if (host.trim().isEmpty()) throw new IOException("Missing server name");
        InetSocketAddress target = new InetSocketAddress(host, port);
        if (!encrypted && !vpn && !mode.equals("legacy") && (target.isUnresolved() || !target.getAddress().isLoopbackAddress())) {
            throw new IOException("Local profile requires a loopback address");
        }
        Socket tcp = new Socket();
        try {
            tcp.connect(target, timeout);
            if (!encrypted || throughVpn(tcp, address, mode)) return tcp;
            SSLSocketFactory provider = (SSLSocketFactory) SSLSocketFactory.getDefault();
            SSLSocket tls = (SSLSocket) provider.createSocket(tcp, host, port, true);
            SSLParameters params = tls.getSSLParameters();
            params.setEndpointIdentificationAlgorithm("HTTPS");
            params.setProtocols(new String[] {"TLSv1.3"});
            tls.setSSLParameters(params);
            tls.setSoTimeout(timeout);
            tls.startHandshake();
            tls.setSoTimeout(0);
            return tls;
        } catch (IOException | RuntimeException failure) {
            tcp.close();
            throw failure;
        }
    }
}
