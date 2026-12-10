package lab2;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.LinkedHashMap;
import java.security.spec.ECPoint;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import lab2.bitcoin.RawTransaction;
import lab2.core.Block;
import lab2.core.Blockchain;
import lab2.core.Transaction;
import lab2.core.TxOutput;
import lab2.crypto.Hashing;
import lab2.crypto.Hex;
import lab2.crypto.Secp256k1;
import lab2.crypto.SignedMessage;
import lab2.crypto.Wallet;
import lab2.util.Btc;
import lab2.util.Json;

/** Демонстрація роботи примітивів Transaction, Block і Blockchain. */
public final class Main {
    /** Складність демонстраційного ланцюга: target = 0x00000fffff00…, у середньому ~1 млн гешів на блок. */
    static final long DEMO_BITS = 0x1e0fffffL;
    static final String MANUAL_KEY = "1E99423A4ED27608A15A2616A2B0E9E52CED330AC530EDCC32C8FFC6A526AEDD";

    private Main() {
    }

    public static void main(String[] args) throws IOException {
        System.out.println("Java " + System.getProperty("java.version") + ", "
                + System.getProperty("os.name") + " " + System.getProperty("os.arch"));

        section("1. Ключова пара та біткойн-адреса (ключ із методичних вказівок)");
        keysAndAddress();

        section("2. Цифровий підпис ECDSA у форматі JSON");
        Wallet alice = Wallet.generate("Alice");
        signedMessage(alice);

        section("3. Гаманці учасників");
        Wallet bob = Wallet.generate("Bob");
        Wallet carol = Wallet.generate("Carol");
        Wallet miner = Wallet.generate("Miner");
        for (Wallet w : Arrays.asList(alice, bob, carol, miner)) {
            System.out.printf("%-6s %s%n", w.getName(), w.getAddress());
        }

        section("4. Створення блокчейну та майнінг блоків");
        Blockchain chain = buildChain(alice, bob, carol, miner);

        section("5. Блоки ланцюга");
        for (Block b : chain.getBlocks()) {
            System.out.println(b);
            for (Transaction tx : b.getTransactions()) {
                System.out.println(indent(tx.toString()));
            }
            System.out.println();
        }

        section("6. Транзакція у форматі JSON");
        System.out.println(chain.getBlock(2).getTransactions().get(1).toJson());

        section("7. Дерево Меркла блоку #2");
        System.out.println(chain.getBlock(2).getMerkleTree());

        section("8. Верифікація транзакцій і блоків");
        for (Block b : chain.getBlocks()) {
            System.out.printf("Блок #%d: геш %s, PoW %s, Merkle root %s, підпис %s → %s%n", b.getHeight(),
                    ok(b.verifyHash()), ok(b.verifyProofOfWork()), ok(b.verifyMerkleRoot()),
                    ok(b.verifySignature()), b.isValid() ? "ДІЙСНИЙ" : "НЕДІЙСНИЙ");
            for (Transaction tx : b.getTransactions()) {
                System.out.printf("    tx %s…: геш %s, підпис %s%n", tx.getTxHash().substring(0, 16),
                        ok(tx.verifyHash()), ok(tx.verifySignature()));
            }
        }
        System.out.println("Ланцюг коректний: " + chain.isChainValid());

        section("9. Баланси (похідна величина, обчислена з транзакцій ланцюга)");
        Map<String, Long> balances = chain.getBalances();
        for (Wallet w : Arrays.asList(alice, bob, carol, miner)) {
            System.out.printf("%-6s %s%n", w.getName(), Btc.format(balances.getOrDefault(w.getAddress(), 0L)));
        }

        section("10. Спроби підробки");
        attacks(chain, alice, bob, carol, miner);

        section("11. Перевірка на реальних заголовках Bitcoin");
        realHeaders();

        section("12. Аналіз структури реальної транзакції Bitcoin (блок №900 000)");
        realTransaction();

        if (args.length > 0) {
            Files.write(Paths.get(args[0]), exportChain(chain).getBytes(StandardCharsets.UTF_8));
            System.out.println("\nЛанцюг експортовано у " + args[0]);
        }
    }

    /** txid реальної транзакції та дані її попереднього виходу (з mempool.space). */
    static final String REAL_TXID = "c5908e04daea83ec38101692a0663130bcafa7d0ddaef1fd8821d179d1db1c8c";
    static final long REAL_PREVOUT_VALUE = 44_855_514L;
    static final String REAL_PREVOUT_ADDRESS = "1AXeFwAnsd1BkvBwPumsNnjzp4sAEUwyMX";

