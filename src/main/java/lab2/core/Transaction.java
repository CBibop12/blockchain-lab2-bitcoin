package lab2.core;

import java.nio.charset.StandardCharsets;
import java.security.PublicKey;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import lab2.crypto.Hashing;
import lab2.crypto.Hex;
import lab2.crypto.Wallet;
import lab2.util.Btc;
import lab2.util.Json;

/**
 * Транзакція: переказ коштів з адреси відправника (input) на одну або кілька
 * адрес отримувачів (outputs).
 *
 * <p>Геш транзакції txHash = SHA256d(дані транзакції) у зворотному порядку байтів
 * (як txid у Bitcoin). Підпис ECDSA (SHA256withECDSA) ставиться на txHash
 * приватним ключем відправника; разом із підписом зберігається відкритий ключ,
 * з якого перевіряється відповідність адресі відправника.
 *
 * <p>Перша транзакція кожного блоку — coinbase: вона не має відправника і
 * підпису та створює нові монети (винагорода майнера + комісії).
 */
public class Transaction {
    public static final String COINBASE = "COINBASE";

    private String inputAddress;
    private String senderPublicKey;
    private List<TxOutput> outputs;
    private long amount;
    private long fee;
    private long txTimestamp;
    private String memo;
    private String txHash;
    private String signature;

    /** Нова непідписана транзакція; amount = сума виходів, txHash обчислюється одразу. */
    public Transaction(String inputAddress, List<TxOutput> outputs, long fee) {
        this(inputAddress, outputs, fee, System.currentTimeMillis(), "");
    }

    public Transaction(String inputAddress, List<TxOutput> outputs, long fee, long txTimestamp, String memo) {
        this.inputAddress = inputAddress;
        this.outputs = new ArrayList<>(outputs);
        this.amount = sumOutputs();
        this.fee = fee;
        this.txTimestamp = txTimestamp;
        this.memo = memo;
        this.txHash = calculateHash();
    }

    /** Переказ на одного отримувача. */
    public static Transaction transfer(String from, String to, long amount, long fee) {
        return new Transaction(from, Collections.singletonList(new TxOutput(to, amount)), fee);
    }

    /** Coinbase-транзакція: винагорода майнеру; висота блоку записується в memo (аналог BIP 34). */
    public static Transaction coinbase(String minerAddress, long reward, int height) {
        return new Transaction(COINBASE, Collections.singletonList(new TxOutput(minerAddress, reward)),
                0, System.currentTimeMillis(), "height=" + height);
    }

    public boolean isCoinbase() {
        return COINBASE.equals(inputAddress);
    }

    // ------------------------------------------------------------- геш і підпис

