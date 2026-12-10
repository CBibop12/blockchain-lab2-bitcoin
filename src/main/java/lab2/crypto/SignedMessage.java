package lab2.crypto;

import java.nio.charset.StandardCharsets;
import java.security.PublicKey;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;

import lab2.util.Json;

/**
 * Підписане повідомлення у форматі JSON з методичних вказівок:
 * {"publicKey": ..., "message": ..., "signature": ..., "algorithm": "SHA256withECDSA"}.
 */
public class SignedMessage {
    private final String publicKey;
    private final String message;
    private final String signature;
    private final String algorithm;

    public SignedMessage(String publicKey, String message, String signature, String algorithm) {
        this.publicKey = publicKey;
        this.message = message;
        this.signature = signature;
        this.algorithm = algorithm;
    }

    /** Підписування: SHA256withECDSA над байтами повідомлення в UTF-8. */
    public static SignedMessage sign(Wallet wallet, String plaintext) {
        byte[] sig = wallet.sign(plaintext.getBytes(StandardCharsets.UTF_8));
        return new SignedMessage(wallet.getPublicKeyBase64(), plaintext,
                Base64.getEncoder().encodeToString(sig), Wallet.SIGNATURE_ALGORITHM);
    }

    /** Перевірка: відновлення відкритого ключа з X.509/Base64 і перевірка підпису. */
    public boolean verify() {
        if (!Wallet.SIGNATURE_ALGORITHM.equals(algorithm)) {
            return false;
        }
        try {
            PublicKey key = Wallet.publicKeyFromBase64(publicKey);
            return Wallet.verify(key, message.getBytes(StandardCharsets.UTF_8),
                    Base64.getDecoder().decode(signature));
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    public String toJson() {
        Map<String, Object> obj = new LinkedHashMap<>();
        obj.put("publicKey", publicKey);
        obj.put("message", message);
        obj.put("signature", signature);
        obj.put("algorithm", algorithm);
        return Json.write(obj);
    }

    public static SignedMessage fromJson(String json) {
        Map<String, Object> obj = Json.parseObject(json);
        return new SignedMessage((String) obj.get("publicKey"), (String) obj.get("message"),
                (String) obj.get("signature"), (String) obj.get("algorithm"));
    }

    /** Повертає копію з іншим текстом повідомлення (для демонстрації підробки). */
    public SignedMessage withMessage(String newMessage) {
        return new SignedMessage(publicKey, newMessage, signature, algorithm);
    }

    public String getPublicKey() {
        return publicKey;
    }

    public String getMessage() {
        return message;
    }

    public String getSignature() {
        return signature;
    }

    public String getAlgorithm() {
        return algorithm;
    }

    @Override
    public String toString() {
        return toJson();
    }
}
