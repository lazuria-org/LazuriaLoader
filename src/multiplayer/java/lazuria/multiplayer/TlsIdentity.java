package lazuria.multiplayer;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.InetAddress;
import java.net.Socket;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.security.cert.X509Certificate;
import java.util.Arrays;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLServerSocket;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;

/** One immutable snapshot per handshake. Old sessions keep their own socket and keys. */
final class TlsIdentity {
    private final SSLContext context;
    final long expires;
    private final long starts;

    TlsIdentity(byte[] store, String address) throws IOException, GeneralSecurityException {
        char[] password = Lego.password().toCharArray();
        try {
            KeyStore credentials = KeyStore.getInstance("PKCS12");
            credentials.load(new ByteArrayInputStream(store), password);
            if (credentials.size() != 1) throw new GeneralSecurityException("Expected a single server identity");
            String alias = credentials.aliases().nextElement();
            if (!credentials.isKeyEntry(alias)) throw new GeneralSecurityException("No server key");
            X509Certificate leaf = (X509Certificate) credentials.getCertificate(alias);
            starts = leaf.getNotBefore().getTime();
            // A new order may complete just before the CA's first whole second of validity.
            long wait = starts - System.currentTimeMillis();
            if (address != null && wait > 0 && wait <= 5000) {
                try {
                    Thread.sleep(wait);
                } catch (InterruptedException stopped) {
                    Thread.currentThread().interrupt();
                    throw new IOException("Certificate validation stopped", stopped);
                }
            }
            leaf.checkValidity();
            expires = leaf.getNotAfter().getTime();
            KeyManagerFactory keys = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
            keys.init(credentials, password);
            context = SSLContext.getInstance("TLSv1.3");
            context.init(keys.getKeyManagers(), null, null);
        } finally {
            Arrays.fill(password, '\0');
        }
        if (address != null) verify(address);
    }

    SSLSocket wrap(Socket tcp) throws IOException {
        long now = System.currentTimeMillis();
        if (now < starts || now > expires) throw new IOException("TLS certificate outside its validity period");
        SSLSocket socket = (SSLSocket) context.getSocketFactory().createSocket(tcp,
                tcp.getInetAddress().getHostAddress(), tcp.getPort(), true);
        socket.setUseClientMode(false);
        socket.setEnabledProtocols(new String[] {"TLSv1.3"});
        return socket;
    }

    /** Let JSSE verify chain, key possession and DNS/IP identity before publishing a managed certificate. */
    private void verify(String address) throws IOException, GeneralSecurityException {
        InetAddress loopback = InetAddress.getLoopbackAddress();
        try (SSLServerSocket server = (SSLServerSocket) context.getServerSocketFactory()
                .createServerSocket(0, 1, loopback)) {
            server.setEnabledProtocols(new String[] {"TLSv1.3"});
            server.setSoTimeout(5000);
            FutureTask<Void> peer = new FutureTask<>(() -> {
                try (SSLSocket incoming = (SSLSocket) server.accept()) {
                    incoming.setSoTimeout(5000);
                    incoming.startHandshake();
                    return null;
                }
            });
            Thread worker = new Thread(peer, "Lazuria certificate verification");
            worker.setDaemon(true);
            worker.start();
            SSLSocketFactory factory = (SSLSocketFactory) SSLSocketFactory.getDefault();
            try (Socket tcp = new Socket(loopback, server.getLocalPort());
                    SSLSocket client = (SSLSocket) factory.createSocket(tcp, address, server.getLocalPort(), true)) {
                SSLParameters parameters = client.getSSLParameters();
                parameters.setEndpointIdentificationAlgorithm("HTTPS");
                parameters.setProtocols(new String[] {"TLSv1.3"});
                client.setSSLParameters(parameters);
                client.setSoTimeout(5000);
                client.startHandshake();
            }
            try {
                peer.get(5, TimeUnit.SECONDS);
            } catch (InterruptedException stopped) {
                Thread.currentThread().interrupt();
                throw new IOException("Certificate validation stopped", stopped);
            } catch (java.util.concurrent.ExecutionException | java.util.concurrent.TimeoutException invalid) {
                throw new GeneralSecurityException("Certificate validation failed", invalid);
            }
        }
    }
}
