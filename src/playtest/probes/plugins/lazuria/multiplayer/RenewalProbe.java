package lazuria.multiplayer;

import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.GeneralSecurityException;
import java.util.Arrays;
import java.util.List;
import java.util.Properties;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;

/** Private Pebble only. Use a fresh directory, an isolated trust store and the test directory's CA file. */
public final class RenewalProbe {
    private RenewalProbe() { }

    public static void main(String[] args) throws Exception {
        Path auth = Paths.get(args[0]).toAbsolutePath();
        Path manual = auth.resolve("server.p12");
        Properties config = new Properties();
        config.setProperty("address", "game.lazuria.test");
        config.setProperty("email", "test@example.test");
        config.setProperty("accept_tos", "true");
        config.setProperty("http_port", "14657");
        PrivateIssuer issuer = new PrivateIssuer(auth, config, Paths.get(args[1]).toAbsolutePath());
        try (CertificateStore store = new CertificateStore(manual, issuer);
                Connection held = new Connection(store.identity(), issuer.address)) {
            held.check();
            TlsIdentity first = store.identity();
            String proof = AcmeStatus.history(issuer);
            if (!proof.contains("last external HTTP-01 validation")) throw new AssertionError(proof);
            System.out.println("PASS initial HTTP-01 order and validated TLS connection");
            System.out.println("PASS saved fresh HTTP-01 result");
            store.refresh();
            if (!proof.equals(AcmeStatus.history(issuer))) throw new AssertionError("false HTTP-01 proof");
            if (first != store.identity()) throw new AssertionError("renewed a fresh order");
            System.out.println("PASS repeated check left a fresh certificate alone");
            issuer.force = true;
            store.refresh();
            try (Connection next = new Connection(store.identity(), issuer.address)) {
                next.check();
                if (Arrays.equals(held.certificate(), next.certificate())) throw new AssertionError("same certificate");
                held.check();
            }
            System.out.println("PASS renewal changed the served certificate with original connection still usable");
            byte[] good = Files.readAllBytes(issuer.state.resolve("active.p12"));
            try {
                new TlsIdentity(good, "wrong.lazuria.test");
                throw new AssertionError("wrong name accepted");
            } catch (javax.net.ssl.SSLHandshakeException expected) {
                System.out.println("PASS wrong name refused");
            }
            TlsIdentity saved = store.identity();
            issuer.corrupt = true;
            try {
                store.refresh();
                throw new AssertionError("bad archive accepted");
            } catch (IOException | GeneralSecurityException expected) {
                if (saved != store.identity() || !Arrays.equals(good, Files.readAllBytes(issuer.state.resolve("active.p12")))) {
                    throw new AssertionError("lost prior identity", expected);
                }
                held.check();
                System.out.println("PASS corrupt renewal kept the accepted certificate on disk and in memory");
            }
        }
        issuer.down = true;
        try (CertificateStore cached = new CertificateStore(manual, issuer);
                Connection restored = new Connection(cached.identity(), issuer.address)) {
            restored.check();
            System.out.println("PASS restart while issuer unavailable");
        }
    }

    private static final class PrivateIssuer extends Lego {
        final Path ca;
        boolean force, corrupt, down;
        PrivateIssuer(Path auth, Properties options, Path ca) throws IOException {
            super(auth.resolve("acme"), options);
            this.ca = ca;
        }

        @Override ProcessBuilder acmeProcess() throws IOException, GeneralSecurityException {
            ProcessBuilder builder = super.acmeProcess();
            List<String> args = builder.command();
            args.set(args.indexOf("--server") + 1, "https://127.0.0.1:14655/dir");
            args.set(args.indexOf("--http.address") + 1, "127.0.0.1:14657");
            builder.environment().put("LEGO_CA_CERTIFICATES", ca.toString());
            args.add("--no-random-sleep");
            if (force) args.add("--renew-force");
            return builder;
        }

        @Override void check() throws IOException, GeneralSecurityException {
            if (down) throw new IOException("Test CA unavailable");
            if (corrupt) Files.write(candidate(), new byte[] {0, 1, 2});
            else super.check();
        }
    }

    private static final class Connection implements AutoCloseable {
        final SSLSocket server;
        final SSLSocket client;

        Connection(TlsIdentity identity, String address) throws Exception {
            InetAddress local = InetAddress.getLoopbackAddress();
            try (ServerSocket listener = new ServerSocket(0, 1, local)) {
                int port = listener.getLocalPort();
                Socket tcp = new Socket(local, port);
                server = identity.wrap(listener.accept());
                server.setSoTimeout(5000);
                FutureTask<Void> accept = new FutureTask<>(() -> { server.startHandshake(); return null; });
                new Thread(accept, "Test handshake").start();
                client = (SSLSocket) ((SSLSocketFactory) SSLSocketFactory.getDefault()).createSocket(tcp, address, port, true);
                client.setSoTimeout(5000);
                SSLParameters parameters = client.getSSLParameters();
                parameters.setEndpointIdentificationAlgorithm("HTTPS");
                client.setSSLParameters(parameters);
                client.startHandshake();
                accept.get(5, TimeUnit.SECONDS);
            }
        }

        byte[] certificate() throws Exception { return client.getSession().getPeerCertificates()[0].getEncoded(); }

        void check() throws IOException {
            client.getOutputStream().write(42);
            if (server.getInputStream().read() != 42) throw new AssertionError();
        }

        @Override public void close() throws IOException {
            try { client.close(); } finally { server.close(); }
        }
    }
}
