package lazuria.multiplayer.auth;

import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/** Versioned local password verifier. Passwords are never part of diagnostic messages. */
final class Password {
    private static final String PREFIX = "pbkdf2-sha256$600000$";
    private static final SecureRandom RANDOM = new SecureRandom();

    private Password() { }

    static String create(char[] password) throws GeneralSecurityException {
        byte[] salt = new byte[16];
        RANDOM.nextBytes(salt);
        return PREFIX + encode(salt) + "$" + encode(derive(password, salt));
    }

    static boolean verify(char[] password, String record) throws GeneralSecurityException {
        String[] fields = parts(record);
        byte[] computed = derive(password, decode(fields[0]));
        try {
            return MessageDigest.isEqual(computed, decode(fields[1]));
        } finally {
            Arrays.fill(computed, (byte) 0);
        }
    }

    static String[] parts(String record) {
        if (!record.startsWith(PREFIX)) throw new IllegalArgumentException("Unknown verifier");
        String[] fields = record.substring(PREFIX.length()).split("[$]", -1);
        if (fields.length != 2 || decode(fields[0]).length != 16 || decode(fields[1]).length != 32) {
            throw new IllegalArgumentException("Invalid verifier");
        }
        return fields;
    }

    private static String encode(byte[] bytes) { return Base64.getEncoder().encodeToString(bytes); }
    private static byte[] decode(String field) { return Base64.getDecoder().decode(field); }

    private static byte[] derive(char[] password, byte[] salt) throws GeneralSecurityException {
        PBEKeySpec spec = new PBEKeySpec(password, salt, 600000, 256);
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
        } finally {
            spec.clearPassword();
        }
    }
}
