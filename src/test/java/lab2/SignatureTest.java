package lab2;

import static lab2.TestRunner.assertEquals;
import static lab2.TestRunner.assertFalse;
import static lab2.TestRunner.assertTrue;

import lab2.TestRunner.Test;
import lab2.crypto.SignedMessage;
import lab2.crypto.Wallet;

/** Цифровий підпис ECDSA у форматі JSON із методичних вказівок. */
public class SignatureTest {
    private final Wallet alice = Wallet.generate("Alice");
    private final Wallet bob = Wallet.generate("Bob");

    @Test("Підписане повідомлення проходить перевірку")
    public void signAndVerify() {
        assertTrue(SignedMessage.sign(alice, "Hello").verify(), "підпис має бути дійсним");
    }

    @Test("JSON: серіалізація та відновлення зберігають дійсність підпису")
    public void jsonRoundTrip() {
        SignedMessage original = SignedMessage.sign(alice, "Привіт, блокчейн! \"лапки\"");
        SignedMessage restored = SignedMessage.fromJson(original.toJson());
        assertEquals(original.getMessage(), restored.getMessage());
        assertEquals("SHA256withECDSA", restored.getAlgorithm());
        assertTrue(restored.verify(), "відновлений підпис має бути дійсним");
    }

    @Test("Змінене повідомлення не проходить перевірку")
    public void tamperedMessage() {
        assertFalse(SignedMessage.sign(alice, "Pay Bob 1 BTC").withMessage("Pay Bob 9 BTC").verify(),
                "підпис не має підходити до зміненого повідомлення");
    }

    @Test("Підпис, перевірений чужим відкритим ключем, недійсний")
    public void wrongPublicKey() {
        SignedMessage m = SignedMessage.sign(alice, "Hello");
        SignedMessage forged = new SignedMessage(bob.getPublicKeyBase64(), m.getMessage(), m.getSignature(), m.getAlgorithm());
        assertFalse(forged.verify(), "підпис Alice не має перевірятися ключем Bob");
    }

    @Test("Пошкоджений підпис або невідомий алгоритм — перевірка не проходить")
    public void corruptedSignature() {
        SignedMessage m = SignedMessage.sign(alice, "Hello");
        assertFalse(new SignedMessage(m.getPublicKey(), m.getMessage(), "AAAA", m.getAlgorithm()).verify(),
                "пошкоджений DER-підпис");
        assertFalse(new SignedMessage(m.getPublicKey(), m.getMessage(), m.getSignature(), "MD5withRSA").verify(),
                "алгоритм не відповідає");
    }

    @Test("ECDSA — рандомізований підпис: два підписи одного тексту різні, обидва дійсні")
    public void randomizedSignatures() {
        SignedMessage a = SignedMessage.sign(alice, "same");
        SignedMessage b = SignedMessage.sign(alice, "same");
        assertFalse(a.getSignature().equals(b.getSignature()), "підписи мають відрізнятися");
        assertTrue(a.verify() && b.verify(), "обидва підписи дійсні");
    }
}
