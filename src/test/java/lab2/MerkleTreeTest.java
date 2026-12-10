package lab2;

import static lab2.TestRunner.assertEquals;
import static lab2.TestRunner.assertFalse;
import static lab2.TestRunner.assertTrue;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import lab2.TestRunner.Test;
import lab2.core.MerkleTree;
import lab2.crypto.Hashing;
import lab2.crypto.Hex;

/** Дерево Меркла, у тому числі на реальних даних блоку Bitcoin №900 000. */
public class MerkleTreeTest {
    static final String BLOCK_900000_MERKLE_ROOT =
            "0cfb54e522b07bd1a381adc774ec1851590ef4c3add83958135106534569f970";

    static List<String> block900000Txids() throws IOException {
        InputStream in = MerkleTreeTest.class.getResourceAsStream("/block900000_txids.txt");
        List<String> ids = new ArrayList<>();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) {
                if (!line.trim().isEmpty()) {
                    ids.add(line.trim());
                }
            }
        }
        return ids;
    }

    private static String h(String s) {
        return Hex.encode(Hashing.sha256(s.getBytes(StandardCharsets.UTF_8)));
    }

    @Test("Одна транзакція: корінь дорівнює гешу цієї транзакції")
    public void singleLeaf() {
        String leaf = h("tx0");
        assertEquals(leaf, new MerkleTree(Collections.singletonList(leaf)).getRoot());
    }

    @Test("Непарна кількість листків: останній листок дублюється")
    public void oddLeafDuplication() {
        String a = h("a"), b = h("b"), c = h("c");
        assertEquals(new MerkleTree(Arrays.asList(a, b, c, c)).getRoot(),
                new MerkleTree(Arrays.asList(a, b, c)).getRoot());
    }

    @Test("Зміна порядку транзакцій змінює корінь")
    public void orderMatters() {
        String a = h("a"), b = h("b");
        assertFalse(new MerkleTree(Arrays.asList(a, b)).getRoot()
                .equals(new MerkleTree(Arrays.asList(b, a)).getRoot()), "корені мають відрізнятися");
    }

    @Test("Реальний блок №900 000: корінь з 1562 txid збігається з Merkle root заголовка")
    public void realBitcoinBlock() throws IOException {
        List<String> txids = block900000Txids();
        MerkleTree tree = new MerkleTree(txids);
        assertEquals(1562, tree.getLeafCount());
        assertEquals(11, tree.getDepth());
        assertEquals(BLOCK_900000_MERKLE_ROOT, tree.getRoot());
    }

    @Test("Доказ Меркла (11 гешів) підтверджує належність транзакцій блоку №900 000")
    public void merkleProofs() throws IOException {
        List<String> txids = block900000Txids();
        MerkleTree tree = new MerkleTree(txids);
        for (int i : new int[]{0, 1, 777, 1560, 1561}) {
            List<MerkleTree.ProofStep> proof = tree.getProof(i);
            assertEquals(11, proof.size());
            assertTrue(MerkleTree.verifyProof(txids.get(i), proof, BLOCK_900000_MERKLE_ROOT),
                    "доказ для транзакції #" + i);
        }
        assertFalse(MerkleTree.verifyProof(h("підроблена"), tree.getProof(5), BLOCK_900000_MERKLE_ROOT),
                "чужа транзакція не проходить перевірку");
    }
}
