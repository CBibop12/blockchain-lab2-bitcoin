package lab2.crypto;

import java.math.BigInteger;
import java.util.Arrays;

/** Кодування Base58 та Base58Check (формат біткойн-адрес). */
public final class Base58 {
    private static final String ALPHABET = "123456789ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz";
    private static final BigInteger BASE = BigInteger.valueOf(58);

    private Base58() {
    }

    public static String encode(byte[] input) {
        BigInteger value = new BigInteger(1, input);
        StringBuilder sb = new StringBuilder();
        while (value.signum() > 0) {
            BigInteger[] qr = value.divideAndRemainder(BASE);
            sb.append(ALPHABET.charAt(qr[1].intValue()));
            value = qr[0];
        }
        // кожен провідний нульовий байт кодується символом '1'
        for (int i = 0; i < input.length && input[i] == 0; i++) {
            sb.append('1');
        }
        return sb.reverse().toString();
    }

    public static byte[] decode(String input) {
        BigInteger value = BigInteger.ZERO;
        for (char c : input.toCharArray()) {
            int digit = ALPHABET.indexOf(c);
            if (digit < 0) {
                throw new IllegalArgumentException("Недопустимий символ Base58: " + c);
            }
            value = value.multiply(BASE).add(BigInteger.valueOf(digit));
        }
        byte[] bytes = value.toByteArray();
        if (bytes.length > 1 && bytes[0] == 0) {
            bytes = Arrays.copyOfRange(bytes, 1, bytes.length);
        }
        int zeros = 0;
        while (zeros < input.length() && input.charAt(zeros) == '1') {
            zeros++;
        }
        byte[] out = new byte[zeros + (value.signum() == 0 ? 0 : bytes.length)];
        System.arraycopy(bytes, 0, out, zeros, out.length - zeros);
        return out;
    }

    /** Base58Check: payload || перші 4 байти SHA256d(payload). */
    public static String encodeChecked(byte[] payload) {
        byte[] checksum = Arrays.copyOf(Hashing.sha256d(payload), 4);
        byte[] data = Arrays.copyOf(payload, payload.length + 4);
        System.arraycopy(checksum, 0, data, payload.length, 4);
        return encode(data);
    }

    /** Декодує Base58Check і перевіряє контрольну суму; повертає payload. */
    public static byte[] decodeChecked(String input) {
        byte[] data = decode(input);
        if (data.length < 5) {
            throw new IllegalArgumentException("Занадто короткий рядок Base58Check");
        }
        byte[] payload = Arrays.copyOf(data, data.length - 4);
        byte[] checksum = Arrays.copyOfRange(data, data.length - 4, data.length);
        if (!Arrays.equals(checksum, Arrays.copyOf(Hashing.sha256d(payload), 4))) {
            throw new IllegalArgumentException("Невірна контрольна сума Base58Check");
        }
        return payload;
    }
}
