package lab2;

import static lab2.TestRunner.assertEquals;
import static lab2.TestRunner.assertFalse;
import static lab2.TestRunner.assertTrue;

import java.io.IOException;
import java.util.List;

import lab2.TestRunner.Test;
import lab2.bitcoin.RawTransaction;
import lab2.bitcoin.Script;
import lab2.crypto.Base58;
import lab2.crypto.Hashing;
import lab2.crypto.Hex;

/** Розбір реальної транзакції Bitcoin c5908e04… з блоку №900 000. */
public class RawTransactionTest {
    private RawTransaction tx() throws IOException {
        return RawTransaction.fromHex(Main.readResource("/real_tx.hex"));
    }

    @Test("Реальна транзакція: txid = SHA256d(серіалізація) збігається з експлорером")
    public void txidMatches() throws IOException {
        RawTransaction tx = tx();
        assertEquals(Main.REAL_TXID, tx.txid());
        assertFalse(tx.isSegwit(), "транзакція legacy, без witness");
        assertEquals(417, tx.size());
        assertEquals(1668, tx.weight());
    }

    @Test("Структура: version 2, 1 вхід, 8 виходів, locktime 0, комісія 3440 сатоші")
    public void structure() throws IOException {
        RawTransaction tx = tx();
        assertEquals(2, tx.getVersion());
        assertEquals(1, tx.getInputs().size());
        assertEquals(8, tx.getOutputs().size());
        assertEquals(0L, tx.getLocktime());
        RawTransaction.Input in = tx.getInputs().get(0);
        assertEquals("0b027a1d8e16f279eb2bce977536db83e5e0570145921262ad7c21f5524eaad6", in.prevTxid);
        assertEquals(5L, in.prevVout);
        assertEquals(0xFFFFFFFFL, in.sequence);
        assertEquals(3440L, Main.REAL_PREVOUT_VALUE - tx.totalOutput());
    }

    @Test("P2PKH: HASH160 відкритого ключа зі scriptSig дає адресу витрачуваного виходу")
    public void p2pkhUnlocking() throws IOException {
        List<byte[]> pushes = tx().getInputs().get(0).pushes();
        assertEquals(2, pushes.size());
        byte[] sig = pushes.get(0), pubKey = pushes.get(1);
        assertEquals(0x30, sig[0] & 0xFF); // DER SEQUENCE
        assertEquals(0x01, sig[sig.length - 1] & 0xFF); // SIGHASH_ALL
        assertEquals(33, pubKey.length);
        byte[] payload = new byte[21];
        System.arraycopy(Hashing.hash160(pubKey), 0, payload, 1, 20);
        assertEquals(Main.REAL_PREVOUT_ADDRESS, Base58.encodeChecked(payload));
    }

    @Test("Типи скриптів виходів розпізнаються; адреси P2PKH відновлюються")
    public void outputScripts() throws IOException {
        RawTransaction tx = tx();
        assertEquals("P2WPKH", tx.getOutputs().get(0).type());
        assertEquals("P2PKH", tx.getOutputs().get(1).type());
        assertEquals("1Ep9h83bhzyjoRiCkG7e45bHRD3ApZh4QS", tx.getOutputs().get(1).address());
        assertEquals("P2PKH", Script.type(Hex.decode("76a9146884b63e3e487606b9800b26f0d3bc2548cf24d188ac")));
        assertTrue(Script.disassemble(Hex.decode("76a9146884b63e3e487606b9800b26f0d3bc2548cf24d188ac"))
                .startsWith("OP_DUP OP_HASH160 PUSH(20)"), "дизасемблювання P2PKH");
    }
}
