package lab2.crypto;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/** Геш-функції, що використовуються в Bitcoin (на основі java.security.MessageDigest). */
public final class Hashing {
    private Hashing() {
    }

    public static byte[] sha256(byte[] data) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return digest.digest(data);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 недоступний у JCA", e);
        }
    }

    public static byte[] sha256(String text) {
        return sha256(text.getBytes(StandardCharsets.UTF_8));
    }

    /** Подвійний SHA-256: SHA256(SHA256(data)), як у Bitcoin для txid і хешу блоку. */
    public static byte[] sha256d(byte[] data) {
        return sha256(sha256(data));
    }

    public static byte[] ripemd160(byte[] data) {
        return Ripemd160.digest(data);
    }

    /** HASH160 = RIPEMD160(SHA256(data)) — використовується для адрес. */
    public static byte[] hash160(byte[] data) {
        return ripemd160(sha256(data));
    }
}
