package lab2.bitcoin;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import lab2.crypto.Hashing;
import lab2.crypto.Hex;
import lab2.util.Btc;

/**
 * Розбір серіалізованої («сирої») транзакції Bitcoin:
 * version | [marker 0x00, flag 0x01] | кількість входів | входи | кількість виходів | виходи |
 * [witness] | locktime.
 * Використовується для аналізу структури реальних транзакцій.
 */
public class RawTransaction {

    /** Вхід: посилання на вихід попередньої транзакції (outpoint) та скрипт розблокування. */
    public static final class Input {
        public final String prevTxid;
        public final long prevVout;
        public final byte[] scriptSig;
        public final long sequence;
        public List<byte[]> witness = Collections.emptyList();

        Input(String prevTxid, long prevVout, byte[] scriptSig, long sequence) {
            this.prevTxid = prevTxid;
            this.prevVout = prevVout;
            this.scriptSig = scriptSig;
            this.sequence = sequence;
        }

        public boolean isCoinbase() {
            return prevTxid.matches("0{64}") && prevVout == 0xFFFFFFFFL;
        }

        /** Елементи scriptSig (для P2PKH: підпис DER + sighash-тип, відкритий ключ). */
        public List<byte[]> pushes() {
            return Script.pushes(scriptSig);
        }
    }

    /** Вихід: сума в сатоші та скрипт блокування (scriptPubKey). */
    public static final class Output {
        public final long value;
        public final byte[] scriptPubKey;

        Output(long value, byte[] scriptPubKey) {
            this.value = value;
            this.scriptPubKey = scriptPubKey;
        }

        public String type() {
            return Script.type(scriptPubKey);
        }

        public String address() {
            return Script.address(scriptPubKey);
        }
    }

    private final int version;
    private final boolean segwit;
    private final List<Input> inputs = new ArrayList<>();
    private final List<Output> outputs = new ArrayList<>();
    private final long locktime;
    private final byte[] raw;
    private final byte[] stripped;

    public RawTransaction(byte[] raw) {
        this.raw = raw;
        ByteBuffer buf = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN);
        version = buf.getInt();
        int strippedStart = buf.position();
        boolean marker = raw[buf.position()] == 0 && raw[buf.position() + 1] == 1;
        segwit = marker;
        if (marker) {
            buf.position(buf.position() + 2);
            strippedStart = buf.position();
        }
        long nIn = readVarInt(buf);
        for (long i = 0; i < nIn; i++) {
            byte[] txid = new byte[32];
            buf.get(txid);
            long vout = buf.getInt() & 0xFFFFFFFFL;
            byte[] script = new byte[(int) readVarInt(buf)];
            buf.get(script);
            long seq = buf.getInt() & 0xFFFFFFFFL;
            inputs.add(new Input(Hex.encode(Hex.reverse(txid)), vout, script, seq));
        }
        long nOut = readVarInt(buf);
        for (long i = 0; i < nOut; i++) {
            long value = buf.getLong();
            byte[] script = new byte[(int) readVarInt(buf)];
            buf.get(script);
            outputs.add(new Output(value, script));
        }
        int strippedEnd = buf.position();
        if (segwit) {
            for (Input in : inputs) {
                long items = readVarInt(buf);
                List<byte[]> w = new ArrayList<>();
                for (long i = 0; i < items; i++) {
                    byte[] item = new byte[(int) readVarInt(buf)];
                    buf.get(item);
                    w.add(item);
                }
                in.witness = w;
            }
        }
        locktime = buf.getInt() & 0xFFFFFFFFL;
        if (buf.hasRemaining()) {
            throw new IllegalArgumentException("Зайві байти в кінці транзакції: " + buf.remaining());
        }
        // серіалізація без witness — саме з неї обчислюється txid
        ByteBuffer s = ByteBuffer.allocate(4 + (strippedEnd - strippedStart) + 4).order(ByteOrder.LITTLE_ENDIAN);
        s.putInt(version);
        s.put(raw, strippedStart, strippedEnd - strippedStart);
        s.putInt((int) locktime);
        stripped = s.array();
    }

    public static RawTransaction fromHex(String hex) {
        return new RawTransaction(Hex.decode(hex.trim()));
    }

    static long readVarInt(ByteBuffer buf) {
        int first = buf.get() & 0xFF;
        if (first < 0xFD) {
            return first;
        } else if (first == 0xFD) {
            return buf.getShort() & 0xFFFFL;
        } else if (first == 0xFE) {
            return buf.getInt() & 0xFFFFFFFFL;
        }
        return buf.getLong();
    }

    /** txid = SHA256d(серіалізація без witness), у зворотному порядку байтів. */
    public String txid() {
        return Hex.encode(Hex.reverse(Hashing.sha256d(stripped)));
    }

    public long totalOutput() {
        long sum = 0;
        for (Output o : outputs) {
            sum += o.value;
        }
        return sum;
    }

    /** Вага транзакції (BIP 141): 3 × розмір без witness + повний розмір. */
    public int weight() {
        return 3 * stripped.length + raw.length;
    }

    public int getVersion() {
        return version;
    }

    public boolean isSegwit() {
        return segwit;
    }

    public List<Input> getInputs() {
        return inputs;
    }

    public List<Output> getOutputs() {
        return outputs;
    }

    public long getLocktime() {
        return locktime;
    }

    public int size() {
        return raw.length;
    }

    /** Опис структури транзакції по полях. */
    public String describe() {
        StringBuilder sb = new StringBuilder();
        sb.append("txid:       ").append(txid()).append('\n');
        sb.append("version:    ").append(version).append('\n');
        sb.append("segwit:     ").append(segwit).append('\n');
        sb.append("size:       ").append(raw.length).append(" байт, weight: ").append(weight()).append(" WU\n");
        sb.append("inputs:     ").append(inputs.size()).append('\n');
        for (int i = 0; i < inputs.size(); i++) {
            Input in = inputs.get(i);
            sb.append("  #").append(i).append(" outpoint ").append(in.prevTxid).append(':').append(in.prevVout).append('\n');
            sb.append("     scriptSig (").append(in.scriptSig.length).append(" байт): ")
                    .append(Script.disassemble(in.scriptSig)).append('\n');
            sb.append("     sequence 0x").append(String.format("%08x", in.sequence)).append('\n');
        }
        sb.append("outputs:    ").append(outputs.size()).append('\n');
        for (int i = 0; i < outputs.size(); i++) {
            Output o = outputs.get(i);
            sb.append(String.format("  #%d %s  %-8s %s%n", i, Btc.format(o.value), o.type(),
                    o.address() == null ? Script.disassemble(o.scriptPubKey) : o.address()));
        }
        sb.append("total out:  ").append(Btc.format(totalOutput())).append('\n');
        sb.append("locktime:   ").append(locktime);
        return sb.toString();
    }
}
