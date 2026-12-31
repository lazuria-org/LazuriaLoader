package lazuria.tools.installer;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.AclEntry;
import java.nio.file.attribute.AclEntryPermission;
import java.nio.file.attribute.AclEntryType;
import java.nio.file.attribute.AclFileAttributeView;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Collections;
import java.util.EnumSet;

/** Stable password only for a newly approved managed profile. Manual stores stay under operator control. */
final class HostSecret {
    private static final String KEY = "LAZURIA_TLS_PASSWORD";

    private HostSecret() { }

    static boolean needsFile() {
        String configured = System.getenv(KEY);
        return configured == null || configured.isEmpty();
    }

    static void create(Path auth) throws IOException {
        if (!needsFile()) return;
        Path file = auth.resolve("acme.password");
        if (Files.exists(file, LinkOption.NOFOLLOW_LINKS)) {
            check(file);
            return;
        }
        Path temp = Files.createTempFile(auth, ".acme-secret-", ".tmp");
        try {
            restrict(temp);
            check(temp);
            byte[] random = new byte[32];
            new SecureRandom().nextBytes(random);
            Files.write(temp, Base64.getUrlEncoder().withoutPadding().encode(random), StandardOpenOption.WRITE);
            Files.move(temp, file);
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    static void restrict(Path temp) throws IOException {
        if (HostJava.windows()) {
            AclFileAttributeView acl = Files.getFileAttributeView(temp, AclFileAttributeView.class);
            if (acl == null) throw new IOException("Private files require ACL support.");
            acl.setAcl(Collections.singletonList(AclEntry.newBuilder().setType(AclEntryType.ALLOW)
                    .setPrincipal(acl.getOwner()).setPermissions(EnumSet.allOf(AclEntryPermission.class)).build()));
        } else {
            Files.setPosixFilePermissions(temp, PosixFilePermissions.fromString("rw-------"));
        }
    }

    private static void check(Path file) throws IOException {
        String error = "Restrict auth/acme.password to the server account or set " + KEY + ".";
        if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS) || Files.size(file) > 128) throw new IOException(error);
        if (HostJava.windows()) {
            AclFileAttributeView acl = Files.getFileAttributeView(file, AclFileAttributeView.class);
            if (acl == null) throw new IOException(error);
            for (AclEntry entry : acl.getAcl()) {
                if (entry.type() == AclEntryType.ALLOW && !entry.principal().equals(acl.getOwner())) throw new IOException(error);
            }
        } else if (!PosixFilePermissions.toString(Files.getPosixFilePermissions(file)).endsWith("------")) {
            throw new IOException(error);
        }
    }

    static ProcessBuilder game(ProcessBuilder process, Path dir) throws IOException {
        Path auth = dir.resolve("auth");
        Path file = auth.resolve("acme.password");
        if (needsFile() && Files.isRegularFile(auth.resolve("acme.properties")) && !Files.notExists(file)) {
            check(file);
            String password = new String(Files.readAllBytes(file), StandardCharsets.US_ASCII);
            if (!password.matches("[a-zA-Z0-9_-]{43}")) throw new IOException("Restore auth/acme.password from a backup.");
            process.environment().put(KEY, password);
        }
        return process;
    }
}
