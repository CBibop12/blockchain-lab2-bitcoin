package lab2.bitcoin;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import lab2.crypto.Base58;
import lab2.crypto.Hex;

/** Розбір найпоширеніших скриптів Bitcoin (P2PKH, P2SH, P2WPKH, P2WSH, P2TR, OP_RETURN). */
public final class Script {
    private static final int OP_0 = 0x00, OP_PUSHDATA1 = 0x4c, OP_PUSHDATA2 = 0x4d, OP_RETURN = 0x6a,
            OP_DUP = 0x76, OP_EQUAL = 0x87, OP_EQUALVERIFY = 0x88, OP_HASH160 = 0xa9, OP_CHECKSIG = 0xac,
            OP_1 = 0x51;

    private Script() {
    }

    public static String type(byte[] s) {
        int n = s.length;
        if (n == 25 && u(s, 0) == OP_DUP && u(s, 1) == OP_HASH160 && u(s, 2) == 20
                && u(s, 23) == OP_EQUALVERIFY && u(s, 24) == OP_CHECKSIG) {
            return "P2PKH";
        }
        if (n == 23 && u(s, 0) == OP_HASH160 && u(s, 1) == 20 && u(s, 22) == OP_EQUAL) {
            return "P2SH";
        }
        if (n == 22 && u(s, 0) == OP_0 && u(s, 1) == 20) {
            return "P2WPKH";
        }
        if (n == 34 && u(s, 0) == OP_0 && u(s, 1) == 32) {
            return "P2WSH";
        }
        if (n == 34 && u(s, 0) == OP_1 && u(s, 1) == 32) {
            return "P2TR";
        }
        if (n > 0 && u(s, 0) == OP_RETURN) {
            return "OP_RETURN";
        }
        return "інший";
    }

    /** Адреса для P2PKH і P2SH (Base58Check); для SegWit-виходів повертає null. */
    public static String address(byte[] s) {
        String t = type(s);
        if ("P2PKH".equals(t)) {
            return base58(0x00, Arrays.copyOfRange(s, 3, 23));
        }
        if ("P2SH".equals(t)) {
            return base58(0x05, Arrays.copyOfRange(s, 2, 22));
        }
        return null;
    }

    private static String base58(int version, byte[] hash) {
        byte[] payload = new byte[21];
        payload[0] = (byte) version;
        System.arraycopy(hash, 0, payload, 1, 20);
        return Base58.encodeChecked(payload);
    }

    /** Дані, що заносяться в стек операціями push (наприклад, підпис і відкритий ключ у scriptSig). */
    public static List<byte[]> pushes(byte[] s) {
        List<byte[]> out = new ArrayList<>();
        int i = 0;
        while (i < s.length) {
            int op = u(s, i++);
            int len;
            if (op >= 1 && op <= 75) {
                len = op;
            } else if (op == OP_PUSHDATA1) {
                len = u(s, i++);
            } else if (op == OP_PUSHDATA2) {
                len = u(s, i) | u(s, i + 1) << 8;
                i += 2;
            } else {
                continue;
            }
            out.add(Arrays.copyOfRange(s, i, i + len));
            i += len;
        }
        return out;
    }

    public static String disassemble(byte[] s) {
        StringBuilder sb = new StringBuilder();
        int i = 0;
        while (i < s.length) {
            int op = u(s, i++);
            if (op >= 1 && op <= 75 && i + op <= s.length) {
                sb.append("PUSH(").append(op).append(")<").append(shorten(Hex.encode(Arrays.copyOfRange(s, i, i + op))))
                        .append("> ");
                i += op;
            } else {
                sb.append(name(op)).append(' ');
            }
        }
        return sb.toString().trim();
    }

    private static String shorten(String hex) {
        return hex.length() <= 24 ? hex : hex.substring(0, 12) + "…" + hex.substring(hex.length() - 8);
    }

    private static String name(int op) {
        switch (op) {
            case OP_0: return "OP_0";
            case OP_1: return "OP_1";
            case OP_RETURN: return "OP_RETURN";
            case OP_DUP: return "OP_DUP";
            case OP_EQUAL: return "OP_EQUAL";
            case OP_EQUALVERIFY: return "OP_EQUALVERIFY";
            case OP_HASH160: return "OP_HASH160";
            case OP_CHECKSIG: return "OP_CHECKSIG";
            default: return String.format("OP_0x%02x", op);
        }
    }

    private static int u(byte[] s, int i) {
        return s[i] & 0xFF;
    }
}