    /** Дані, що гешуються: усі поля, крім txHash та signature, у канонічному JSON. */
    public byte[] serialize() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("input", inputAddress);
        m.put("senderPublicKey", senderPublicKey);
        List<Object> outs = new ArrayList<>();
        for (TxOutput o : outputs) {
            outs.add(o.toMap());
        }
        m.put("outputs", outs);
        m.put("amount", amount);
        m.put("fee", fee);
        m.put("txTimestamp", txTimestamp);
        m.put("memo", memo);
        return Json.write(m).getBytes(StandardCharsets.UTF_8);
    }

    /** Повне представлення транзакції у JSON (разом із txHash і підписом). */
    public String toJson() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("txHash", txHash);
        m.put("input", inputAddress);
        List<Object> outs = new ArrayList<>();
        for (TxOutput o : outputs) {
            outs.add(o.toMap());
        }
        m.put("outputs", outs);
        m.put("amount", amount);
        m.put("fee", fee);
        m.put("txTimestamp", txTimestamp);
        m.put("memo", memo);
        m.put("senderPublicKey", senderPublicKey);
        m.put("signature", signature);
        return Json.write(m);
    }

    public String calculateHash() {
        return Hex.encode(Hex.reverse(Hashing.sha256d(serialize())));
    }

    /** Підписує транзакцію ключем відправника. Адреса гаманця має збігатися з input. */
    public void sign(Wallet sender) {
        if (isCoinbase()) {
            throw new IllegalStateException("Coinbase-транзакція не підписується");
        }
        if (!sender.getAddress().equals(inputAddress)) {
            throw new IllegalArgumentException("Гаманець " + sender.getName()
                    + " не є власником адреси " + inputAddress);
        }
        this.senderPublicKey = sender.getPublicKeyBase64();
        this.txHash = calculateHash();
        this.signature = Base64.getEncoder().encodeToString(sender.sign(Hex.decode(txHash)));
    }

    /** Перевірка геш-значення: збережений txHash має збігатися з перерахованим. */
    public boolean verifyHash() {
        return txHash != null && txHash.equals(calculateHash());
    }

    /**
     * Перевірка цифрового підпису: відкритий ключ відповідає адресі відправника,
     * а підпис ECDSA над txHash дійсний.
     */
    public boolean verifySignature() {
        if (isCoinbase()) {
            return signature == null && senderPublicKey == null;
        }
        if (signature == null || senderPublicKey == null || txHash == null) {
            return false;
        }
        try {
            PublicKey key = Wallet.publicKeyFromBase64(senderPublicKey);
            if (!Wallet.addressOf(key).equals(inputAddress)) {
                return false;
            }
            return Wallet.verify(key, Hex.decode(txHash), Base64.getDecoder().decode(signature));
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    /** Повна перевірка транзакції; повертає список виявлених порушень (порожній — транзакція дійсна). */
    public List<String> validate() {
        List<String> errors = new ArrayList<>();
        String id = "tx " + shortHash(txHash);
        if (outputs == null || outputs.isEmpty()) {
            errors.add(id + ": немає виходів");
        } else {
            for (TxOutput o : outputs) {
                if (o.getAmount() <= 0) {
                    errors.add(id + ": сума виходу має бути додатною");
                }
            }
            if (amount != sumOutputs()) {
                errors.add(id + ": amount не дорівнює сумі виходів");
            }
        }
        if (fee < 0) {
            errors.add(id + ": від'ємна комісія");
        }
        if (!verifyHash()) {
            errors.add(id + ": геш не відповідає даним транзакції");
        }
        if (!verifySignature()) {
            errors.add(id + ": недійсний цифровий підпис");
        }
        return errors;
    }

    public boolean isValid() {
        return validate().isEmpty();
    }

    private long sumOutputs() {
        long sum = 0;
        for (TxOutput o : outputs) {
            sum = Math.addExact(sum, o.getAmount());
        }
        return sum;
    }

    static String shortHash(String h) {
        return h == null ? "null" : h.substring(0, Math.min(12, h.length())) + "…";
    }

    // ------------------------------------------------------------- getters / setters

    public String getInputAddress() {
        return inputAddress;
    }

    public void setInputAddress(String inputAddress) {
        this.inputAddress = inputAddress;
    }

    public String getSenderPublicKey() {
        return senderPublicKey;
    }

    public void setSenderPublicKey(String senderPublicKey) {
        this.senderPublicKey = senderPublicKey;
    }

    public List<TxOutput> getOutputs() {
        return outputs;
    }

    public void setOutputs(List<TxOutput> outputs) {
        this.outputs = new ArrayList<>(outputs);
    }

    public long getAmount() {
        return amount;
    }

    public void setAmount(long amount) {
        this.amount = amount;
    }

    public long getFee() {
        return fee;
    }

    public void setFee(long fee) {
        this.fee = fee;
    }

    public long getTxTimestamp() {
        return txTimestamp;
    }

    public void setTxTimestamp(long txTimestamp) {
        this.txTimestamp = txTimestamp;
    }

    public String getMemo() {
        return memo;
    }

    public void setMemo(String memo) {
        this.memo = memo;
    }

    public String getTxHash() {
        return txHash;
    }

    public void setTxHash(String txHash) {
        this.txHash = txHash;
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
        sb.append("Transaction ").append(txHash).append('\n');
        sb.append("  input:     ").append(inputAddress).append('\n');
        for (int i = 0; i < outputs.size(); i++) {
            sb.append("  output #").append(i).append(": ").append(outputs.get(i)).append('\n');
        }
        sb.append("  amount:    ").append(Btc.format(amount)).append('\n');
        sb.append("  fee:       ").append(Btc.format(fee)).append('\n');
        sb.append("  timestamp: ").append(txTimestamp).append('\n');
        if (memo != null && !memo.isEmpty()) {
            sb.append("  memo:      ").append(memo).append('\n');
        }
        sb.append("  signature: ").append(signature == null ? "—"
                : signature.substring(0, Math.min(32, signature.length())) + "…");
        return sb.toString();
    }
}
