package lazuria.multiplayer.auth;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.UUID;

public final class AccountTests {
    private AccountTests() { }

    private static void check(boolean condition) { if (!condition) throw new AssertionError(); }
    private static String secret() { return UUID.randomUUID().toString(); }

    private static Path fresh() throws Exception {
        Path file = Files.createTempDirectory("lazuria-account-test").resolve("accounts.txt");
        Files.write(file, Arrays.asList("lazuria-accounts-v1"), StandardCharsets.US_ASCII);
        return file;
    }

    private static PasswordChecks.Outcome await(PasswordChecks.Pending p) throws Exception {
        long end = System.nanoTime() + 10000000000L;
        PasswordChecks.Outcome result;
        do {
            result = p.finish();
            if (result != PasswordChecks.Outcome.WAITING) return result;
            Thread.sleep(5);
        } while (System.nanoTime() < end);
        throw new AssertionError("password job timed out");
    }

    public static void testVerifierAndCanonicalIdentity() throws Exception {
        String password = secret();
        Path file = fresh();
        Accounts db = new Accounts(file);
        String first = Password.create(password.toCharArray());
        String second = Password.create(password.toCharArray());
        check(!first.equals(second));
        check(Password.verify(password.toCharArray(), first));
        check(!Password.verify(secret().toCharArray(), second));
        check(db.replace(null, "Alex", false, first));
        check(!db.replace(null, "aLEX", false, second));
        check(!new String(Files.readAllBytes(file), StandardCharsets.US_ASCII).contains(password));
        check(new Accounts(file).find("alex").name.equals("Alex"));
        check(!Accounts.name("../A") && !Accounts.name("Æ") && !Accounts.name("a b"));
        check(!PasswordChecks.valid("short") && !PasswordChecks.valid("too many spaces"));
    }

    public static void testLoginLimitSurvivesConnectionsAndExpires() throws Exception {
        try (PasswordChecks checks = new PasswordChecks(new Accounts(fresh()))) {
            for (int n = 0; n < 5; n++) check(checks.attempt("Alex", "local", 10));
            check(!checks.attempt("alex", "other", 69));
            check(checks.attempt("alex", "local", 70));
            for (int n = 1; n < 20; n++) check(checks.attempt("Player" + n, "local", 75));
            check(!checks.attempt("Steve", "local", 110));
            check(checks.attempt("Steve", "local", 135));
        }
    }

    public static void testOnlyOneRegistrationAndSingleUseResult() throws Exception {
        Accounts db = new Accounts(fresh());
        try (PasswordChecks checks = new PasswordChecks(db)) {
            PasswordChecks.Pending first = checks.start("Alex", "a", null, null, secret(), false);
            PasswordChecks.Pending second = checks.start("ALEX", "b", null, null, secret(), false);
            check(await(first) == PasswordChecks.Outcome.ACCEPTED);
            check(first.finish() == PasswordChecks.Outcome.STALE);
            check(await(second) == PasswordChecks.Outcome.STALE);
            check(db.size() == 1);
            check(checks.start("Alex", "a", db.find("alex"), null, secret(), false) == null);
        }
    }

    public static void testResetAndLockInvalidatePendingResults() throws Exception {
        Path path = fresh();
        Accounts db = new Accounts(path);
        String original = secret(), replacement = secret();
        db.replace(null, "Alex", false, Password.create(original.toCharArray()));
        try (PasswordChecks checks = new PasswordChecks(db)) {
            PasswordChecks.Pending login = checks.start("Alex", "a", db.find("Alex"), original, null, false);
            db.setLocked(db.find("Alex"), true);
            check(await(login) == PasswordChecks.Outcome.STALE);
            check(new Accounts(path).find("Alex").locked);
            check(checks.start("Alex", "a", db.find("Alex"), original, null, false) == null);
            db.setLocked(db.find("Alex"), false);
            check(await(checks.start("Alex", "a", db.find("Alex"), null, replacement, true))
                    == PasswordChecks.Outcome.ACCEPTED);
            check(await(checks.start("Alex", "a", db.find("Alex"), original, null, false))
                    == PasswordChecks.Outcome.REFUSED);
            check(await(checks.start("Alex", "a", db.find("Alex"), replacement, null, false))
                    == PasswordChecks.Outcome.ACCEPTED);
        }
    }

    public static void testReservationsFromExistingData() throws Exception {
        Path root = Files.createTempDirectory("lazuria-reserved");
        Path players = Files.createDirectories(root.resolve("players"));
        Files.createFile(players.resolve("Alex.dat"));
        Files.write(root.resolve("ops.txt"), Arrays.asList("Operator"));
        Files.write(root.resolve("permissions.properties"), Arrays.asList("Casey.claims.manage=true"));
        Files.write(Files.createDirectories(root.resolve("plugins/permissions")).resolve("roles.properties"),
                Arrays.asList("user.jo.roles=admin"));
        Files.write(Files.createDirectories(root.resolve("plugins/claims")).resolve("claims.properties"),
                Arrays.asList("0,1,2=Olga:deny:Sue,Sam"));
        Files.write(Files.createDirectories(root.resolve("plugins/essentials")).resolve("places.properties"),
                Arrays.asList("home.leo.main=0,5,64,16"));
        ReservedNames reserved = new ReservedNames(root, players);
        for (String s : new String[] {"JO", "Alex", "operator", "casey", "olga", "sue", "sam", "Leo"}) {
            check(reserved.contains(s));
        }
        check(!reserved.contains("NewPlayer"));
        check(reserved.canonical("aLeX").equals("Alex"));
    }

    public static void testBadOrMissingDatabaseRefused() throws Exception {
        Path path = fresh();
        Files.write(path, Arrays.asList("lazuria-accounts-v1", "Alex active bad-verifier"));
        try { new Accounts(path); throw new AssertionError(); }
        catch (java.io.IOException expected) { check(!expected.getMessage().contains("bad-verifier")); }
        Files.delete(path);
        try { new Accounts(path); throw new AssertionError(); }
        catch (java.io.IOException expected) { check(expected.getMessage().contains("Missing")); }
    }

    public static void testUnwritableStoreNeverAdmits() throws Exception {
        Path path = fresh();
        Accounts db = new Accounts(path);
        try (PasswordChecks checks = new PasswordChecks(db)) {
            Files.delete(path);
            Files.createDirectory(path);
            check(await(checks.start("Alex", "a", null, null, secret(), false)) == PasswordChecks.Outcome.STORAGE_ERROR);
            check(db.find("Alex") == null);
        }
    }
}
