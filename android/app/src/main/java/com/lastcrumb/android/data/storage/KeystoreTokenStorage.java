package com.lastcrumb.android.data.storage;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import androidx.annotation.Nullable;
import com.lastcrumb.android.data.model.UserRole;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.time.Instant;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/**
 * Encrypts the JWT at rest using Android Keystore (AES-256-GCM) with zero plaintext fallback.
 * Avoids deprecated EncryptedSharedPreferences while working across API 26+.
 */
public class KeystoreTokenStorage implements TokenStorage {

    private static final String ANDROID_KEYSTORE = "AndroidKeyStore";
    private static final String KEY_ALIAS = "lastcrumb_session_key_v1";
    private static final String TRANSFORMATION = "AES/GCM/NoPadding";
    private static final int GCM_TAG_BITS = 128;
    private static final int IV_BYTES = 12;

    private static final String PREFS_NAME = "lastcrumb_secure_session";
    private static final String KEY_ACCESS_TOKEN = "access_token_enc";
    private static final String KEY_EXPIRES_AT = "expires_at";
    private static final String KEY_USER_ID = "user_id";
    private static final String KEY_EMAIL = "email_enc";
    private static final String KEY_ROLE = "role";

    private final SharedPreferences prefs;

    public KeystoreTokenStorage(Context context) {
        this.prefs = context.getApplicationContext()
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    @Override
    public void saveSession(
            String accessToken, String expiresAtIso, long userId, String email, UserRole role) {
        prefs.edit()
                .putString(KEY_ACCESS_TOKEN, encrypt(accessToken))
                .putString(KEY_EXPIRES_AT, expiresAtIso)
                .putLong(KEY_USER_ID, userId)
                .putString(KEY_EMAIL, encrypt(email))
                .putString(KEY_ROLE, role.name())
                .apply();
    }

    @Nullable
    @Override
    public String getAccessToken() {
        return decryptOrNull(prefs.getString(KEY_ACCESS_TOKEN, null));
    }

    @Nullable
    @Override
    public String getExpiresAtIso() {
        return prefs.getString(KEY_EXPIRES_AT, null);
    }

    @Nullable
    @Override
    public String getEmail() {
        return decryptOrNull(prefs.getString(KEY_EMAIL, null));
    }

    @Nullable
    @Override
    public UserRole getRole() {
        String raw = prefs.getString(KEY_ROLE, null);
        if (raw == null) {
            return null;
        }
        try {
            return UserRole.valueOf(raw);
        } catch (IllegalArgumentException ex) {
            clear();
            return null;
        }
    }

    @Override
    public boolean hasValidSession(long nowEpochMillis) {
        String token = getAccessToken();
        String expiresAt = getExpiresAtIso();
        UserRole role = getRole();
        if (token == null || expiresAt == null || role == null) {
            return false;
        }
        try {
            return Instant.parse(expiresAt).toEpochMilli() > nowEpochMillis;
        } catch (Exception ex) {
            clear();
            return false;
        }
    }

    @Override
    public void clear() {
        prefs.edit().clear().apply();
    }

    private String encrypt(String plaintext) {
        try {
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey());
            byte[] iv = cipher.getIV();
            byte[] ciphertext = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));
            byte[] combined = new byte[iv.length + ciphertext.length];
            System.arraycopy(iv, 0, combined, 0, iv.length);
            System.arraycopy(ciphertext, 0, combined, iv.length, ciphertext.length);
            return Base64.encodeToString(combined, Base64.NO_WRAP);
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to encrypt session value with Android Keystore", ex);
        }
    }

    @Nullable
    private String decryptOrNull(@Nullable String encoded) {
        if (encoded == null) {
            return null;
        }
        try {
            byte[] combined = Base64.decode(encoded, Base64.NO_WRAP);
            if (combined.length <= IV_BYTES) {
                clear();
                return null;
            }
            byte[] iv = new byte[IV_BYTES];
            byte[] ciphertext = new byte[combined.length - IV_BYTES];
            System.arraycopy(combined, 0, iv, 0, IV_BYTES);
            System.arraycopy(combined, IV_BYTES, ciphertext, 0, ciphertext.length);

            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateSecretKey(), new GCMParameterSpec(GCM_TAG_BITS, iv));
            byte[] plainBytes = cipher.doFinal(ciphertext);
            return new String(plainBytes, StandardCharsets.UTF_8);
        } catch (Exception ex) {
            // Key invalidated (e.g. device lock reset or reinstall backup restore) — force re-login.
            clear();
            return null;
        }
    }

    private SecretKey getOrCreateSecretKey() throws Exception {
        KeyStore keyStore = KeyStore.getInstance(ANDROID_KEYSTORE);
        keyStore.load(null);
        KeyStore.Entry existing = keyStore.getEntry(KEY_ALIAS, null);
        if (existing instanceof KeyStore.SecretKeyEntry secretKeyEntry) {
            return secretKeyEntry.getSecretKey();
        }
        KeyGenerator keyGenerator = KeyGenerator.getInstance(
                KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE);
        KeyGenParameterSpec spec = new KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build();
        keyGenerator.init(spec);
        return keyGenerator.generateKey();
    }
}
