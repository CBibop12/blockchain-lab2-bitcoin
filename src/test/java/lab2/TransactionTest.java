package lab2;

import static lab2.TestRunner.assertEquals;
import static lab2.TestRunner.assertFalse;
import static lab2.TestRunner.assertThrows;
import static lab2.TestRunner.assertTrue;

import java.util.Arrays;

import lab2.TestRunner.Test;
import lab2.core.Transaction;
import lab2.core.TxOutput;
import lab2.crypto.Wallet;
import lab2.util.Btc;

/** Клас Transaction: геш-значення та цифровий підпис. */
public class TransactionTest {
    private final Wallet alice = Wallet.generate("Alice");
    private final Wallet bob = Wallet.generate("Bob");
    private final Wallet carol = Wallet.generate("Carol");

    private Transaction signedTx() {
        Transaction tx = Transaction.transfer(alice.getAddress(), bob.getAddress(), Btc.toSatoshi("0.1"), 5_000);
        tx.sign(alice);
        return tx;
    }

    @Test("Підписана транзакція дійсна: геш і підпис коректні")
    public void validTransaction() {
        Transaction tx = signedTx();
        assertTrue(tx.verifyHash(), "геш має бути коректним");
        assertTrue(tx.verifySignature(), "підпис має бути коректним");
        assertTrue(tx.isValid(), "транзакція має бути дійсною");
        assertEquals(64, tx.getTxHash().length());
    }

    @Test("Транзакція з кількома виходами: amount = сума виходів")
    public void multipleOutputs() {
        Transaction tx = new Transaction(alice.getAddress(), Arrays.asList(
                new TxOutput(bob.getAddress(), Btc.toSatoshi("0.25")),
                new TxOutput(carol.getAddress(), Btc.toSatoshi("0.15"))), 1_000);
        tx.sign(alice);
        assertEquals(Btc.toSatoshi("0.40"), tx.getAmount());
        assertTrue(tx.isValid(), "транзакція з двома виходами дійсна");
    }

    @Test("Непідписана транзакція недійсна")
    public void unsignedTransaction() {
        Transaction tx = Transaction.transfer(alice.getAddress(), bob.getAddress(), 1_000, 0);
        assertTrue(tx.verifyHash(), "геш коректний");
        assertFalse(tx.verifySignature(), "підпис відсутній");
    }

    @Test("Зміна суми після підпису: геш перестає відповідати даним")
    public void tamperedAmount() {
        Transaction tx = signedTx();
        tx.getOutputs().get(0).setAmount(Btc.toSatoshi("10"));
        tx.setAmount(Btc.toSatoshi("10"));
        assertFalse(tx.verifyHash(), "геш не має збігатися");
        assertFalse(tx.isValid(), "транзакція недійсна");
    }

    @Test("Зміна отримувача з перерахунком гешу: підпис стає недійсним")
    public void tamperedRecipientWithRehash() {
        Transaction tx = signedTx();
        tx.getOutputs().get(0).setAddress(carol.getAddress());
        tx.setTxHash(tx.calculateHash());
        assertTrue(tx.verifyHash(), "геш перераховано");
        assertFalse(tx.verifySignature(), "підпис не відповідає новому гешу");
    }

    @Test("Підпис іншим ключем: відкритий ключ не відповідає адресі відправника")
    public void foreignKey() {
        assertThrows(IllegalArgumentException.class, () -> signedTxBy(bob));
        Transaction tx = signedTx();
        Transaction forged = Transaction.transfer(alice.getAddress(), carol.getAddress(), 1_000, 0);
        forged.setSenderPublicKey(bob.getPublicKeyBase64());
        forged.setTxHash(forged.calculateHash());
        forged.setSignature(tx.getSignature());
        assertFalse(forged.verifySignature(), "ключ Bob не відповідає адресі Alice");
    }

    private void signedTxBy(Wallet w) {
        Transaction.transfer(alice.getAddress(), bob.getAddress(), 1_000, 0).sign(w);
    }

    @Test("Coinbase дійсна без підпису; coinbase з підписом — недійсна")
    public void coinbase() {
        Transaction cb = Transaction.coinbase(alice.getAddress(), 50 * Btc.COIN, 1);
        assertTrue(cb.isCoinbase() && cb.isValid(), "coinbase дійсна");
        assertThrows(IllegalStateException.class, () -> cb.sign(alice));
        cb.setSignature("AAAA");
        assertFalse(cb.isValid(), "coinbase не може мати підпису");
    }

    @Test("Від'ємна або нульова сума виходу — транзакція недійсна")
    public void nonPositiveOutput() {
        Transaction tx = Transaction.transfer(alice.getAddress(), bob.getAddress(), 0, 0);
        tx.sign(alice);
        assertFalse(tx.isValid(), "нульовий вихід недопустимий");
    }
}
