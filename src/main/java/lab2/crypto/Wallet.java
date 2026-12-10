package lab2.crypto;

import java.math.BigInteger;
import java.security.AlgorithmParameters;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.SecureRandom;
import java.security.Signature;
import java.security.interfaces.ECPrivateKey;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECGenParameterSpec;
import java.security.spec.ECParameterSpec;
import java.security.spec.ECPoint;
import java.security.spec.ECPrivateKeySpec;
import java.security.spec.ECPublicKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;

/**
 * Біткойн-гаманець з однією парою ключів (k, K) на кривій secp256k1.
 * Генерація ключів і цифровий підпис ECDSA виконуються засобами
 * Java Cryptography Architecture (KeyPairGenerator, Signature).
 */
public class Wallet {
    public static final String CURVE = "secp256k1";
    public static final String SIGNATURE_ALGORITHM = "SHA256withECDSA";
    /** Префікс версії адреси P2PKH в основній мережі Bitcoin. */
    private static final byte MAINNET_P2PKH = 0x00;

    private final String name;
    private final PrivateKey privateKey;
    private final PublicKey publicKey;
    private final String address;

    private Wallet(String name, PrivateKey privateKey, PublicKey publicKey) {
        this.name = name;
        this.privateKey = privateKey;
        this.publicKey = publicKey;
        this.address = addressOf(publicKey);
    }

    /** Створює гаманець із випадковою ключовою парою. */
    public static Wallet generate(String name) {
        try {
            KeyPairGenerator g = KeyPairGenerator.getInstance("EC");
            g.initialize(new ECGenParameterSpec(CURVE), new SecureRandom());
            KeyPair keyPair = g.generateKeyPair();
            return new Wallet(name, keyPair.getPrivate(), keyPair.getPublic());
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(unsupportedCurveHint(), e);
        }
    }

    /** Відновлює гаманець із приватного ключа k (hex); K = k × G обчислюється на кривій. */
    public static Wallet fromPrivateKey(String name, String privateKeyHex) {
        try {
            BigInteger k = new BigInteger(privateKeyHex, 16);
            ECPoint point = Secp256k1.publicPoint(k);
            ECParameterSpec params = curveParameters();
            KeyFactory kf = KeyFactory.getInstance("EC");
            PrivateKey priv = kf.generatePrivate(new ECPrivateKeySpec(k, params));
            PublicKey pub = kf.generatePublic(new ECPublicKeySpec(point, params));
            return new Wallet(name, priv, pub);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(unsupportedCurveHint(), e);
        }
    }

    public static ECParameterSpec curveParameters() throws GeneralSecurityException {
        AlgorithmParameters params = AlgorithmParameters.getInstance("EC");
        params.init(new ECGenParameterSpec(CURVE));
        return params.getParameterSpec(ECParameterSpec.class);
    }

    /** Адреса P2PKH: Base58Check(0x00 || RIPEMD160(SHA256(K))), K у стислому SEC-форматі. */
    public static String addressOf(PublicKey publicKey) {
        byte[] pubKeyHash = Hashing.hash160(compressedPublicKey(publicKey));
        byte[] payload = new byte[21];
        payload[0] = MAINNET_P2PKH;
        System.arraycopy(pubKeyHash, 0, payload, 1, 20);
        return Base58.encodeChecked(payload);
    }

    public static byte[] compressedPublicKey(PublicKey publicKey) {
        return Secp256k1.encodeCompressed(((ECPublicKey) publicKey).getW());
    }

    /** Підписує дані алгоритмом SHA256withECDSA; повертає підпис у DER-кодуванні. */
    public byte[] sign(byte[] data) {
        try {
            Signature ecdsaSign = Signature.getInstance(SIGNATURE_ALGORITHM);
            ecdsaSign.initSign(privateKey);
            ecdsaSign.update(data);
            return ecdsaSign.sign();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Не вдалося підписати дані", e);
        }
    }

    /** Перевіряє підпис ECDSA за відкритим ключем. */
    public static boolean verify(PublicKey publicKey, byte[] data, byte[] signature) {
        try {
            Signature ecdsaVerify = Signature.getInstance(SIGNATURE_ALGORITHM);
            ecdsaVerify.initVerify(publicKey);
            ecdsaVerify.update(data);
            return ecdsaVerify.verify(signature);
        } catch (GeneralSecurityException e) {
            return false; // пошкоджений підпис (некоректний DER) вважається недійсним
        }
    }

    /** Відкритий ключ у форматі X.509 (SubjectPublicKeyInfo), закодований Base64. */
    public String getPublicKeyBase64() {
        return Base64.getEncoder().encodeToString(publicKey.getEncoded());
    }

    public static PublicKey publicKeyFromBase64(String base64) {
        try {
            KeyFactory keyFactory = KeyFactory.getInstance("EC");
            return keyFactory.generatePublic(new X509EncodedKeySpec(Base64.getDecoder().decode(base64)));
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            throw new IllegalArgumentException("Некоректний відкритий ключ", e);
        }
    }

    public String getPrivateKeyHex() {
        String hex = ((ECPrivateKey) privateKey).getS().toString(16);
        StringBuilder sb = new StringBuilder();
        for (int i = hex.length(); i < 64; i++) {
            sb.append('0');
        }
        return sb.append(hex).toString();
    }

    public String getPublicKeyHex() {
        return Hex.encode(compressedPublicKey(publicKey));
    }

    public String getName() {
        return name;
    }

    public PublicKey getPublicKey() {
        return publicKey;
    }

    public String getAddress() {
        return address;
    }

    @Override
    public String toString() {
        return "Wallet{name='" + name + "', address=" + address + ", publicKey=" + getPublicKeyHex() + "}";
    }

    private static String unsupportedCurveHint() {
        return "Крива " + CURVE + " недоступна у провайдері EC цієї JVM ("
                + System.getProperty("java.version") + "). Стандартний провайдер SunEC "
                + "підтримує secp256k1 у JDK 8–15; запустіть програму на JDK 8–15.";
    }
}
