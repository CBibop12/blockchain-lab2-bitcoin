package lab2.core;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

import lab2.util.Btc;

/** Вихід транзакції: адреса отримувача та сума в сатоші. */
public class TxOutput {
    private String address;
    private long amount;

    public TxOutput(String address, long amount) {
        this.address = address;
        this.amount = amount;
    }

    public String getAddress() {
        return address;
    }

    public void setAddress(String address) {
        this.address = address;
    }

    public long getAmount() {
        return amount;
    }

    public void setAmount(long amount) {
        this.amount = amount;
    }

    Map<String, Object> toMap() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("address", address);
        m.put("amount", amount);
        return m;
    }

    @Override
    public boolean equals(Object o) {
        if (!(o instanceof TxOutput)) {
            return false;
        }
        TxOutput other = (TxOutput) o;
        return amount == other.amount && Objects.equals(address, other.address);
    }

    @Override
    public int hashCode() {
        return Objects.hash(address, amount);
    }

    @Override
    public String toString() {
        return address + " ← " + Btc.format(amount);
    }
}
