package lazuria.multiplayer;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.SynchronousQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import javax.net.ssl.SSLSocket;

/** Accept only TLS 1.3 on a protected listener. The client authenticates the server, then the game verifies the player. */
public final class ServerTransport implements AutoCloseable {
    private final ThreadPoolExecutor workers = new ThreadPoolExecutor(0, 8, 15, TimeUnit.SECONDS,
            new SynchronousQueue<Runnable>(), r -> daemon(r, "Lazuria TLS handshake"));
    private final ScheduledThreadPoolExecutor timeout = new ScheduledThreadPoolExecutor(1,
            r -> daemon(r, "Lazuria TLS deadline"));
    private final Set<Socket> pending = ConcurrentHashMap.newKeySet();
    private final ServerSocket listener;
    private final CertificateStore certificates;

    public ServerTransport(Path store) {
        try {
            certificates = new CertificateStore(store, Lego.read(store));
            listener = new ServerSocket();
            timeout.setRemoveOnCancelPolicy(true);
        } catch (IOException | GeneralSecurityException failure) {
            throw new IllegalStateException("Cannot start TLS: " + failure.getMessage(), failure);
        }
    }

    public ServerSocket listener() { return listener; }

    public void started(Consumer<String> log) {
        certificates.started(listener.getLocalPort(), log);
    }

    private static Thread daemon(Runnable work, String label) {
        Thread thread = new Thread(work, label);
        thread.setDaemon(true);
        return thread;
    }

    public void submit(Socket socket, Consumer<Socket> ready) {
        pending.add(socket);
        try {
            workers.execute(() -> authenticate(socket, ready));
        } catch (RejectedExecutionException busy) {
            pending.remove(socket);
            drop(socket);
        }
    }

    private void authenticate(Socket tcp, Consumer<Socket> ready) {
        ScheduledFuture<?> limit = null;
        try {
            limit = timeout.schedule(() -> drop(tcp), 8, TimeUnit.SECONDS);
            SSLSocket socket = certificates.identity().wrap(tcp);
            socket.setSoTimeout(8000);
            socket.startHandshake();
            socket.setSoTimeout(0);
            if (limit.cancel(false) && !listener.isClosed() && !socket.isClosed()) {
                ready.accept(HeldSocket.encrypted(socket));
                return;
            }
        } catch (IOException | RejectedExecutionException refused) {
            // Unknown, stalled and plaintext peers never reach the guest queue.
        } finally {
            if (limit != null) limit.cancel(false);
            pending.remove(tcp);
        }
        drop(tcp);
    }

    private static void drop(Socket socket) {
        try { socket.close(); } catch (IOException ignored) { /* already closed */ }
    }

    public void close() {
        certificates.close();
        workers.shutdownNow();
        timeout.shutdownNow();
        for (Socket socket : pending) drop(socket);
    }
}
