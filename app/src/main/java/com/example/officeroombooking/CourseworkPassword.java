package com.example.officeroombooking;

import android.util.Base64;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/** New accounts store a salted verifier in the API's string password field. */
final class CourseworkPassword {
    private static final String PREFIX = "pbkdf2-sha1-v1$";
    private CourseworkPassword() { }

    static String encode(String password) throws GeneralSecurityException {
        byte[] salt = new byte[16];
        new SecureRandom().nextBytes(salt);
        return PREFIX + Base64.encodeToString(salt, Base64.NO_WRAP) + "$"
                + Base64.encodeToString(derive(password, salt), Base64.NO_WRAP);
    }

    static boolean matches(String password, String stored) throws GeneralSecurityException {
        if (!stored.startsWith(PREFIX)) {
            // Existing Swagger users have a plain string password.
            return !stored.startsWith("pbkdf2-") && MessageDigest.isEqual(
                    stored.getBytes(StandardCharsets.UTF_8), password.getBytes(StandardCharsets.UTF_8));
        }
        String[] parts = stored.split("\\$", -1);
        if (parts.length != 3) return false;
        try {
            byte[] salt = Base64.decode(parts[1], Base64.NO_WRAP);
            byte[] expected = Base64.decode(parts[2], Base64.NO_WRAP);
            return salt.length == 16 && expected.length == 32
                    && MessageDigest.isEqual(expected, derive(password, salt));
        } catch (IllegalArgumentException invalidEncoding) {
            return false;
        }
    }

    private static byte[] derive(String password, byte[] salt) throws GeneralSecurityException {
        // This PBKDF2 variant is available from the project's minimum Android version.
        PBEKeySpec key = new PBEKeySpec(password.toCharArray(), salt, 1300000, 256);
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1").generateSecret(key).getEncoded();
        } finally {
            key.clearPassword();
        }
    }
}
