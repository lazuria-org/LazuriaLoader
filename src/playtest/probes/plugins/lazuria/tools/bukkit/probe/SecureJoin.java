package lazuria.tools.bukkit.probe;

import java.io.IOException;
import java.net.Socket;
import javax.net.ssl.SSLSocket;
import lazuria.launch.network.GameSocket;

/** Temporary test certificate and JVM-local host aliases on loopback. */
public final class SecureJoin {
    private SecureJoin() { }
    public static void main(String[] args) throws IOException {
        int port = Integer.parseInt(args[0]);
        boolean trusted = args.length > 1;
        String bad = trusted ? "wrong.lazuria.test" : "play.lazuria.test";
        try (Socket socket = GameSocket.open(bad, port)) {
            throw new AssertionError("Unexpected trust " + socket.getPort());
        } catch (javax.net.ssl.SSLHandshakeException expected) {
            System.out.println(trusted ? "PASS TLS refused wrong name" : "PASS TLS refused untrusted issuer");
        }
        if (!trusted) return;
        String ip = args.length > 2 ? args[2] : "127.0.0.2";
        try (Socket plain = new Socket(ip, port)) {
            plain.setSoTimeout(3000);
            plain.getOutputStream().write(new byte[] {2, 0, 1, 0, 65});
            int response;
            try { response = plain.getInputStream().read(); }
            catch (java.net.SocketException closed) { response = -1; }
            if (response != -1 && response != 21) throw new AssertionError("Unexpected plaintext reply");
            System.out.println("PASS TLS listener refused plaintext");
        }
        verify("play.lazuria.test", port, "auto");
        verify(ip, port, ip.equals("127.0.0.1") ? "required" : "auto");
        verify("tls+play.lazuria.test", port, "legacy");
    }

    private static void verify(String host, int port, String mode) throws IOException {
        try (Socket socket = GameSocket.open(host, port, mode)) {
            if (!"TLSv1.3".equals(((SSLSocket) socket).getSession().getProtocol())) throw new AssertionError();
            System.out.println("PASS TLS 1.3 " + host + " (" + mode + ")");
        }
    }
}
