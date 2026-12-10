package lab2.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import lab2.crypto.Wallet;
import lab2.util.Btc;

/**
 * Ланцюг блоків. Кожен наступний блок посилається на геш заголовка попереднього
 * (prevHash). Перед додаванням блок повністю верифікується, а транзакції
 * перевіряються на достатність коштів відправника.
 */
public class Blockchain {
    public static final int BLOCK_VERSION = 0x20000000;
    public static final long BLOCK_REWARD = 50 * Btc.COIN;

    private final List<Block> blocks = new ArrayList<>();
    private final long difficultyTarget;

    /** Створює ланцюг із генезис-блоком, винагороду за який отримує genesisMiner. */
    public Blockchain(long difficultyTarget, Wallet genesisMiner) {
        this.difficultyTarget = difficultyTarget;
        Block genesis = new Block(0, BLOCK_VERSION, Block.ZERO_HASH, difficultyTarget,
                Collections.singletonList(Transaction.coinbase(genesisMiner.getAddress(), BLOCK_REWARD, 0)));
        genesis.mine();
        genesis.sign(genesisMiner);
        blocks.add(genesis);
    }

    /**
     * Формує блок із заданих транзакцій: додає coinbase (винагорода + комісії),
     * виконує майнінг, підписує блок ключем майнера і додає до ланцюга.
     */
    public Block mineBlock(List<Transaction> transactions, Wallet miner) {
        long fees = 0;
        for (Transaction tx : transactions) {
            fees += tx.getFee();
        }
        List<Transaction> txs = new ArrayList<>();
        txs.add(Transaction.coinbase(miner.getAddress(), BLOCK_REWARD + fees, size()));
        txs.addAll(transactions);
        Block block = new Block(size(), BLOCK_VERSION, getLatestBlock().getHash(), difficultyTarget, txs);
        block.mine();
        block.sign(miner);
        addBlock(block);
        return block;
    }

    /** Додає блок після перевірки зв'язку з попереднім блоком, складності, валідності та балансів. */
    public void addBlock(Block block) {
        Block last = getLatestBlock();
        if (!last.getHash().equals(block.getPrevHash())) {
            throw new IllegalArgumentException("prevHash блоку не збігається з гешем останнього блоку ланцюга");
        }
        if (block.getHeight() != size()) {
            throw new IllegalArgumentException("Невірна висота блоку: " + block.getHeight());
        }
        if (block.getDifficultyTarget() != difficultyTarget) {
            throw new IllegalArgumentException("Складність блоку не відповідає складності мережі");
        }
        List<String> errors = block.validate();
        if (!errors.isEmpty()) {
            throw new IllegalArgumentException("Блок недійсний: " + errors);
        }
        Map<String, Long> balances = getBalances();
        Set<String> known = knownTxHashes();
        errors = applyBlock(block, balances, known);
        if (!errors.isEmpty()) {
            throw new IllegalArgumentException("Блок недійсний: " + errors);
        }
        blocks.add(block);
    }

    /**
     * Застосовує транзакції блоку до балансів. Перевіряє достатність коштів,
     * відсутність повторних транзакцій і розмір винагороди в coinbase.
     */
    private static List<String> applyBlock(Block block, Map<String, Long> balances, Set<String> known) {
        List<String> errors = new ArrayList<>();
        String id = "блок #" + block.getHeight();
        for (Transaction tx : block.getTransactions()) {
            if (!known.add(tx.getTxHash())) {
                errors.add(id + ": повторна транзакція " + Transaction.shortHash(tx.getTxHash()));
                continue;
            }
            if (tx.isCoinbase()) {
                if (tx.getAmount() > BLOCK_REWARD + block.getTotalFees()) {
                    errors.add(id + ": coinbase перевищує винагороду + комісії");
                }
            } else {
                long spend = tx.getAmount() + tx.getFee();
                long balance = balances.getOrDefault(tx.getInputAddress(), 0L);
                if (balance < spend) {
                    errors.add(id + ": недостатньо коштів на " + tx.getInputAddress()
                            + " (баланс " + Btc.format(balance) + ", потрібно " + Btc.format(spend) + ")");
                    continue;
                }
                balances.put(tx.getInputAddress(), balance - spend);
            }
            for (TxOutput o : tx.getOutputs()) {
                balances.merge(o.getAddress(), o.getAmount(), Long::sum);
            }
        }
        return errors;
    }

    /** Повна перевірка ланцюга; повертає список порушень (порожній — ланцюг коректний). */
    public List<String> validateChain() {
        List<String> errors = new ArrayList<>();
        Map<String, Long> balances = new HashMap<>();
        Set<String> known = new HashSet<>();
        for (int i = 0; i < blocks.size(); i++) {
            Block b = blocks.get(i);
            String expectedPrev = i == 0 ? Block.ZERO_HASH : blocks.get(i - 1).getHash();
            if (!expectedPrev.equals(b.getPrevHash())) {
                errors.add("блок #" + i + ": prevHash не збігається з гешем блоку #" + (i - 1));
            }
            if (b.getHeight() != i) {
                errors.add("блок #" + i + ": невірна висота");
            }
            errors.addAll(b.validate());
            errors.addAll(applyBlock(b, balances, known));
        }
        return errors;
    }

    public boolean isChainValid() {
        return validateChain().isEmpty();
    }

    /** Баланс — похідна величина: обчислюється переглядом усіх транзакцій ланцюга. */
    public Map<String, Long> getBalances() {
        Map<String, Long> balances = new HashMap<>();
        Set<String> known = new HashSet<>();
        for (Block b : blocks) {
            applyBlock(b, balances, known);
        }
        return balances;
    }

    public long getBalance(String address) {
        return getBalances().getOrDefault(address, 0L);
    }

    private Set<String> knownTxHashes() {
        Set<String> set = new HashSet<>();
        for (Block b : blocks) {
            for (Transaction tx : b.getTransactions()) {
                set.add(tx.getTxHash());
            }
        }
        return set;
    }

    public Block getLatestBlock() {
        return blocks.get(blocks.size() - 1);
    }

    public Block getBlock(int height) {
        return blocks.get(height);
    }

    public Block getBlockByHash(String hash) {
        for (Block b : blocks) {
            if (b.getHash().equals(hash)) {
                return b;
            }
        }
        return null;
    }

    public List<Block> getBlocks() {
        return Collections.unmodifiableList(blocks);
    }

    public int size() {
        return blocks.size();
    }

    public long getDifficultyTarget() {
        return difficultyTarget;
    }

    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder("Blockchain{blocks=" + size()
                + ", difficultyTarget=0x" + String.format("%08x", difficultyTarget) + "}");
        for (Block b : blocks) {
            sb.append("\n  #").append(b.getHeight()).append(' ').append(b.getHash())
                    .append(" ← ").append(Transaction.shortHash(b.getPrevHash()))
                    .append(" (tx: ").append(b.getTransactions().size()).append(')');
        }
        return sb.toString();
    }
}
