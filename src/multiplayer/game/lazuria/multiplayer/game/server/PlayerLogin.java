package lazuria.multiplayer.game.server;

import java.security.SecureRandom;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import lazuria.multiplayer.auth.Accounts;
import lazuria.multiplayer.auth.PasswordChecks;
import lazuria.multiplayer.game.guest.Guest;
import lazuria.multiplayer.game.console.HostConsole;

/** Connection-local authorization. No successful result can be applied to a different socket. */
public final class PlayerLogin {
    private static final SecureRandom RANDOM = new SecureRandom();
    private final String code = String.format(Locale.ROOT, "%08d", RANDOM.nextInt(100000000));
    private final long began = System.nanoTime();
    private final PlayerAccounts owner;
    private final Guest guest;
    private Accounts.Entry observed;
    private PasswordChecks.Pending pending;
    private boolean approved, authenticated;
    private int ticks, failures;
    private long speakAt;

    PlayerLogin(PlayerAccounts owner, Guest guest, Accounts.Entry account) {
        this.owner = owner;
        this.guest = guest;
        observed = account;
    }

    public boolean timedOut() {
        return !authenticated && System.nanoTime() - began >= TimeUnit.SECONDS.toNanos(120);
    }

    private boolean live() {
        return !guest.closed && !guest.gone && !guest.quitting && !guest.loggedOut && !timedOut()
                && owner.store.find(guest.name) == observed;
    }

    boolean approve(String requested, boolean reset) {
        if (!live() || authenticated || approved || pending != null || reset != (observed != null)
                || !code.equals(requested)) return false;
        approved = true;
        prompt();
        return true;
    }

    void prompt() {
        if (approved || observed == null && !owner.requiresApproval(guest.name)) {
            say("Use /register <senha> <repita> | 12 a 40 caracteres, sem espacos.");
        } else if (observed != null) {
            say("Use /login <senha> | Para recuperar, informe ao administrador o codigo " + code);
        } else {
            say("Nome reservado. Informe ao administrador seu nome e o codigo " + code);
        }
    }

    private void say(String text) { WaitingRoom.say(guest, text); }

    /** Called before chat logging, plugin dispatch and mod commands, including after authentication. */
    public boolean chat(String message) {
        String[] args = message.trim().split("\\s+", 4);
        String cmd = args[0].toLowerCase(Locale.ROOT);
        if (authenticated && !cmd.matches("/?(login|register|changepassword)")) return false;
        if (!live() || pending != null || guest.host.ticks < speakAt) return true;
        speakAt = guest.host.ticks + 3;
        if (message.length() > 100 || !HostConsole.validChat(message.trim())) {
            say("Comando invalido.");
        } else if (authenticated) {
            if (!cmd.equals("/changepassword") || args.length != 3) say("Use /changepassword <atual> <nova>");
            else if (args[1].equals(args[2])) say("Escolha uma senha diferente.");
            else checkPassword(args[1], args[2]);
        } else if (cmd.equals("/login") && observed != null && !approved && args.length == 2) {
            checkPassword(args[1], null);
        } else if (cmd.equals("/register") && args.length == 3
                && (approved || observed == null && !owner.requiresApproval(guest.name))) {
            if (!args[1].equals(args[2])) say("As senhas nao coincidem.");
            else checkPassword(null, args[1]);
        } else prompt();
        return true;
    }

    private void checkPassword(String current, String next) {
        if (next != null && !PasswordChecks.valid(next)) {
            say("Use 12 a 40 caracteres sem espacos.");
            return;
        }
        if (current != null && !PasswordChecks.valid(current)) {
            wrongPassword();
            return;
        }
        pending = owner.checks.start(guest.name, guest.address, observed, current, next, approved);
        if (pending == null) say("Limite de tentativas. Aguarde um minuto.");
    }

    private void wrongPassword() {
        if (++failures >= 3 && !authenticated) guest.kick("Muitas tentativas. Tente novamente mais tarde.");
        else say("Senha incorreta.");
    }

    public void tick() {
        if (guest.closed || guest.quitting || guest.gone) return;
        if (!live()) {
            guest.kick("A conta mudou ou o prazo terminou. Reconecte.");
            return;
        }
        if (!authenticated) {
            if (++ticks % 80 == 0) WaitingRoom.center(guest);
            if (ticks % 300 == 0 && pending == null) prompt();
            guest.endTick();
        }
        if (pending == null) return;
        if (!authenticated) {
            if (observed == null && !approved && owner.requiresApproval(guest.name)) {
                pending = null;
                prompt();
                return;
            }
            String refusal = guest.host.logins.refusal(guest);
            if (refusal != null) {
                guest.kick(refusal);
                return;
            }
        }
        PasswordChecks.Outcome result = pending.finish();
        if (result == PasswordChecks.Outcome.WAITING) return;
        pending = null;
        speakAt = 0;
        switch (result) {
            case ACCEPTED:
                observed = owner.store.find(guest.name);
                if (authenticated) say("Senha alterada.");
                else {
                    authenticated = true;
                    approved = false;
                    guest.host.logins.enter(guest);
                    if (guest.playing()) say("Autenticacao concluida.");
                }
                break;
            case REFUSED:
                wrongPassword();
                break;
            default:
                if (authenticated) say("Nao foi possivel salvar a senha.");
                else guest.kick("Falha na autenticacao. Reconecte.");
        }
    }
}
