package lab2.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import lab2.crypto.Hashing;
import lab2.crypto.Hex;

/**
 * Дерево Меркла (геш-дерево) транзакцій блоку за правилами Bitcoin:
 * листки — txHash транзакцій; батьківський вузол = SHA256d(лівий || правий);
 * за непарної кількості вузлів на рівні останній вузол дублюється.
 *
 * <p>Геші подаються у звичному для експлорерів вигляді (big-endian hex), а
 * всередині дерева обробляються у внутрішньому порядку байтів Bitcoin
 * (little-endian), тому корінь збігається з Merkle root реальних блоків.
 */
public class MerkleTree {
    /** Рівні дерева: levels.get(0) — листки, останній рівень — корінь. */
    private final List<List<byte[]>> levels = new ArrayList<>();

    public MerkleTree(List<String> leafHashes) {
        if (leafHashes.isEmpty()) {
            throw new IllegalArgumentException("Дерево Меркла не може бути порожнім");
        }
        List<byte[]> level = new ArrayList<>();
        for (String h : leafHashes) {
            level.add(Hex.reverse(Hex.decode(h)));
        }
        levels.add(level);
        while (level.size() > 1) {
            List<byte[]> next = new ArrayList<>();
            for (int i = 0; i < level.size(); i += 2) {
                byte[] left = level.get(i);
                byte[] right = i + 1 < level.size() ? level.get(i + 1) : left;
                next.add(hashPair(left, right));
            }
            levels.add(next);
            level = next;
        }
    }

    public static MerkleTree of(List<Transaction> transactions) {
        List<String> hashes = new ArrayList<>();
        for (Transaction tx : transactions) {
            hashes.add(tx.getTxHash());
        }
        return new MerkleTree(hashes);
    }

    private static byte[] hashPair(byte[] left, byte[] right) {
        byte[] concat = new byte[left.length + right.length];
        System.arraycopy(left, 0, concat, 0, left.length);
        System.arraycopy(right, 0, concat, left.length, right.length);
        return Hashing.sha256d(concat);
    }

    public String getRoot() {
        return Hex.encode(Hex.reverse(levels.get(levels.size() - 1).get(0)));
    }

    /** Кількість рівнів над листками (довжина доказу належності). */
    public int getDepth() {
        return levels.size() - 1;
    }

    public int getLeafCount() {
        return levels.get(0).size();
    }

    /** Усі рівні дерева у вигляді hex-рядків (від листків до кореня). */
    public List<List<String>> getLevels() {
        List<List<String>> out = new ArrayList<>();
        for (List<byte[]> level : levels) {
            List<String> l = new ArrayList<>();
            for (byte[] h : level) {
                l.add(Hex.encode(Hex.reverse(h)));
            }
            out.add(Collections.unmodifiableList(l));
        }
        return Collections.unmodifiableList(out);
    }

    /** Крок доказу Меркла: геш сусіднього вузла та його положення. */
    public static final class ProofStep {
        public final String hash;
        public final boolean siblingOnLeft;

        ProofStep(String hash, boolean siblingOnLeft) {
            this.hash = hash;
            this.siblingOnLeft = siblingOnLeft;
        }

        @Override
        public String toString() {
            return (siblingOnLeft ? "L:" : "R:") + hash;
        }
    }

    /** Доказ належності листка з індексом index (Merkle proof, використовується SPV-клієнтами). */
    public List<ProofStep> getProof(int index) {
        if (index < 0 || index >= getLeafCount()) {
            throw new IndexOutOfBoundsException("Немає листка з індексом " + index);
        }
        List<ProofStep> proof = new ArrayList<>();
        for (int d = 0; d < levels.size() - 1; d++) {
            List<byte[]> level = levels.get(d);
            boolean isRight = index % 2 == 1;
            int sibling = isRight ? index - 1 : Math.min(index + 1, level.size() - 1);
            proof.add(new ProofStep(Hex.encode(Hex.reverse(level.get(sibling))), isRight));
            index /= 2;
        }
        return proof;
    }

    /** Перевіряє доказ: підіймається від листка до кореня і порівнює з очікуваним коренем. */
    public static boolean verifyProof(String leafHash, List<ProofStep> proof, String expectedRoot) {
        byte[] current = Hex.reverse(Hex.decode(leafHash));
        for (ProofStep step : proof) {
            byte[] sibling = Hex.reverse(Hex.decode(step.hash));
            current = step.siblingOnLeft ? hashPair(sibling, current) : hashPair(current, sibling);
        }
        return Hex.encode(Hex.reverse(current)).equals(expectedRoot);
    }

    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder("MerkleTree{leaves=" + getLeafCount()
                + ", depth=" + getDepth() + ", root=" + getRoot() + "}");
        List<List<String>> lv = getLevels();
        for (int d = lv.size() - 1; d >= 0; d--) {
            sb.append("\n  рівень ").append(d).append(": ");
            for (String h : lv.get(d)) {
                sb.append(Transaction.shortHash(h)).append(' ');
            }
        }
        return sb.toString();
    }
}
