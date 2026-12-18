package com.hospital.management.security;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;

/**
 * Pure Java scrypt implementation (N=16384, r=8, p=1, dkLen=64)
 * compatible with Node.js crypto.scryptSync(password, salt, 64) stored as saltHex:hashHex.
 */
public final class ScryptUtil {

    private static final int N = 16384;
    private static final int R = 8;
    private static final int P = 1;
    private static final int DK_LEN = 64;
    private static final SecureRandom RANDOM = new SecureRandom();

    private ScryptUtil() {}

    public static String hashPassword(String password) {
        byte[] saltBytes = new byte[16];
        RANDOM.nextBytes(saltBytes);
        String saltHex = toHex(saltBytes);
        byte[] derived = scrypt(
                password.getBytes(StandardCharsets.UTF_8),
                saltHex.getBytes(StandardCharsets.UTF_8),
                N, R, P, DK_LEN
        );
        return saltHex + ":" + toHex(derived);
    }

    public static boolean verifyPassword(String password, String storedHash) {
        if (password == null || storedHash == null || !storedHash.contains(":")) {
            return false;
        }
        String[] parts = storedHash.split(":", 2);
        if (parts.length != 2) return false;
        String salt = parts[0];
        byte[] expected = fromHex(parts[1]);
        if (expected.length == 0) return false;

        byte[] derived = scrypt(
                password.getBytes(StandardCharsets.UTF_8),
                salt.getBytes(StandardCharsets.UTF_8),
                N, R, P, DK_LEN
        );
        return MessageDigest.isEqual(expected, derived);
    }

    private static byte[] scrypt(byte[] passwd, byte[] salt, int n, int r, int p, int dkLen) {
        try {
            int mfLen = 128 * r;
            byte[] b = pbkdf2HmacSha256(passwd, salt, p * mfLen);
            byte[] xy = new byte[2 * mfLen];
            byte[] v = new byte[n * mfLen];
            for (int i = 0; i < p; i++) {
                smix(b, i * mfLen, r, n, v, xy);
            }
            return pbkdf2HmacSha256(passwd, b, dkLen);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Scrypt failure", e);
        }
    }

    private static void smix(byte[] b, int bi, int r, int n, byte[] v, byte[] xy) {
        int xi = 0;
        int yi = 128 * r;
        System.arraycopy(b, bi, xy, xi, 128 * r);
        for (int i = 0; i < n; i++) {
            System.arraycopy(xy, xi, v, i * (128 * r), 128 * r);
            blockmixSalsa8(xy, xi, yi, r);
        }
        for (int i = 0; i < n; i++) {
            int j = integerify(xy, xi, r) & (n - 1);
            blockxor(v, j * (128 * r), xy, xi, 128 * r);
            blockmixSalsa8(xy, xi, yi, r);
        }
        System.arraycopy(xy, xi, b, bi, 128 * r);
    }

    private static void blockmixSalsa8(byte[] by, int bi, int yi, int r) {
        byte[] x = new byte[64];
        System.arraycopy(by, bi + (2 * r - 1) * 64, x, 0, 64);
        for (int i = 0; i < 2 * r; i++) {
            blockxor(by, bi + i * 64, x, 0, 64);
            salsa20Eight(x);
            System.arraycopy(x, 0, by, yi + i * 64, 64);
        }
        for (int i = 0; i < r; i++) {
            System.arraycopy(by, yi + (i * 2) * 64, by, bi + i * 64, 64);
            System.arraycopy(by, yi + (i * 2 + 1) * 64, by, bi + (i + r) * 64, 64);
        }
    }

    private static int integerify(byte[] b, int bi, int r) {
        int off = bi + (2 * r - 1) * 64;
        return (b[off] & 0xff)
                | ((b[off + 1] & 0xff) << 8)
                | ((b[off + 2] & 0xff) << 16)
                | ((b[off + 3] & 0xff) << 24);
    }

    private static void blockxor(byte[] s, int si, byte[] d, int di, int len) {
        for (int i = 0; i < len; i++) {
            d[di + i] ^= s[si + i];
        }
    }

