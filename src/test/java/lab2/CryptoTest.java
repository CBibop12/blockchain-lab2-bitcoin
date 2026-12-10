package lab2;

import static lab2.TestRunner.assertEquals;
import static lab2.TestRunner.assertFalse;
import static lab2.TestRunner.assertThrows;
import static lab2.TestRunner.assertTrue;

import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.spec.ECPoint;

import lab2.TestRunner.Test;
import lab2.crypto.Base58;
import lab2.crypto.Hashing;
import lab2.crypto.Hex;
import lab2.crypto.Secp256k1;
import lab2.crypto.Wallet;

/** Геш-функції, Base58Check, арифметика secp256k1 та біткойн-адреси. */
public class CryptoTest {
    /** Приватний ключ із методичних вказівок (приклад з «Mastering Bitcoin»). */
    static final String MANUAL_KEY = "1E99423A4ED27608A15A2616A2B0E9E52CED330AC530EDCC32C8FFC6A526AEDD";

    private static byte[] utf8(String s) {
        return s.getBytes(StandardCharsets.UTF_8);
    }

    @Test("SHA-256: тестовий вектор FIPS 180-2 для \"abc\"")
    public void sha256Vector() {
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
                Hex.encode(Hashing.sha256(utf8("abc"))));
    }

    @Test("RIPEMD-160: офіційні тестові вектори (\"\", \"a\", \"abc\", \"message digest\", 1 млн 'a')")
    public void ripemd160Vectors() {
        assertEquals("9c1185a5c5e9fc54612808977ee8f548b2258d31", Hex.encode(Hashing.ripemd160(utf8(""))));
        assertEquals("0bdc9d2d256b3ee9daae347be6f4dc835a467ffe", Hex.encode(Hashing.ripemd160(utf8("a"))));
        assertEquals("8eb208f7e05d987a9b044a8e98c6b087f15a0bfc", Hex.encode(Hashing.ripemd160(utf8("abc"))));
        assertEquals("5d0689ef49d2fae572b881b123a85ffa21595f36",
                Hex.encode(Hashing.ripemd160(utf8("message digest"))));
        byte[] million = new byte[1_000_000];
        java.util.Arrays.fill(million, (byte) 'a');
        assertEquals("52783243c1697bdbe16d37f97f68f08325dc1528", Hex.encode(Hashing.ripemd160(million)));
    }

    @Test("Base58: кодування/декодування зі збереженням провідних нулів")
    public void base58RoundTrip() {
        byte[] data = Hex.decode("00000102030405ff");
        String encoded = Base58.encode(data);
        assertTrue(encoded.startsWith("11"), "провідні нульові байти мають кодуватися як '1'");
        assertEquals(Hex.encode(data), Hex.encode(Base58.decode(encoded)));
    }

    @Test("Base58Check: пошкоджена адреса відхиляється за контрольною сумою")
    public void base58CheckDetectsTypo() {
        String address = "1J7mdg5rbQyUHENYdx39WVWK7fsLpEoXZy";
        assertEquals(21, Base58.decodeChecked(address).length);
        assertThrows(IllegalArgumentException.class, () -> Base58.decodeChecked("1J7mdg5rbQyUHENYdx39WVWK7fsLpEoXZz"));
    }

    @Test("secp256k1: G лежить на кривій, n × G = O (точка на нескінченності)")
    public void curveBasics() {
        assertTrue(Secp256k1.isOnCurve(Secp256k1.G), "G має лежати на кривій");
        assertTrue(Secp256k1.multiply(Secp256k1.N, Secp256k1.G) == ECPoint.POINT_INFINITY, "n × G = O");
        ECPoint k2 = Secp256k1.multiply(BigInteger.valueOf(2), Secp256k1.G);
        assertEquals(Secp256k1.add(Secp256k1.G, Secp256k1.G), k2);
        assertTrue(Secp256k1.isOnCurve(k2), "2G має лежати на кривій");
    }

    @Test("Адреса для приватного ключа k = 1 збігається з відомою адресою")
    public void addressForKeyOne() {
        Wallet w = Wallet.fromPrivateKey("one", "01");
        assertEquals("0279be667ef9dcbbac55a06295ce870b07029bfcdb2dce28d959f2815b16f81798", w.getPublicKeyHex());
        assertEquals("1BgGZ9tcN4rm9KBzDn7KprQz87SZ26SAMH", w.getAddress());
    }

    @Test("Ключ із методички: K = k × G та адреса збігаються з еталонними значеннями")
    public void manualKeyAddress() {
        Wallet w = Wallet.fromPrivateKey("manual", MANUAL_KEY);
        assertEquals("03f028892bad7ed57d2fb57bf33081d5cfcf6f9ed3d3d7f159c2e2fff579dc341a", w.getPublicKeyHex());
        assertEquals("1J7mdg5rbQyUHENYdx39WVWK7fsLpEoXZy", w.getAddress());
        assertEquals(MANUAL_KEY.toLowerCase(), w.getPrivateKeyHex());
    }

    @Test("Нестисле представлення K дає «стару» адресу 1424C2F4…")
    public void uncompressedAddress() {
        ECPoint k = Secp256k1.publicPoint(new BigInteger(MANUAL_KEY, 16));
        byte[] payload = new byte[21];
        System.arraycopy(Hashing.hash160(Secp256k1.encodeUncompressed(k)), 0, payload, 1, 20);
        assertEquals("1424C2F4bC9JidNjjTUZCbUxv6Sa1Mt62x", Base58.encodeChecked(payload));
    }

    @Test("Згенерований гаманець: точка на кривій, коректна адреса P2PKH")
    public void generatedWallet() {
        Wallet w = Wallet.generate("random");
        assertTrue(w.getAddress().startsWith("1"), "адреса P2PKH починається з '1'");
        assertEquals(0, (int) Base58.decodeChecked(w.getAddress())[0]);
        // відкритий ключ, обчислений власною арифметикою, збігається з ключем JCA
        assertEquals(w.getPublicKeyHex(), Wallet.fromPrivateKey("copy", w.getPrivateKeyHex()).getPublicKeyHex());
    }

    @Test("Приватний ключ поза діапазоном [1; n−1] відхиляється")
    public void privateKeyRange() {
        assertThrows(IllegalArgumentException.class, () -> Secp256k1.publicPoint(BigInteger.ZERO));
        assertThrows(IllegalArgumentException.class, () -> Secp256k1.publicPoint(Secp256k1.N));
        assertFalse(Secp256k1.isOnCurve(new ECPoint(BigInteger.ONE, BigInteger.ONE)), "(1, 1) не на кривій");
    }
}
