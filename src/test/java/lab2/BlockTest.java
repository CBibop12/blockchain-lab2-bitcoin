package lab2;

import static lab2.TestRunner.assertEquals;
import static lab2.TestRunner.assertFalse;
import static lab2.TestRunner.assertTrue;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import lab2.TestRunner.Test;
import lab2.core.Block;
import lab2.core.Transaction;
import lab2.crypto.Wallet;
import lab2.util.Btc;

/** Клас Block: геш заголовка, майнінг, корінь дерева Меркла, підпис. */
public class BlockTest {
    /** Легка складність для тестів: target = 0x000fffff00…, у середньому ~4 тис. гешів. */
    static final long EASY_BITS = 0x1f0fffffL;

    private final Wallet miner = Wallet.generate("Miner");
    private final Wallet alice = Wallet.generate("Alice");
    private final Wallet bob = Wallet.generate("Bob");

    private Block minedBlock() {
        Transaction tx1 = Transaction.transfer(alice.getAddress(), bob.getAddress(), Btc.toSatoshi("1"), 1_000);
        tx1.sign(alice);
        Transaction tx2 = Transaction.transfer(bob.getAddress(), alice.getAddress(), Btc.toSatoshi("0.5"), 1_000);
        tx2.sign(bob);
        List<Transaction> txs = Arrays.asList(Transaction.coinbase(miner.getAddress(), 50 * Btc.COIN + 2_000, 1), tx1, tx2);
        Block block = new Block(1, 0x20000000, Block.ZERO_HASH, EASY_BITS, txs);
        block.mine();
        block.sign(miner);
        return block;
    }

    @Test("Геш заголовка генезис-блоку Bitcoin обчислюється правильно")
    public void bitcoinGenesisHash() {
        Block genesis = new Block(1, Block.ZERO_HASH,
                "4a5e1e4baab89f3a32518a88c31bc87f618f76673e2cc77ab2127b7afdeda33b",
                1231006505L, 0x1d00ffffL, 2083236893L);
        assertEquals("000000000019d6689c085ae165831e934ff763ae46a2a6c172b3f1b60a8ce26f", genesis.getHash());
        assertTrue(genesis.verifyProofOfWork(), "геш ≤ target");
        assertEquals(1.0, genesis.getDifficulty());
    }

    @Test("Геш заголовка реального блоку №900 000 збігається з даними експлорерів")
    public void bitcoinBlock900000Hash() {
        Block b = new Block(0x20aba000, "0000000000000000000196400396be46d0816dc462df4c3450972f589f4d7d24",
                "0cfb54e522b07bd1a381adc774ec1851590ef4c3add83958135106534569f970",
                1749188499L, 0x17023774L, 2455752826L);
        assertEquals(80, b.serializeHeader().length);
        assertEquals("000000000000000000010538edbfd2d5b809a33dd83f284aeea41c6d0d96968a", b.getHash());
        assertTrue(b.verifyProofOfWork(), "геш ≤ target");
        assertTrue(Math.abs(b.getDifficulty() - 126982285146989.3) < 1, "difficulty = 126 982 285 146 989,3");
    }

    @Test("nBits → target: 0x1d00ffff та 0x17023774")
    public void bitsToTarget() {
        assertEquals(BigInteger.valueOf(0xffff).shiftLeft(208), Block.bitsToTarget(0x1d00ffffL));
        assertEquals(new BigInteger("0000000000000000000237740000000000000000000000000000000000000000", 16),
                Block.bitsToTarget(0x17023774L));
    }

    @Test("Майнінг: знайдений геш ≤ target, блок повністю дійсний")
    public void miningAndValidation() {
        Block block = minedBlock();
        assertTrue(block.getHash().startsWith("000"), "геш має починатися з нулів");
        assertTrue(block.verifyHash(), "геш заголовка");
        assertTrue(block.verifyProofOfWork(), "Proof-of-Work");
        assertTrue(block.verifyMerkleRoot(), "Merkle root");
        assertTrue(block.verifySignature(), "підпис майнера");
        assertTrue(block.validate().isEmpty(), "помилок немає: " + block.validate());
    }

    @Test("Зміна nonce або timestamp робить геш заголовка некоректним")
    public void tamperedHeader() {
        Block block = minedBlock();
        block.setNonce(block.getNonce() + 1);
        assertFalse(block.verifyHash(), "геш не відповідає зміненому nonce");
        Block other = minedBlock();
        other.setTimestamp(other.getTimestamp() - 3600);
        assertFalse(other.isValid(), "змінений timestamp");
    }

    @Test("Підміна транзакції в блоці: Merkle root не збігається")
    public void tamperedTransactions() {
        Block block = minedBlock();
        Transaction extra = Transaction.transfer(bob.getAddress(), alice.getAddress(), 1_000, 0);
        extra.sign(bob);
        List<Transaction> txs = new ArrayList<>(block.getTransactions());
        txs.set(2, extra);
        block.setTransactions(txs);
        assertFalse(block.verifyMerkleRoot(), "корінь має не збігатися");
        assertTrue(block.verifyHash(), "заголовок при цьому не змінювався");
    }

    @Test("Перебудова Merkle root після підміни: ламається геш заголовка і PoW")
    public void tamperedTransactionsWithNewRoot() {
        Block block = minedBlock();
        List<Transaction> txs = new ArrayList<>(block.getTransactions());
        txs.remove(2);
        block.setTransactions(txs);
        block.rebuildMerkleTree();
        assertTrue(block.verifyMerkleRoot(), "корінь перераховано");
        assertFalse(block.verifyHash(), "геш заголовка змінився");
    }

    @Test("Пошкоджений або чужий підпис блоку недійсний")
    public void tamperedSignature() {
        Block block = minedBlock();
        Block other = minedBlock();
        block.setSignature(other.getSignature());
        assertFalse(block.verifySignature(), "підпис іншого блоку");
        block.setSignature(null);
        assertFalse(block.isValid(), "блок без підпису");
    }

    @Test("Блок без coinbase на першій позиції недійсний")
    public void coinbaseFirst() {
        Transaction tx = Transaction.transfer(alice.getAddress(), bob.getAddress(), 1_000, 0);
        tx.sign(alice);
        Block block = new Block(1, 0x20000000, Block.ZERO_HASH, EASY_BITS, Arrays.asList(tx));
        block.mine();
        block.sign(miner);
        assertFalse(block.isValid(), "немає coinbase");
    }
}
