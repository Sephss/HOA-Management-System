package com.example.hoamanagementsystem.Modules;

import android.util.Base64;

import java.security.MessageDigest;
import java.security.SecureRandom;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/**
 * Hashes and verifies PINs using PBKDF2 with a random salt.
 *
 * Stored format (one String, safe to save in Firebase):
 *     "<algorithm>:<iterations>:<saltBase64>:<hashBase64>"
 *
 * The raw PIN is never stored. Each user gets a different random salt,
 * so two users with the same PIN produce different hashes.
 *
 * NOTE: PBKDF2 is intentionally slow (~100-300 ms). Call hash() and verify()
 * from a background thread, not the UI thread.
 */
public final class PinHasher {

    private static final String ALG_SHA256 = "PBKDF2WithHmacSHA256"; // API 26+
    private static final String ALG_SHA1 = "PBKDF2WithHmacSHA1";     // older devices
    private static final int ITERATIONS = 120_000;
    private static final int SALT_BYTES = 16;
    private static final int KEY_BITS = 256;

    private PinHasher() {
    }

    /** Creates the hash to store in the database. */
    public static String hash(String pin) {
        byte[] salt = new byte[SALT_BYTES];
        new SecureRandom().nextBytes(salt);

        String algorithm = getAvailableAlgorithm();
        byte[] hash = pbkdf2(algorithm, pin.toCharArray(), salt, ITERATIONS);

        return algorithm + ":" + ITERATIONS + ":" + encode(salt) + ":" + encode(hash);
    }

    /** Checks an entered PIN against the stored hash string. */
    public static boolean verify(String enteredPin, String stored) {
        if (enteredPin == null || stored == null) return false;

        String[] parts = stored.split(":");
        if (parts.length != 4) return false;

        try {
            String algorithm = parts[0];
            int iterations = Integer.parseInt(parts[1]);
            byte[] salt = Base64.decode(parts[2], Base64.NO_WRAP);
            byte[] expected = Base64.decode(parts[3], Base64.NO_WRAP);

            byte[] actual = pbkdf2(algorithm, enteredPin.toCharArray(), salt, iterations);

            // Constant-time comparison (avoids timing attacks)
            return MessageDigest.isEqual(expected, actual);
        } catch (Exception e) {
            return false;
        }
    }

    private static String getAvailableAlgorithm() {
        try {
            SecretKeyFactory.getInstance(ALG_SHA256);
            return ALG_SHA256;
        } catch (Exception e) {
            return ALG_SHA1;
        }
    }

    private static byte[] pbkdf2(String algorithm, char[] pin, byte[] salt, int iterations) {
        PBEKeySpec spec = new PBEKeySpec(pin, salt, iterations, KEY_BITS);
        try {
            return SecretKeyFactory.getInstance(algorithm).generateSecret(spec).getEncoded();
        } catch (Exception e) {
            throw new RuntimeException("PIN hashing failed", e);
        } finally {
            spec.clearPassword();
        }
    }

    private static String encode(byte[] bytes) {
        return Base64.encodeToString(bytes, Base64.NO_WRAP);
    }
}