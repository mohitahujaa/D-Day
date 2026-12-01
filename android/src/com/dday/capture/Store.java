package com.dday.capture;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.nio.charset.StandardCharsets;
import java.security.KeyStore;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/** App storage. The Google refresh token is encrypted with a key kept in the Android Keystore. */
final class Store {
    private static final String KEY_ALIAS = "dday-token-key";
    private static final int MAX_SENT = 30;
    private static final int MAX_QUEUE = 50;

    private Store() {}

    static SharedPreferences prefs(Context c) {
        return c.getApplicationContext().getSharedPreferences("dday", Context.MODE_PRIVATE);
    }

    // ------------------------------------------------------------ refresh token (encrypted)
    private static SecretKey key() throws Exception {
        KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
        ks.load(null);
        if (ks.containsAlias(KEY_ALIAS)) return ((KeyStore.SecretKeyEntry) ks.getEntry(KEY_ALIAS, null)).getSecretKey();
        KeyGenerator gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        gen.init(new KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build());
        return gen.generateKey();
    }

    static void setRefreshToken(Context c, String token) throws Exception {
        if (token == null) {
            prefs(c).edit().remove("rt").remove("at").remove("at_exp").apply();
            return;
        }
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, key());
        byte[] iv = cipher.getIV();
        byte[] ct = cipher.doFinal(token.getBytes(StandardCharsets.UTF_8));
        byte[] all = new byte[iv.length + ct.length];
        System.arraycopy(iv, 0, all, 0, iv.length);
        System.arraycopy(ct, 0, all, iv.length, ct.length);
        prefs(c).edit().putString("rt", Base64.encodeToString(all, Base64.NO_WRAP)).apply();
    }

    static String refreshToken(Context c) {
        String stored = prefs(c).getString("rt", null);
        if (stored == null) return null;
        try {
            byte[] all = Base64.decode(stored, Base64.NO_WRAP);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, key(), new GCMParameterSpec(128, all, 0, 12));
            return new String(cipher.doFinal(all, 12, all.length - 12), StandardCharsets.UTF_8);
        } catch (Exception e) {
            return null; // key lost (e.g. restored to another phone): sign in again
        }
    }

    static boolean signedIn(Context c) {
        return refreshToken(c) != null;
    }

    // ------------------------------------------------------------ sent history + offline queue
    private static JSONArray list(Context c, String name) {
        try {
            return new JSONArray(prefs(c).getString(name, "[]"));
        } catch (Exception e) {
            return new JSONArray();
        }
    }

    private static void prepend(Context c, String name, JSONObject item, int max) {
        JSONArray old = list(c, name);
        JSONArray out = new JSONArray();
        out.put(item);
        for (int i = 0; i < old.length() && out.length() < max; i++) out.put(old.opt(i));
        prefs(c).edit().putString(name, out.toString()).apply();
    }

    static JSONObject entry(String text, long at) {
        JSONObject o = new JSONObject();
        try {
            o.put("text", text.length() > 2000 ? text.substring(0, 2000) : text);
            o.put("at", at);
        } catch (Exception ignored) { }
        return o;
    }

    static void addSent(Context c, String text, long at) {
        prepend(c, "sent", entry(text, at), MAX_SENT);
    }

    static JSONArray sent(Context c) {
        return list(c, "sent");
    }

    static synchronized void enqueue(Context c, String text, long at) {
        JSONArray q = list(c, "queue");
        q.put(entry(text, at));
        while (q.length() > MAX_QUEUE) q.remove(0);
        prefs(c).edit().putString("queue", q.toString()).apply();
    }

    static synchronized JSONArray queue(Context c) {
        return list(c, "queue");
    }

    static synchronized void dropFirstQueued(Context c) {
        JSONArray q = list(c, "queue");
        if (q.length() > 0) q.remove(0);
        prefs(c).edit().putString("queue", q.toString()).apply();
    }
}
