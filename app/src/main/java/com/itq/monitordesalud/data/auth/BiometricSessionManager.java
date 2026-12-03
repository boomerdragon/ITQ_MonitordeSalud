package com.itq.monitordesalud.data.auth;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.security.crypto.EncryptedSharedPreferences;
import androidx.security.crypto.MasterKey;

import java.io.IOException;
import java.security.GeneralSecurityException;

/**
 * Gestor de sesiones seguras protegido por cifrado en hardware mediante {@link EncryptedSharedPreferences}.
 * Permite almacenar y recuperar credenciales y métodos de inicio de sesión para habilitar el acceso biométrico rápido.
 *
 * @author ITQ - Monitor de Salud
 */
public class BiometricSessionManager {
    private static final String PREF_NAME = "secure_biometric_session";
    private static final String KEY_EMAIL = "saved_email";
    private static final String KEY_PASSWORD = "saved_password";
    private static final String KEY_PROVIDER = "saved_provider";
    private static final String KEY_HAS_BIOMETRIC = "has_biometric";

    private final SharedPreferences encryptedPrefs;

    public BiometricSessionManager(@NonNull Context context) {
        SharedPreferences prefs;
        try {
            MasterKey masterKey = new MasterKey.Builder(context)
                    .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                    .build();

            prefs = EncryptedSharedPreferences.create(
                    context,
                    PREF_NAME,
                    masterKey,
                    EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                    EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            );
        } catch (GeneralSecurityException | IOException e) {
            e.printStackTrace();
            prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        }
        this.encryptedPrefs = prefs;
    }

    public void saveEmailCredentials(@NonNull String email, @NonNull String password) {
        encryptedPrefs.edit()
                .putString(KEY_EMAIL, email)
                .putString(KEY_PASSWORD, password)
                .putString(KEY_PROVIDER, "email")
                .putBoolean(KEY_HAS_BIOMETRIC, true)
                .apply();
    }

    public void saveOAuthSession(@Nullable String email, @NonNull String provider) {
        encryptedPrefs.edit()
                .putString(KEY_EMAIL, email)
                .remove(KEY_PASSWORD)
                .putString(KEY_PROVIDER, provider)
                .putBoolean(KEY_HAS_BIOMETRIC, true)
                .apply();
    }

    @Nullable
    public String getSavedEmail() {
        return encryptedPrefs.getString(KEY_EMAIL, null);
    }

    @Nullable
    public String getSavedPassword() {
        return encryptedPrefs.getString(KEY_PASSWORD, null);
    }

    @NonNull
    public String getSavedProvider() {
        String provider = encryptedPrefs.getString(KEY_PROVIDER, "email");
        return provider != null ? provider : "email";
    }

    public boolean hasBiometricSession() {
        return encryptedPrefs.getBoolean(KEY_HAS_BIOMETRIC, false);
    }

    public void clear() {
        encryptedPrefs.edit().clear().apply();
    }
}
