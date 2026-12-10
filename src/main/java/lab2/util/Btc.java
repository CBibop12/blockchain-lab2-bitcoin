package lab2.util;

import java.math.BigDecimal;

/** Перетворення сум між сатоші та BTC (1 BTC = 100 000 000 сатоші). */
public final class Btc {
    public static final long COIN = 100_000_000L;

    private Btc() {
    }

    public static long toSatoshi(String btc) {
        return new BigDecimal(btc).movePointRight(8).longValueExact();
    }

    public static String format(long satoshi) {
        return BigDecimal.valueOf(satoshi).movePointLeft(8).setScale(8).toPlainString() + " BTC";
    }
}
