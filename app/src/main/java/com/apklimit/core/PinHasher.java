package com.apklimit.core;

import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/**
 * Salted PBKDF2 hashing for the settings PIN; the PIN itself is never stored.
 * Approach taken from MasterPasswordManager in SelfLock (MIT, see THIRD_PARTY_NOTICES).
 */
public final class PinHasher {
    public static final int MIN_LENGTH = 4;
    public static final int MAX_LENGTH = 8;
    private static final int ITERATIONS = 60_000;
    private static final int KEY_BITS = 256;

    private PinHasher() { }

    public static boolean isValidPin(String pin) {
        return pin != null && pin.matches("[0-9]{" + MIN_LENGTH + "," + MAX_LENGTH + "}");
    }

    public static byte[] newSalt() {
        byte[] salt = new byte[16];
        new SecureRandom().nextBytes(salt);
        return salt;
    }

    public static byte[] hash(String pin, byte[] salt) {
        PBEKeySpec spec = new PBEKeySpec(pin.toCharArray(), salt, ITERATIONS, KEY_BITS);
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                .generateSecret(spec).getEncoded();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("PBKDF2 is not available", e);
        } finally {
            spec.clearPassword();
        }
    }

    public static boolean matches(String pin, byte[] salt, byte[] expected) {
        return pin != null && MessageDigest.isEqual(hash(pin, salt), expected);
    }
}
