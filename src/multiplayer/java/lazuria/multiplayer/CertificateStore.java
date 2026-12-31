package lazuria.multiplayer;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.security.GeneralSecurityException;
import java.util.Arrays;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;

/** Keep the accepted identity separate from the ACME client's working files. Never block the game tick on renewal. */
final class CertificateStore implements AutoCloseable {
    private final ScheduledThreadPoolExecutor clock = new ScheduledThreadPoolExecutor(1, task -> {
        Thread worker = new Thread(task, "Lazuria certificate renewal");
        worker.setDaemon(true);
        return worker;
    });
    private final Lego issuer;
    private final Path active;
    private volatile TlsIdentity current;
    private boolean cached;

    CertificateStore(Path store, Lego issuer) throws IOException, GeneralSecurityException {
        this.issuer = issuer;
        active = issuer == null ? store : issuer.state.resolve("active.p12");
        if (issuer == null) {
            current = new TlsIdentity(Files.readAllBytes(active), null);
            return;
        }
        if (Files.isRegularFile(active)) {
            try {
                current = new TlsIdentity(Files.readAllBytes(active), issuer.address);
            } catch (IOException | GeneralSecurityException invalid) {
                warn("Saved identity cannot be used", invalid);
            }
        }
        if (current == null) {
            System.out.println("[host] ACME | Checking the certificate for " + issuer.address
                    + " | HTTP-01 on public TCP 80 -> local port " + issuer.port);
            refresh();
            schedule(false);
        } else {
            cached = true;
        }
    }

    TlsIdentity identity() { return current; }

    // Called only after a successful bind and once the accept loop is running.
    void started(int gamePort, java.util.function.Consumer<String> log) {
        String name = issuer == null ? "manual certificate" : issuer.address + " | automatic renewal enabled";
        log.accept("TLS 1.3 active | game port " + gamePort + " | " + name
                + " | expires " + java.time.Instant.ofEpochMilli(current.expires));
        if (issuer == null) return;
        if (cached) {
            clock.execute(() -> {
                try {
                    log.accept(AcmeStatus.report(issuer));
                } finally {
                    if (!clock.isShutdown()) background();
                }
            });
        } else {
            log.accept("TCP 80 -> " + issuer.port + " | " + AcmeStatus.history(issuer));
        }
    }

    private void background() {
        boolean retry = false;
        try {
            refresh();
        } catch (IOException | GeneralSecurityException | RuntimeException failure) {
            retry = true;
            if (!clock.isShutdown()) warn("Renewal check failed. Current certificate expires "
                    + java.time.Instant.ofEpochMilli(current.expires), failure);
        } finally {
            if (!clock.isShutdown()) schedule(retry);
        }
    }

    private void schedule(boolean retry) {
        int minutes = ThreadLocalRandom.current().nextInt(retry ? 30 : 240, retry ? 61 : 361);
        clock.schedule(this::background, minutes, TimeUnit.MINUTES);
    }

    private static void warn(String message, Exception failure) {
        System.err.println("[host] ACME: " + message + ". " + failure.getMessage());
    }

    void refresh() throws IOException, GeneralSecurityException {
        Path lock = issuer.state.resolve("renew.lock");
        try (FileChannel channel = FileChannel.open(lock, StandardOpenOption.CREATE, StandardOpenOption.WRITE);
                FileLock exclusive = channel.tryLock()) {
            if (exclusive == null) throw new IOException("Another ACME job is running in this folder");
            issuer.check();
            byte[] candidate = Files.readAllBytes(issuer.candidate());
            if (current != null && Files.isRegularFile(active) && Arrays.equals(candidate, Files.readAllBytes(active))) {
                if (current.expires - System.currentTimeMillis() < TimeUnit.HOURS.toMillis(24)) {
                    throw new IOException("Certificate expires in less than 24 hours");
                }
                return;
            }
            TlsIdentity next = new TlsIdentity(candidate, issuer.address);
            if (Thread.currentThread().isInterrupted()) throw new IOException("Server stopping");
            Path temp = Files.createTempFile(issuer.state, "validated-", ".tmp");
            try {
                Files.write(temp, candidate);
                Files.move(temp, active, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } finally {
                Files.deleteIfExists(temp);
            }
            current = next;
            System.out.println("[host] ACME | Certificate valid until " + java.time.Instant.ofEpochMilli(next.expires));
        }
    }

    @Override public void close() { clock.shutdownNow(); }
}
