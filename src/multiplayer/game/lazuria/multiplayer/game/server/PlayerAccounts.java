package lazuria.multiplayer.game.server;

import java.io.IOException;
import java.util.Locale;
import lazuria.multiplayer.auth.Accounts;
import lazuria.multiplayer.auth.PasswordChecks;
import lazuria.multiplayer.auth.ReservedNames;
import lazuria.multiplayer.game.guest.Guest;

/** Only the local terminal can approve the very connection whose code its owner confirms out of band. */
public final class PlayerAccounts implements AutoCloseable {
    private final Host host;
    final Accounts store;
    final PasswordChecks checks;
    private final ReservedNames reserved;

    static PlayerAccounts open(Host host) {
        if (!host.settings.playerAuth) return null;
        try {
            return new PlayerAccounts(host);
        } catch (IOException failure) {
            throw new IllegalStateException("Cannot load Lazuria accounts. No logins allowed.", failure);
        }
    }

    private PlayerAccounts(Host host) throws IOException {
        this.host = host;
        store = new Accounts(host.settings.gameDir.resolve("auth/accounts.txt"));
        reserved = new ReservedNames(host.settings.gameDir, host.files.playerDirectory());
        checks = new PasswordChecks(store);
    }

    boolean requiresApproval(String name) {
        return !host.settings.openRegistration || host.lists.reserved(name) || reserved.contains(name)
                || host.plugins.reservesName(name);
    }

    void begin(Guest g, net.minecraft.network.packet.LoginPacket greeting) {
        Accounts.Entry account = store.find(g.name);
        if (account != null && account.locked) {
            g.kick("Conta bloqueada pelo administrador.");
            return;
        }
        g.name = account != null ? account.name : reserved.canonical(g.name);
        g.login.named(g.name);
        g.authentication = new PlayerLogin(this, g, account);
        WaitingRoom.open(g, greeting);
        g.authentication.prompt();
    }

    public boolean console(String command) {
        String[] words = command.trim().split("\\s+");
        if (!words[0].equalsIgnoreCase("auth")) return false;
        if (words.length < 3 || !Accounts.name(words[2])) {
            host.log("auth status|lock|unlock <player> or auth approve|reset <player> <connection-code>");
            return true;
        }
        String op = words[1].toLowerCase(Locale.ROOT), name = words[2];
        Accounts.Entry account = store.find(name);
        if (op.equals("status") && words.length == 3) {
            host.log(name + " | " + (account == null ? requiresApproval(name) ? "reserved" : "new"
                    : account.locked ? "locked" : "registered"));
        } else if (words.length == 4 && (op.equals("approve") || op.equals("reset"))) {
            boolean reset = op.equals("reset");
            for (Guest g : host.guests) {
                if (g.name.equals(name) && g.authentication != null && g.authentication.approve(words[3], reset)) {
                    host.log("Approved " + op + " for this connection of " + name);
                    return true;
                }
            }
            host.log("No matching pending connection. Check spelling, code and account status.");
        } else if (words.length == 3 && (op.equals("lock") || op.equals("unlock")) && account != null) {
            boolean lock = op.equals("lock");
            if (account.locked == lock) { host.log("Account status unchanged."); return true; }
            try {
                store.setLocked(account, lock);
                if (lock) for (Guest g : host.guests) {
                    if (g.name.equalsIgnoreCase(name) && !g.closed) g.kick("Conta bloqueada pelo administrador.");
                }
                host.log((lock ? "Locked " : "Unlocked ") + name);
            } catch (IOException failed) {
                host.log("Could not persist account status. Previous status retained.");
            }
        } else host.log("Check auth command and account status.");
        return true;
    }

    public void close() { checks.close(); }
}
