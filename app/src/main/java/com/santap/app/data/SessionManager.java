package com.santap.app.data;

import android.content.Context;
import android.content.SharedPreferences;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

public class SessionManager {
    private static final String PREF_NAME = "santap_local_session";
    private static final String KEY_IS_LOGGED_IN = "is_logged_in";
    private static final String KEY_NAME = "user_name";
    private static final String KEY_EMAIL = "user_email";
    private static final String KEY_PASSWORD = "user_password";
    private static final String KEY_INITIAL_PREFS = "initial_food_prefs";
    private static final String KEY_CAMPUS_PRESET = "use_campus_preset";

    private final SharedPreferences prefs;

    public SessionManager(Context context) {
        this.prefs = context.getApplicationContext().getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }

    public boolean isLoggedIn() {
        return prefs.getBoolean(KEY_IS_LOGGED_IN, false);
    }

    public void registerUser(String name, String email, String password, Set<String> foodPrefs) {
        prefs.edit()
                .putString(KEY_NAME, name)
                .putString(KEY_EMAIL, email)
                .putString(KEY_PASSWORD, hashPassword(password))
                .putStringSet(KEY_INITIAL_PREFS, foodPrefs != null ? new HashSet<>(foodPrefs) : new HashSet<>())
                .putBoolean(KEY_IS_LOGGED_IN, false)
                .apply();
    }

    public boolean loginUser(String email, String password) {
        String savedEmail = prefs.getString(KEY_EMAIL, "");
        String savedPass = prefs.getString(KEY_PASSWORD, "");
        String hashedInput = hashPassword(password);
        if (savedEmail.isEmpty()) {
            // Allow first-time local demo login if no user registered yet
            prefs.edit()
                    .putString(KEY_NAME, extractNameFromEmail(email))
                    .putString(KEY_EMAIL, email)
                    .putString(KEY_PASSWORD, hashedInput)
                    .putBoolean(KEY_IS_LOGGED_IN, true)
                    .apply();
            return true;
        }
        // Mendukung verifikasi hash SHA-256 serta migrasi transparan akun demo lama
        if (savedEmail.equalsIgnoreCase(email) && (savedPass.equals(hashedInput) || savedPass.equals(password))) {
            SharedPreferences.Editor editor = prefs.edit().putBoolean(KEY_IS_LOGGED_IN, true);
            if (!savedPass.equals(hashedInput)) {
                editor.putString(KEY_PASSWORD, hashedInput);
            }
            editor.apply();
            return true;
        }
        return false;
    }

    public void logout() {
        prefs.edit().putBoolean(KEY_IS_LOGGED_IN, false).apply();
    }

    public String getUserName() {
        return prefs.getString(KEY_NAME, "Mahasiswa ITS");
    }

    public String getUserEmail() {
        return prefs.getString(KEY_EMAIL, "user@santap.local");
    }

    public void updateProfileName(String newName) {
        prefs.edit().putString(KEY_NAME, newName).apply();
    }

    public void updateCredentials(String newEmail, String newPassword) {
        SharedPreferences.Editor editor = prefs.edit();
        if (newEmail != null && !newEmail.trim().isEmpty()) {
            editor.putString(KEY_EMAIL, newEmail.trim());
        }
        if (newPassword != null && !newPassword.trim().isEmpty()) {
            editor.putString(KEY_PASSWORD, hashPassword(newPassword.trim()));
        }
        editor.apply();
    }

    public Set<String> getInitialPrefs() {
        Set<String> defaults = new HashSet<>(Arrays.asList("Berkuah Hangat", "Hemat"));
        Set<String> stored = prefs.getStringSet(KEY_INITIAL_PREFS, defaults);
        return stored != null ? new HashSet<>(stored) : defaults;
    }

    public void setInitialPrefs(Set<String> newPrefs) {
        prefs.edit().putStringSet(KEY_INITIAL_PREFS, newPrefs != null ? new HashSet<>(newPrefs) : new HashSet<>()).apply();
    }

    private static String hashPassword(String rawPassword) {
        if (rawPassword == null) return "";
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(("santap_v1:" + rawPassword).getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(digest.length * 2 + 7);
            sb.append("sha256:");
            for (byte b : digest) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (Exception e) {
            return rawPassword;
        }
    }

    public boolean isCampusPresetEnabled() {
        return prefs.getBoolean(KEY_CAMPUS_PRESET, true);
    }

    public void setCampusPresetEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_CAMPUS_PRESET, enabled).apply();
    }

    private String extractNameFromEmail(String email) {
        int at = email.indexOf('@');
        if (at > 0) {
            String raw = email.substring(0, at);
            return raw.substring(0, 1).toUpperCase() + raw.substring(1);
        }
        return "Pengguna SANTAP";
    }
}