    private static void salsa20Eight(byte[] b) {
        int[] b32 = new int[16];
        int[] x = new int[16];
        for (int i = 0; i < 16; i++) {
            int off = i * 4;
            b32[i] = (b[off] & 0xff)
                    | ((b[off + 1] & 0xff) << 8)
                    | ((b[off + 2] & 0xff) << 16)
                    | ((b[off + 3] & 0xff) << 24);
        }
        System.arraycopy(b32, 0, x, 0, 16);
        for (int i = 8; i > 0; i -= 2) {
            x[4] ^= Integer.rotateLeft(x[0] + x[12], 7);
            x[8] ^= Integer.rotateLeft(x[4] + x[0], 9);
            x[12] ^= Integer.rotateLeft(x[8] + x[4], 13);
            x[0] ^= Integer.rotateLeft(x[12] + x[8], 18);
            x[9] ^= Integer.rotateLeft(x[5] + x[1], 7);
            x[13] ^= Integer.rotateLeft(x[9] + x[5], 9);
            x[1] ^= Integer.rotateLeft(x[13] + x[9], 13);
            x[5] ^= Integer.rotateLeft(x[1] + x[13], 18);
            x[14] ^= Integer.rotateLeft(x[10] + x[6], 7);
            x[2] ^= Integer.rotateLeft(x[14] + x[10], 9);
            x[6] ^= Integer.rotateLeft(x[2] + x[14], 13);
            x[10] ^= Integer.rotateLeft(x[6] + x[2], 18);
            x[3] ^= Integer.rotateLeft(x[15] + x[11], 7);
            x[7] ^= Integer.rotateLeft(x[3] + x[15], 9);
            x[11] ^= Integer.rotateLeft(x[7] + x[3], 13);
            x[15] ^= Integer.rotateLeft(x[11] + x[7], 18);
            x[1] ^= Integer.rotateLeft(x[0] + x[3], 7);
            x[2] ^= Integer.rotateLeft(x[1] + x[0], 9);
            x[3] ^= Integer.rotateLeft(x[2] + x[1], 13);
            x[0] ^= Integer.rotateLeft(x[3] + x[2], 18);
            x[6] ^= Integer.rotateLeft(x[5] + x[4], 7);
            x[7] ^= Integer.rotateLeft(x[6] + x[5], 9);
            x[4] ^= Integer.rotateLeft(x[7] + x[6], 13);
            x[5] ^= Integer.rotateLeft(x[4] + x[7], 18);
            x[11] ^= Integer.rotateLeft(x[10] + x[9], 7);
            x[8] ^= Integer.rotateLeft(x[11] + x[10], 9);
            x[9] ^= Integer.rotateLeft(x[8] + x[11], 13);
            x[10] ^= Integer.rotateLeft(x[9] + x[8], 18);
            x[12] ^= Integer.rotateLeft(x[15] + x[14], 7);
            x[13] ^= Integer.rotateLeft(x[12] + x[15], 9);
            x[14] ^= Integer.rotateLeft(x[13] + x[12], 13);
            x[15] ^= Integer.rotateLeft(x[14] + x[13], 18);
        }
        for (int i = 0; i < 16; i++) {
            b32[i] += x[i];
            int off = i * 4;
            b[off] = (byte) b32[i];
            b[off + 1] = (byte) (b32[i] >>> 8);
            b[off + 2] = (byte) (b32[i] >>> 16);
            b[off + 3] = (byte) (b32[i] >>> 24);
        }
    }

    private static byte[] pbkdf2HmacSha256(byte[] password, byte[] salt, int dkLen) throws GeneralSecurityException {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(password, "HmacSHA256"));
        int hLen = 32;
        int blocks = (dkLen + hLen - 1) / hLen;
        byte[] dk = new byte[blocks * hLen];
        byte[] block = new byte[salt.length + 4];
        System.arraycopy(salt, 0, block, 0, salt.length);
        for (int i = 1; i <= blocks; i++) {
            block[salt.length] = (byte) (i >>> 24);
            block[salt.length + 1] = (byte) (i >>> 16);
            block[salt.length + 2] = (byte) (i >>> 8);
            block[salt.length + 3] = (byte) i;
            byte[] u = mac.doFinal(block);
            System.arraycopy(u, 0, dk, (i - 1) * hLen, hLen);
        }
        return Arrays.copyOf(dk, dkLen);
    }

    private static String toHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            sb.append(Character.forDigit((b >>> 4) & 0xF, 16));
            sb.append(Character.forDigit(b & 0xF, 16));
        }
        return sb.toString();
    }

    private static byte[] fromHex(String hex) {
        if (hex.length() % 2 != 0) return new byte[0];
        byte[] out = new byte[hex.length() / 2];
        for (int i = 0; i < out.length; i++) {
            int hi = Character.digit(hex.charAt(2 * i), 16);
            int lo = Character.digit(hex.charAt(2 * i + 1), 16);
            if (hi == -1 || lo == -1) return new byte[0];
            out[i] = (byte) ((hi << 4) | lo);
        }
        return out;
    }
}
