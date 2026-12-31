package lazuria.multiplayer.auth;

import java.io.IOException;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.Future;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/** The tick owns the database and rate limits. Workers handle only the password operation. */
public final class PasswordChecks implements AutoCloseable {
    private final Accounts accounts;
    private final Map<String, Window> limits = new HashMap<>();
    private final ThreadPoolExecutor workers = new ThreadPoolExecutor(2, 2, 0, TimeUnit.SECONDS,
            new ArrayBlockingQueue<Runnable>(12), task -> {
                Thread worker = new Thread(task, "Lazuria password check");
                worker.setDaemon(true);
                return worker;
            }, new ThreadPoolExecutor.AbortPolicy());

    public PasswordChecks(Accounts accounts) { this.accounts = accounts; }

    private static final class Window {
        final long start;
        int count;
        Window(long now) { start = now; }
    }

    private Window window(String key, long now) {
        Window old = limits.get(key);
        if (old != null && now - old.start < 60) return old;
        if (limits.size() >= 8192) {
            limits.values().removeIf(w -> now - w.start >= 60);
            if (limits.size() >= 8192) return null;
        }
        Window next = new Window(now);
        limits.put(key, next);
        return next;
    }

    boolean attempt(String name, String address, long now) {
        Window ip = window("ip:" + address, now);
        if (ip == null || ip.count >= 20) return false;
        Window user = window("name:" + name.toLowerCase(Locale.ROOT), now);
        if (user == null || user.count >= 5) return false;
        ip.count++;
        user.count++;
        return true;
    }

    public enum Outcome { WAITING, REFUSED, ACCEPTED, STALE, STORAGE_ERROR }

    /** A result can be consumed once. A disconnected guest never consumes it. */
    public final class Pending {
        private final String name;
        private final Accounts.Entry before;
        private final boolean write;
        private final Future<String> result;
        private boolean used;

        private Pending(String name, Accounts.Entry before, boolean write, Future<String> result) {
            this.name = name;
            this.before = before;
            this.write = write;
            this.result = result;
        }

        public Outcome finish() {
            if (used || before != accounts.find(name)) return Outcome.STALE;
            if (!result.isDone()) return Outcome.WAITING;
            used = true;
            try {
                String hash = result.get();
                if (hash == null) return Outcome.REFUSED;
                if (write && !accounts.replace(before, name, false, hash)) return Outcome.STALE;
                limits.remove("name:" + name.toLowerCase(Locale.ROOT));
                return Outcome.ACCEPTED;
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                return Outcome.STORAGE_ERROR;
            } catch (java.util.concurrent.ExecutionException | IOException failure) {
                return Outcome.STORAGE_ERROR;
            }
        }
    }

    /** A missing old password is permitted only for a new account or a console-approved reset. */
    public Pending start(String name, String address, Accounts.Entry before, String old, String replacement,
            boolean approvedReset) {
        if (!Accounts.name(name) || before != accounts.find(name) || before != null && before.locked
                || before != null && !before.name.equals(name)
                || before != null && old == null && !approvedReset || before == null && old != null
                || old == null && replacement == null || old != null && !valid(old)
                || replacement != null && !valid(replacement)
                || !attempt(name, address, System.nanoTime() / 1000000000L)) return null;
        char[] current = old == null ? null : old.toCharArray();
        char[] next = replacement == null ? null : replacement.toCharArray();
        try {
            return new Pending(name, before, next != null, workers.submit(() -> {
                try {
                    if (current != null && !Password.verify(current, before.hash)) return null;
                    return next == null ? before.hash : Password.create(next);
                } finally {
                    wipe(current);
                    wipe(next);
                }
            }));
        } catch (RejectedExecutionException busy) {
            wipe(current);
            wipe(next);
            return null;
        }
    }

    public static boolean valid(String password) {
        return password != null && password.length() >= 12 && password.length() <= 40
                && !password.matches("(?s).*[\\p{Cntrl}\\s].*");
    }

    private static void wipe(char[] secret) { if (secret != null) Arrays.fill(secret, '\0'); }
    public void close() { workers.shutdown(); }
}
