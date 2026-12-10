package lab2;

import static lab2.TestRunner.assertEquals;
import static lab2.TestRunner.assertFalse;
import static lab2.TestRunner.assertThrows;
import static lab2.TestRunner.assertTrue;

import java.util.Arrays;
import java.util.Collections;

import lab2.TestRunner.Test;
import lab2.core.Block;
import lab2.core.Blockchain;
import lab2.core.Transaction;
import lab2.crypto.Wallet;
import lab2.util.Btc;

/** Клас Blockchain: додавання блоків, зв'язок prevHash, баланси, виявлення підробок. */
public class BlockchainTest {
    private final Wallet miner = Wallet.generate("Miner");
    private final Wallet alice = Wallet.generate("Alice");
    private final Wallet bob = Wallet.generate("Bob");

    private Transaction pay(Wallet from, Wallet to, String btc, long fee) {
        Transaction tx = Transaction.transfer(from.getAddress(), to.getAddress(), Btc.toSatoshi(btc), fee);
        tx.sign(from);
        return tx;
    }

    /** Ланцюг із 3 блоків: генезис (50 BTC майнеру), переказ Alice, переказ Bob. */
    private Blockchain chain() {
        Blockchain bc = new Blockchain(BlockTest.EASY_BITS, miner);
        bc.mineBlock(Collections.singletonList(pay(miner, alice, "10", 10_000)), miner);
        bc.mineBlock(Arrays.asList(pay(alice, bob, "3", 5_000), pay(alice, bob, "1", 5_000)), miner);
        return bc;
    }

    @Test("Ланцюг: генезис + 2 блоки, кожен посилається на геш попереднього")
    public void linkedBlocks() {
        Blockchain bc = chain();
        assertEquals(3, bc.size());
        assertEquals(Block.ZERO_HASH, bc.getBlock(0).getPrevHash());
        for (int i = 1; i < bc.size(); i++) {
            assertEquals(bc.getBlock(i - 1).getHash(), bc.getBlock(i).getPrevHash());
        }
        assertEquals(bc.getBlock(2), bc.getLatestBlock());
        assertEquals(bc.getBlock(1), bc.getBlockByHash(bc.getBlock(1).getHash()));
        assertTrue(bc.isChainValid(), "ланцюг коректний: " + bc.validateChain());
    }

    @Test("Баланси обчислюються з транзакцій; комісії отримує майнер")
    public void balances() {
        Blockchain bc = chain();
        assertEquals(Btc.toSatoshi("5.9999"), bc.getBalance(alice.getAddress())); // 10 − 3 − 1 − 2 × 0.00005
        assertEquals(Btc.toSatoshi("4"), bc.getBalance(bob.getAddress()));
        // 3 × 50 BTC винагороди − 10 BTC переказу − 0.0001 комісії + 0.0002 комісій як майнер
        assertEquals(Btc.toSatoshi("140.0001"), bc.getBalance(miner.getAddress()));
    }

    @Test("Переказ, що перевищує баланс, відхиляється")
    public void overspendRejected() {
        Blockchain bc = chain();
        assertThrows(IllegalArgumentException.class,
                () -> bc.mineBlock(Collections.singletonList(pay(bob, alice, "100", 0)), miner));
        assertEquals(3, bc.size());
    }

    @Test("Повторне включення тієї самої транзакції відхиляється")
    public void replayRejected() {
        Blockchain bc = chain();
        Transaction old = bc.getBlock(2).getTransactions().get(1);
        assertThrows(IllegalArgumentException.class,
                () -> bc.mineBlock(Collections.singletonList(old), miner));
    }

    @Test("Блок з невірним prevHash або непідписаною транзакцією не додається")
    public void invalidBlockRejected() {
        Blockchain bc = chain();
        Block orphan = new Block(bc.size(), Blockchain.BLOCK_VERSION, Block.ZERO_HASH, BlockTest.EASY_BITS,
                Collections.singletonList(Transaction.coinbase(miner.getAddress(), Blockchain.BLOCK_REWARD, bc.size())));
        orphan.mine();
        orphan.sign(miner);
        assertThrows(IllegalArgumentException.class, () -> bc.addBlock(orphan));

        Transaction unsigned = Transaction.transfer(alice.getAddress(), bob.getAddress(), 1_000, 0);
        assertThrows(IllegalArgumentException.class,
                () -> bc.mineBlock(Collections.singletonList(unsigned), miner));
        assertEquals(3, bc.size());
    }

    @Test("Підробка транзакції в середині ланцюга виявляється")
    public void tamperedHistoryDetected() {
        Blockchain bc = chain();
        Transaction tx = bc.getBlock(1).getTransactions().get(1);
        tx.getOutputs().get(0).setAmount(Btc.toSatoshi("40"));
        tx.setAmount(Btc.toSatoshi("40"));
        assertFalse(bc.isChainValid(), "ланцюг має стати недійсним");
    }

    @Test("Перемайнений змінений блок розриває зв'язок із наступним блоком")
    public void reminedBlockBreaksLink() {
        Blockchain bc = chain();
        Block b1 = bc.getBlock(1);
        b1.setTimestamp(b1.getTimestamp() + 1);
        b1.mine();
        b1.sign(miner);
        assertTrue(b1.isValid(), "сам блок знову дійсний");
        assertFalse(bc.isChainValid(), "але prevHash блоку #2 вже не збігається");
    }
}
