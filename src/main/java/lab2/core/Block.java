package lab2.core;

import java.math.BigInteger;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.security.PublicKey;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.List;

import lab2.crypto.Hashing;
import lab2.crypto.Hex;
import lab2.crypto.Wallet;

/**
 * Блок: заголовок (version, prevHash, merkleRoot, timestamp, difficulty target у
 * компактному форматі nBits, nonce), транзакції у вигляді дерева Меркла та
 * цифровий підпис майнера.
 *
 * <p>Заголовок серіалізується у 80-байтний формат Bitcoin, а геш блоку
 * обчислюється як SHA256d(заголовок) і відображається у зворотному порядку
 * байтів. Завдяки цьому реалізація дає ті самі геші, що й реальні блоки Bitcoin.
 */
public class Block {
    public static final String ZERO_HASH =
            "0000000000000000000000000000000000000000000000000000000000000000";
    /** Target при difficulty = 1 (nBits = 0x1d00ffff, генезис-блок Bitcoin). */
    public static final BigInteger MAX_TARGET = bitsToTarget(0x1d00ffffL);
    private static final long UINT32_MAX = 0xFFFFFFFFL;

    private int height;
    private int version;
    private String prevHash;
    private String merkleRoot;
    private long timestamp;
    private long difficultyTarget;
    private long nonce;
    private List<Transaction> transactions;
    private MerkleTree merkleTree;
    private String hash;
    private String minerPublicKey;
    private String signature;

    /** Новий блок-кандидат: Merkle root будується з транзакцій, nonce = 0. */
    public Block(int height, int version, String prevHash, long difficultyTarget, List<Transaction> transactions) {
        this.height = height;
        this.version = version;
        this.prevHash = prevHash;
        this.timestamp = System.currentTimeMillis() / 1000;
        this.difficultyTarget = difficultyTarget;
        this.nonce = 0;
        setTransactions(transactions);
        rebuildMerkleTree();
        this.hash = calculateHash();
    }

    /** Блок, заданий лише заголовком (наприклад, заголовок реального блоку Bitcoin). */
    public Block(int version, String prevHash, String merkleRoot, long timestamp, long difficultyTarget, long nonce) {
        this.version = version;
        this.prevHash = prevHash;
        this.merkleRoot = merkleRoot;
        this.timestamp = timestamp;
        this.difficultyTarget = difficultyTarget;
        this.nonce = nonce;
        this.transactions = new ArrayList<>();
        this.hash = calculateHash();
    }

    // ------------------------------------------------------------- геш заголовка

    /** 80-байтний заголовок: числа — little-endian, геші — у внутрішньому порядку байтів. */
    public byte[] serializeHeader() {
        ByteBuffer buf = ByteBuffer.allocate(80).order(ByteOrder.LITTLE_ENDIAN);
        buf.putInt(version);
        buf.put(Hex.reverse(Hex.decode(prevHash)));
        buf.put(Hex.reverse(Hex.decode(merkleRoot)));
        buf.putInt((int) timestamp);
        buf.putInt((int) difficultyTarget);
        buf.putInt((int) nonce);
        return buf.array();
    }

    /** Геш заголовка блоку за усіма його атрибутами: SHA256(SHA256(header)). */
    public String calculateHash() {
        return Hex.encode(Hex.reverse(Hashing.sha256d(serializeHeader())));
    }

    /** Перетворення компактного nBits у 256-бітове значення target. */
    public static BigInteger bitsToTarget(long bits) {
        int exponent = (int) (bits >>> 24);
        BigInteger mantissa = BigInteger.valueOf(bits & 0x007FFFFFL);
        return exponent <= 3
                ? mantissa.shiftRight(8 * (3 - exponent))
                : mantissa.shiftLeft(8 * (exponent - 3));
    }

    public BigInteger getTarget() {
        return bitsToTarget(difficultyTarget);
    }

    /** Складність відносно target генезис-блоку Bitcoin. */
    public double getDifficulty() {
        return new java.math.BigDecimal(MAX_TARGET)
                .divide(new java.math.BigDecimal(getTarget()), java.math.MathContext.DECIMAL64)
                .doubleValue();
    }

    /** Математичне сподівання кількості гешів для знаходження блоку: 2^256 / (target + 1). */
    public double getExpectedHashes() {
        return Math.pow(2, 256) / (getTarget().doubleValue() + 1);
    }

    // ------------------------------------------------------------- майнінг і підпис

    /**
     * Proof-of-Work: перебирає nonce, доки геш заголовка не стане ≤ target.
     * У разі вичерпання 32-бітового nonce збільшується timestamp.
     *
     * @return кількість обчислених гешів
     */
    public long mine() {
        BigInteger target = getTarget();
        byte[] header = serializeHeader();
        long attempts = 0;
        nonce = 0;
        while (true) {
            header[76] = (byte) nonce;
            header[77] = (byte) (nonce >>> 8);
            header[78] = (byte) (nonce >>> 16);
            header[79] = (byte) (nonce >>> 24);
            byte[] h = Hex.reverse(Hashing.sha256d(header));
            attempts++;
            if (new BigInteger(1, h).compareTo(target) <= 0) {
                this.hash = Hex.encode(h);
                return attempts;
            }
            if (nonce == UINT32_MAX) {
                timestamp++;
                nonce = 0;
                header = serializeHeader();
            } else {
                nonce++;
            }
        }
    }