    static String readResource(String name) throws IOException {
        try (InputStream in = Main.class.getResourceAsStream(name)) {
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
            }
            return new String(out.toByteArray(), StandardCharsets.UTF_8).trim();
        }
    }

    private static void realTransaction() throws IOException {
        RawTransaction tx = RawTransaction.fromHex(readResource("/real_tx.hex"));
        System.out.println(tx.describe());
        System.out.println();
        System.out.println("SHA256d(серіалізація) = txid з експлорера: " + tx.txid().equals(REAL_TXID));
        List<byte[]> pushes = tx.getInputs().get(0).pushes();
        byte[] sig = pushes.get(0), pubKey = pushes.get(1);
        System.out.println("scriptSig входу #0 = <підпис DER + SIGHASH> <відкритий ключ>:");
        System.out.println("  підпис (" + sig.length + " байт), тип SIGHASH = 0x"
                + String.format("%02x", sig[sig.length - 1] & 0xFF) + " (SIGHASH_ALL)");
        System.out.println("  відкритий ключ K = " + Hex.encode(pubKey));
        byte[] payload = new byte[21];
        System.arraycopy(Hashing.hash160(pubKey), 0, payload, 1, 20);
        String address = lab2.crypto.Base58.encodeChecked(payload);
        System.out.println("  HASH160(K) = " + Hex.encode(Hashing.hash160(pubKey)) + " → адреса " + address);
        System.out.println("  адреса збігається з адресою витрачуваного виходу (P2PKH): "
                + address.equals(REAL_PREVOUT_ADDRESS));
        System.out.println("Комісія = вхід − виходи = " + Btc.format(REAL_PREVOUT_VALUE) + " − "
                + Btc.format(tx.totalOutput()) + " = " + Btc.format(REAL_PREVOUT_VALUE - tx.totalOutput()));
        System.out.printf("Ставка комісії: %.2f сат/vB%n", (REAL_PREVOUT_VALUE - tx.totalOutput()) / (tx.weight() / 4.0));
        System.out.println("Типи виходів: " + typesOf(tx));
    }

    private static String typesOf(RawTransaction tx) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (RawTransaction.Output o : tx.getOutputs()) {
            counts.merge(o.type(), 1, Integer::sum);
        }
        return counts.toString();
    }

    private static String exportChain(Blockchain chain) {
        List<Object> blocks = new ArrayList<>();
        for (Block b : chain.getBlocks()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("height", b.getHeight());
            m.put("hash", b.getHash());
            m.put("prevHash", b.getPrevHash());
            m.put("merkleRoot", b.getMerkleRoot());
            m.put("timestamp", b.getTimestamp());
            m.put("bits", String.format("0x%08x", b.getDifficultyTarget()));
            m.put("nonce", b.getNonce());
            m.put("signature", b.getSignature());
            List<Object> txs = new ArrayList<>();
            for (Transaction tx : b.getTransactions()) {
                txs.add(Json.parse(tx.toJson()));
            }
            m.put("transactions", txs);
            List<Object> levels = new ArrayList<>(b.getMerkleTree().getLevels());
            m.put("merkleLevels", levels);
            blocks.add(m);
        }
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("difficultyTarget", String.format("0x%08x", chain.getDifficultyTarget()));
        root.put("blocks", blocks);
        Map<String, Object> balances = new LinkedHashMap<>();
        balances.putAll(chain.getBalances());
        root.put("balances", balances);
        return Json.write(root);
    }

    private static void keysAndAddress() {
        BigInteger k = new BigInteger(MANUAL_KEY, 16);
        ECPoint point = Secp256k1.publicPoint(k);
        Wallet w = Wallet.fromPrivateKey("manual", MANUAL_KEY);
        byte[] compressed = Secp256k1.encodeCompressed(point);
        System.out.println("k (приватний ключ)     = " + MANUAL_KEY);
        System.out.println("K = k × G, x           = " + String.format("%064x", point.getAffineX()));
        System.out.println("           y           = " + String.format("%064x", point.getAffineY()));
        System.out.println("K (стислий, SEC)       = " + Hex.encode(compressed));
        System.out.println("SHA256(K)              = " + Hex.encode(Hashing.sha256(compressed)));
        System.out.println("RIPEMD160(SHA256(K))   = " + Hex.encode(Hashing.hash160(compressed)));
        System.out.println("Адреса (Base58Check)   = " + w.getAddress());
    }

    private static void signedMessage(Wallet alice) {
        SignedMessage msg = SignedMessage.sign(alice, "Hello");
        String json = msg.toJson();
        System.out.println(json);
        System.out.println("Перевірка підпису:                    " + SignedMessage.fromJson(json).verify());
        System.out.println("Перевірка після зміни повідомлення:   " + msg.withMessage("Hello!").verify());
    }

    private static Blockchain buildChain(Wallet alice, Wallet bob, Wallet carol, Wallet miner) {
        System.out.printf("Складність: nBits = 0x%08x, target = %064x%n", DEMO_BITS, Block.bitsToTarget(DEMO_BITS));
        long t0 = System.nanoTime();
        Blockchain chain = new Blockchain(DEMO_BITS, miner);
        report(chain.getLatestBlock(), t0);

        List<Transaction> block1 = new ArrayList<>();
        block1.add(signed(miner, new Transaction(miner.getAddress(), Arrays.asList(
                new TxOutput(alice.getAddress(), Btc.toSatoshi("20")),
                new TxOutput(bob.getAddress(), Btc.toSatoshi("10"))), 20_000)));
        block1.add(signed(miner, Transaction.transfer(miner.getAddress(), carol.getAddress(), Btc.toSatoshi("5"), 10_000)));
        t0 = System.nanoTime();
        report(chain.mineBlock(block1, miner), t0);

        List<Transaction> block2 = new ArrayList<>();
        block2.add(signed(alice, Transaction.transfer(alice.getAddress(), bob.getAddress(), Btc.toSatoshi("4.5"), 15_000)));
        block2.add(signed(alice, Transaction.transfer(alice.getAddress(), carol.getAddress(), Btc.toSatoshi("2"), 10_000)));
        block2.add(signed(bob, Transaction.transfer(bob.getAddress(), carol.getAddress(), Btc.toSatoshi("1.5"), 10_000)));
        t0 = System.nanoTime();
        report(chain.mineBlock(block2, miner), t0);

        List<Transaction> block3 = new ArrayList<>();
        block3.add(signed(carol, Transaction.transfer(carol.getAddress(), alice.getAddress(), Btc.toSatoshi("0.75"), 5_000)));
        block3.add(signed(bob, new Transaction(bob.getAddress(), Arrays.asList(
                new TxOutput(alice.getAddress(), Btc.toSatoshi("1")),
                new TxOutput(carol.getAddress(), Btc.toSatoshi("1"))), 8_000)));
        t0 = System.nanoTime();
        report(chain.mineBlock(block3, miner), t0);
        System.out.println();
        System.out.println(chain);
        return chain;
    }

    private static void attacks(Blockchain chain, Wallet alice, Wallet bob, Wallet carol, Wallet miner) {
        // а) зміна суми в підписаній транзакції
        Transaction tx = chain.getBlock(2).getTransactions().get(1);
        TxOutput out = tx.getOutputs().get(0);
        long original = out.getAmount();
        out.setAmount(Btc.toSatoshi("40"));
        tx.setAmount(Btc.toSatoshi("40"));
        System.out.println("а) Сума переказу Alice → Bob у блоці #2 змінена з 4.5 на 40 BTC:");
        printErrors(chain.validateChain());

        // б) зловмисник перераховує txHash, але не може створити підпис без приватного ключа
        String origHash = tx.getTxHash();
        tx.setTxHash(tx.calculateHash());
        System.out.println("б) Додатково перераховано txHash зміненої транзакції:");
        printErrors(chain.validateChain());
        out.setAmount(original);
        tx.setAmount(original);
        tx.setTxHash(origHash);
        System.out.println("   Відновлено початкові дані → ланцюг коректний: " + chain.isChainValid());

        // в) підміна транзакції в блоці
        Block b1 = chain.getBlock(1);
        List<Transaction> origTxs = new ArrayList<>(b1.getTransactions());
        long origTimestamp = b1.getTimestamp(), origNonce = b1.getNonce();
        String origBlockHash = b1.getHash(), origSignature = b1.getSignature();
        List<Transaction> forged = new ArrayList<>(origTxs);
        forged.set(2, signed(miner, Transaction.transfer(miner.getAddress(), bob.getAddress(), Btc.toSatoshi("5"), 10_000)));
        b1.setTransactions(forged);
        System.out.println("в) У блоці #1 підмінено транзакцію (отримувач Carol → Bob):");
        printErrors(chain.validateChain());

        // г) перебудова дерева Меркла і повторний майнінг блоку
        b1.rebuildMerkleTree();
        b1.mine();
        b1.sign(miner);
        System.out.println("г) Для зміненого блоку #1 перебудовано Merkle root і заново виконано майнінг:");
        System.out.println("   блок #1 сам по собі дійсний: " + b1.isValid());
        printErrors(chain.validateChain());
        System.out.println("   → щоб приховати зміну, довелося б перемайнити всі наступні блоки.");

        b1.setTransactions(origTxs);
        b1.rebuildMerkleTree();
        b1.setTimestamp(origTimestamp);
        b1.setNonce(origNonce);
        b1.setHash(origBlockHash);
        b1.setSignature(origSignature);
        System.out.println("   Відновлено оригінальний блок → ланцюг коректний: " + chain.isChainValid());

        // д) витрата коштів, яких немає
        System.out.println("д) Carol намагається переказати 100 BTC при балансі "
                + Btc.format(chain.getBalance(carol.getAddress())) + ":");
        try {
            chain.mineBlock(Collections.singletonList(
                    signed(carol, Transaction.transfer(carol.getAddress(), alice.getAddress(), 100 * Btc.COIN, 0))), miner);
        } catch (IllegalArgumentException e) {
            System.out.println("   ✗ відхилено: " + e.getMessage());
        }

        // е) повторне включення транзакції
        System.out.println("е) Повторне включення вже підтвердженої транзакції Alice → Bob:");
        try {
            chain.mineBlock(Collections.singletonList(chain.getBlock(2).getTransactions().get(1)), miner);
        } catch (IllegalArgumentException e) {
            System.out.println("   ✗ відхилено: " + e.getMessage());
        }

        // є) транзакція, підписана чужим ключем
        System.out.println("є) Bob намагається підписати переказ з адреси Alice:");
        try {
            Transaction.transfer(alice.getAddress(), bob.getAddress(), Btc.COIN, 0).sign(bob);
        } catch (IllegalArgumentException e) {
            System.out.println("   ✗ відхилено: " + e.getMessage());
        }
        System.out.println("Підсумок: блоків у ланцюгу " + chain.size() + ", ланцюг коректний: " + chain.isChainValid());
    }

    private static void realHeaders() {
        Block genesis = new Block(1, Block.ZERO_HASH,
                "4a5e1e4baab89f3a32518a88c31bc87f618f76673e2cc77ab2127b7afdeda33b",
                1231006505L, 0x1d00ffffL, 2083236893L);
        System.out.println("Генезис-блок Bitcoin (03.01.2009):");
        System.out.println("  обчислений геш: " + genesis.getHash());
        System.out.println("  PoW: " + ok(genesis.verifyProofOfWork()));
        Block b = new Block(0x20aba000, "0000000000000000000196400396be46d0816dc462df4c3450972f589f4d7d24",
                "0cfb54e522b07bd1a381adc774ec1851590ef4c3add83958135106534569f970",
                1749188499L, 0x17023774L, 2455752826L);
        System.out.println("Блок Bitcoin №900 000 (06.06.2025):");
        System.out.println("  заголовок:      " + Hex.encode(b.serializeHeader()));
        System.out.println("  обчислений геш: " + b.getHash());
        System.out.printf("  PoW: %s, difficulty = %,.1f%n", ok(b.verifyProofOfWork()), b.getDifficulty());
    }

    // ------------------------------------------------------------- допоміжне

    private static Transaction signed(Wallet w, Transaction tx) {
        tx.sign(w);
        return tx;
    }

    private static void report(Block b, long t0) {
        double secs = (System.nanoTime() - t0) / 1e9;
        System.out.printf("Блок #%d видобуто: nonce = %,d, %.2f с, геш %s%n",
                b.getHeight(), b.getNonce(), secs, b.getHash());
    }

    private static void printErrors(List<String> errors) {
        if (errors.isEmpty()) {
            System.out.println("   ✓ порушень не виявлено");
        }
        for (String e : errors) {
            System.out.println("   ✗ " + e);
        }
    }

    private static String ok(boolean v) {
        return v ? "✓" : "✗";
    }

    private static String indent(String s) {
        return "    " + s.replace("\n", "\n    ");
    }

    private static void section(String title) {
        System.out.println();
        System.out.println("=== " + title + " ===");
    }
}
