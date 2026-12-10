package lab2.crypto;

import java.math.BigInteger;
import java.security.spec.ECPoint;

/**
 * Арифметика еліптичної кривої secp256k1: y² = x³ + 7 (mod p).
 * Використовується для обчислення відкритого ключа K = k × G із заданого
 * приватного ключа k (JCA вміє генерувати ключову пару, але не надає
 * публічного API для скалярного множення точки).
 */
public final class Secp256k1 {
    public static final BigInteger P = new BigInteger(
            "FFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFEFFFFFC2F", 16);
    /** Порядок підгрупи, яку породжує базова точка G. */
    public static final BigInteger N = new BigInteger(
            "FFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFEBAAEDCE6AF48A03BBFD25E8CD0364141", 16);
    public static final ECPoint G = new ECPoint(
            new BigInteger("79BE667EF9DCBBAC55A06295CE870B07029BFCDB2DCE28D959F2815B16F81798", 16),
            new BigInteger("483ADA7726A3C4655DA4FBFC0E1108A8FD17B448A68554199C47D08FFB10D4B8", 16));
    private static final BigInteger SEVEN = BigInteger.valueOf(7);

    private Secp256k1() {
    }

    public static boolean isOnCurve(ECPoint q) {
        if (q == ECPoint.POINT_INFINITY) {
            return true;
        }
        BigInteger x = q.getAffineX(), y = q.getAffineY();
        return y.pow(2).subtract(x.pow(3)).subtract(SEVEN).mod(P).signum() == 0;
    }

    public static ECPoint add(ECPoint a, ECPoint b) {
        if (a == ECPoint.POINT_INFINITY) {
            return b;
        }
        if (b == ECPoint.POINT_INFINITY) {
            return a;
        }
        BigInteger x1 = a.getAffineX(), y1 = a.getAffineY();
        BigInteger x2 = b.getAffineX(), y2 = b.getAffineY();
        BigInteger lambda;
        if (x1.equals(x2)) {
            if (y1.add(y2).mod(P).signum() == 0) {
                return ECPoint.POINT_INFINITY; // P + (−P) = O
            }
            // подвоєння точки: λ = 3x² / 2y
            lambda = x1.pow(2).multiply(BigInteger.valueOf(3))
                    .multiply(y1.shiftLeft(1).modInverse(P)).mod(P);
        } else {
            lambda = y2.subtract(y1).multiply(x2.subtract(x1).modInverse(P)).mod(P);
        }
        BigInteger x3 = lambda.pow(2).subtract(x1).subtract(x2).mod(P);
        BigInteger y3 = lambda.multiply(x1.subtract(x3)).subtract(y1).mod(P);
        return new ECPoint(x3, y3);
    }

    /** Скалярне множення k × Q методом «подвоєння та додавання». */
    public static ECPoint multiply(BigInteger k, ECPoint q) {
        ECPoint result = ECPoint.POINT_INFINITY;
        ECPoint addend = q;
        for (int i = 0; i < k.bitLength(); i++) {
            if (k.testBit(i)) {
                result = add(result, addend);
            }
            addend = add(addend, addend);
        }
        return result;
    }

    /** Відкритий ключ K = k × G. */
    public static ECPoint publicPoint(BigInteger privateKey) {
        if (privateKey.signum() <= 0 || privateKey.compareTo(N) >= 0) {
            throw new IllegalArgumentException("Приватний ключ має належати діапазону [1; n−1]");
        }
        return multiply(privateKey, G);
    }

    /** Стисле SEC-представлення точки: 0x02/0x03 (парність y) || x (32 байти). */
    public static byte[] encodeCompressed(ECPoint q) {
        byte[] out = new byte[33];
        out[0] = (byte) (q.getAffineY().testBit(0) ? 0x03 : 0x02);
        copy32(q.getAffineX(), out, 1);
        return out;
    }

    /** Нестисле SEC-представлення точки: 0x04 || x || y (65 байт). */
    public static byte[] encodeUncompressed(ECPoint q) {
        byte[] out = new byte[65];
        out[0] = 0x04;
        copy32(q.getAffineX(), out, 1);
        copy32(q.getAffineY(), out, 33);
        return out;
    }

    private static void copy32(BigInteger v, byte[] dst, int offset) {
        byte[] raw = v.toByteArray();
        int len = Math.min(raw.length, 32);
        System.arraycopy(raw, raw.length - len, dst, offset + 32 - len, len);
    }
}