    /** Майнер підписує геш блоку своїм приватним ключем. */
    public void sign(Wallet miner) {
        this.minerPublicKey = miner.getPublicKeyBase64();
        this.signature = Base64.getEncoder().encodeToString(miner.sign(Hex.decode(hash)));
    }

    // ------------------------------------------------------------- верифікація

    public boolean verifyHash() {
        return hash != null && hash.equals(calculateHash());
    }

    public boolean verifyProofOfWork() {
        return hash != null && new BigInteger(hash, 16).compareTo(getTarget()) <= 0;
    }

    public boolean verifyMerkleRoot() {
        return !transactions.isEmpty() && MerkleTree.of(transactions).getRoot().equals(merkleRoot);
    }

    public boolean verifySignature() {
        if (signature == null || minerPublicKey == null || hash == null) {
            return false;
        }
        try {
            PublicKey key = Wallet.publicKeyFromBase64(minerPublicKey);
            return Wallet.verify(key, Hex.decode(hash), Base64.getDecoder().decode(signature));
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    /**
     * Верифікація блоку: геш заголовка, Proof-of-Work, корінь дерева Меркла,
     * цифровий підпис майнера, а також кожна транзакція блоку.
     *
     * @return список виявлених порушень (порожній — блок дійсний)
     */
    public List<String> validate() {
        List<String> errors = new ArrayList<>();
        String id = "блок #" + height;
        if (!verifyHash()) {
            errors.add(id + ": геш не відповідає заголовку");
        }
        if (!verifyProofOfWork()) {
            errors.add(id + ": геш більший за target (Proof-of-Work не виконано)");
        }
        if (!verifyMerkleRoot()) {
            errors.add(id + ": Merkle root не відповідає транзакціям");
        }
        if (!verifySignature()) {
            errors.add(id + ": недійсний цифровий підпис майнера");
        }
        if (transactions.isEmpty() || !transactions.get(0).isCoinbase()) {
            errors.add(id + ": перша транзакція має бути coinbase");
        }
        for (int i = 0; i < transactions.size(); i++) {
            Transaction tx = transactions.get(i);
            if (i > 0 && tx.isCoinbase()) {
                errors.add(id + ": coinbase-транзакція не на першій позиції");
            }
            errors.addAll(tx.validate());
        }
        return errors;
    }

    public boolean isValid() {
        return validate().isEmpty();
    }

    /** Перебудовує дерево Меркла з поточного списку транзакцій і оновлює merkleRoot. */
    public void rebuildMerkleTree() {
        this.merkleTree = MerkleTree.of(transactions);
        this.merkleRoot = merkleTree.getRoot();
    }

    public long getTotalFees() {
        long sum = 0;
        for (Transaction tx : transactions) {
            sum += tx.getFee();
        }
        return sum;
    }

    // ------------------------------------------------------------- getters / setters

    public int getHeight() {
        return height;
    }

    public void setHeight(int height) {
        this.height = height;
    }

    public int getVersion() {
        return version;
    }

    public void setVersion(int version) {
        this.version = version;
    }

    public String getPrevHash() {
        return prevHash;
    }

    public void setPrevHash(String prevHash) {
        this.prevHash = prevHash;
    }

    public String getMerkleRoot() {
        return merkleRoot;
    }

    public void setMerkleRoot(String merkleRoot) {
        this.merkleRoot = merkleRoot;
    }

    public long getTimestamp() {
        return timestamp;
    }

    public void setTimestamp(long timestamp) {
        this.timestamp = timestamp;
    }

    public long getDifficultyTarget() {
        return difficultyTarget;
    }

    public void setDifficultyTarget(long difficultyTarget) {
        this.difficultyTarget = difficultyTarget;
    }

    public long getNonce() {
        return nonce;
    }

    public void setNonce(long nonce) {
        this.nonce = nonce;
    }

    public List<Transaction> getTransactions() {
        return Collections.unmodifiableList(transactions);
    }

    public void setTransactions(List<Transaction> transactions) {
        this.transactions = new ArrayList<>(transactions);
    }

    public MerkleTree getMerkleTree() {
        return merkleTree;
    }

    public String getHash() {
        return hash;
    }

    public void setHash(String hash) {
        this.hash = hash;
    }

    public String getMinerPublicKey() {
        return minerPublicKey;
    }

    public String getSignature() {
        return signature;
    }

    public void setSignature(String signature) {
        this.signature = signature;
    }

    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder();
        sb.append("Block #").append(height).append('\n');
        sb.append("  hash:              ").append(hash).append('\n');
        sb.append("  version:           0x").append(String.format("%08x", version)).append('\n');
        sb.append("  prevHash:          ").append(prevHash).append('\n');
        sb.append("  merkleRoot:        ").append(merkleRoot).append('\n');
        sb.append("  timestamp:         ").append(timestamp).append('\n');
        sb.append("  difficultyTarget:  0x").append(String.format("%08x", difficultyTarget))
                .append(" (target = ").append(String.format("%064x", getTarget())).append(")\n");
        sb.append("  nonce:             ").append(nonce).append('\n');
        sb.append("  transactions:      ").append(transactions.size()).append('\n');
        sb.append("  signature:         ").append(signature == null ? "—"
                : signature.substring(0, Math.min(32, signature.length())) + "…");
        return sb.toString();
    }
}
