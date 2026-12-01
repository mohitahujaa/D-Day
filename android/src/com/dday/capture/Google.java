package com.dday.capture;

import android.content.Context;
import android.net.Uri;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;

/**
 * Google sign-in (OAuth 2.0 loopback flow with PKCE, the same Desktop client the
 * PC uses) and the one Google Tasks call D-Day needs: add a message to the
 * "D-Day" list, which the PC imports. Scope: Google Tasks only.
 */
final class Google {
    static final String SCOPE = "https://www.googleapis.com/auth/tasks";
    private static final String AUTH = "https://accounts.google.com/o/oauth2/v2/auth";
    private static final String TOKEN = "https://oauth2.googleapis.com/token";
    private static final String TASKS = "https://tasks.googleapis.com/tasks/v1";
    private static final String LIST_NAME = "D-Day";

    static class AuthException extends Exception { AuthException(String m) { super(m); } }
    static class NetException extends Exception { NetException(String m) { super(m); } }

    private Google() {}

    // ------------------------------------------------------------ OAuth client (assets/oauth.json, added at build time)
    private static JSONObject client(Context c) throws IOException {
        try (InputStream in = c.getAssets().open("oauth.json")) {
            return new JSONObject(new String(readAll(in), StandardCharsets.UTF_8));
        } catch (org.json.JSONException e) {
            throw new IOException("Bad oauth.json");
        }
    }

    static String randomToken() {
        byte[] b = new byte[32];
        new SecureRandom().nextBytes(b);
        return Base64.encodeToString(b, Base64.URL_SAFE | Base64.NO_PADDING | Base64.NO_WRAP);
    }

    static String challenge(String verifier) throws Exception {
        byte[] d = MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.US_ASCII));
        return Base64.encodeToString(d, Base64.URL_SAFE | Base64.NO_PADDING | Base64.NO_WRAP);
    }

    static Uri authUri(Context c, String redirect, String verifier, String state) throws Exception {
        return Uri.parse(AUTH).buildUpon()
                .appendQueryParameter("client_id", client(c).getString("client_id"))
                .appendQueryParameter("redirect_uri", redirect)
                .appendQueryParameter("response_type", "code")
                .appendQueryParameter("scope", SCOPE)
                .appendQueryParameter("code_challenge", challenge(verifier))
                .appendQueryParameter("code_challenge_method", "S256")
                .appendQueryParameter("access_type", "offline")
                .appendQueryParameter("prompt", "consent")
                .appendQueryParameter("state", state)
                .build();
    }

    static void exchangeCode(Context c, String code, String verifier, String redirect) throws Exception {
        JSONObject cl = client(c);
        JSONObject r = post(TOKEN, "code=" + enc(code) + "&client_id=" + enc(cl.getString("client_id"))
                + "&client_secret=" + enc(cl.getString("client_secret")) + "&redirect_uri=" + enc(redirect)
                + "&grant_type=authorization_code&code_verifier=" + enc(verifier));
        if (!r.optString("scope").contains(SCOPE)) throw new AuthException("Please allow access to Google Tasks.");
        String rt = r.optString("refresh_token", null);
        if (rt == null) throw new AuthException("Google didn't return a sign-in token. Try again.");
        Store.setRefreshToken(c, rt);
        cacheAccess(c, r);
    }

    private static void cacheAccess(Context c, JSONObject r) {
        Store.prefs(c).edit().putString("at", r.optString("access_token"))
                .putLong("at_exp", System.currentTimeMillis() + r.optLong("expires_in", 3600) * 1000L).apply();
    }

    static String accessToken(Context c, boolean forceRefresh) throws Exception {
        long exp = Store.prefs(c).getLong("at_exp", 0);
        String at = Store.prefs(c).getString("at", null);
        if (!forceRefresh && at != null && exp - 60_000 > System.currentTimeMillis()) return at;
        String rt = Store.refreshToken(c);
        if (rt == null) throw new AuthException("Open D-Day and sign in with Google first.");
        JSONObject cl = client(c);
        JSONObject r;
        try {
            r = post(TOKEN, "refresh_token=" + enc(rt) + "&client_id=" + enc(cl.getString("client_id"))
                    + "&client_secret=" + enc(cl.getString("client_secret")) + "&grant_type=refresh_token");
        } catch (AuthException e) {
            Store.setRefreshToken(c, null); // revoked or expired: sign in again
            throw new AuthException("Google sign-in expired. Open D-Day and sign in again.");
        }
        cacheAccess(c, r);
        return r.getString("access_token");
    }

    // ------------------------------------------------------------ Google Tasks
    private static String listId(Context c, String token) throws Exception {
        String cached = Store.prefs(c).getString("list_id", null);
        if (cached != null) return cached;
        String page = "";
        do {
            JSONObject data = call("GET", TASKS + "/users/@me/lists?maxResults=100"
                    + (page.isEmpty() ? "" : "&pageToken=" + enc(page)), token, null);
            JSONArray items = data.optJSONArray("items");
            for (int i = 0; items != null && i < items.length(); i++) {
                JSONObject l = items.getJSONObject(i);
                if (LIST_NAME.equalsIgnoreCase(l.optString("title").trim())) {
                    Store.prefs(c).edit().putString("list_id", l.getString("id")).apply();
                    return l.getString("id");
                }
            }
            page = data.optString("nextPageToken", "");
        } while (!page.isEmpty());
        JSONObject created = call("POST", TASKS + "/users/@me/lists", token, new JSONObject().put("title", LIST_NAME));
        Store.prefs(c).edit().putString("list_id", created.getString("id")).apply();
        return created.getString("id");
    }

    /** Same format as the share app: first line as the title, the whole message in the details. */
    static JSONObject taskFor(String text) throws Exception {
        String title = text.trim();
        for (String line : text.split("\n")) {
            if (!line.trim().isEmpty()) { title = line.trim(); break; }
        }
        if (title.length() > 120) title = title.substring(0, 117).trim() + "…";
        JSONObject t = new JSONObject().put("title", title);
        if (!text.trim().equals(title)) t.put("notes", text.length() > 8000 ? text.substring(0, 8000) : text);
        return t;
    }

    static void addTask(Context c, String text) throws Exception {
        String token = accessToken(c, false);
        try {
            call("POST", TASKS + "/lists/" + listId(c, token) + "/tasks", token, taskFor(text));
        } catch (HttpException e) {
            if (e.status == 401) {
                token = accessToken(c, true);
                call("POST", TASKS + "/lists/" + listId(c, token) + "/tasks", token, taskFor(text));
            } else if (e.status == 404) { // list deleted on the phone: recreate once
                Store.prefs(c).edit().remove("list_id").apply();
                call("POST", TASKS + "/lists/" + listId(c, token) + "/tasks", token, taskFor(text));
            } else {
                throw e;
            }
        }
    }

    /** Sends queued messages first; stops at the first network problem. */
    static int flushQueue(Context c) throws Exception {
        int sent = 0;
        while (Store.queue(c).length() > 0) {
            JSONObject item = Store.queue(c).getJSONObject(0);
            addTask(c, item.getString("text"));
            Store.addSent(c, item.getString("text"), item.optLong("at", System.currentTimeMillis()));
            Store.dropFirstQueued(c);
            sent++;
        }
        return sent;
    }

    // ------------------------------------------------------------ HTTP
    static class HttpException extends Exception {
        final int status;
        HttpException(int status, String m) { super(m); this.status = status; }
    }

    private static JSONObject post(String url, String form) throws Exception {
        HttpURLConnection con = open(url, "POST");
        con.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
        int status = send(con, form.getBytes(StandardCharsets.UTF_8));
        String body = body(con, status);
        if (status == 400 || status == 401) throw new AuthException("Google sign-in failed.");
        if (status >= 300) throw new NetException("Google sign-in error (HTTP " + status + ").");
        return new JSONObject(body);
    }

    private static JSONObject call(String method, String url, String token, JSONObject json) throws Exception {
        HttpURLConnection con = open(url, method);
        con.setRequestProperty("Authorization", "Bearer " + token);
        int status;
        if (json != null) {
            con.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            status = send(con, json.toString().getBytes(StandardCharsets.UTF_8));
        } else {
            status = statusOf(con);
        }
        String body = body(con, status);
        if (status >= 300) {
            String low = body.toLowerCase();
            if (status == 403 && (low.contains("accessnotconfigured") || low.contains("service_disabled") || low.contains("has not been used"))) {
                throw new HttpException(status, "The Google Tasks API is off in your Google Cloud project.");
            }
            throw new HttpException(status, "Google Tasks error (HTTP " + status + ").");
        }
        return body.isEmpty() ? new JSONObject() : new JSONObject(body);
    }

    private static HttpURLConnection open(String url, String method) throws NetException {
        try {
            HttpURLConnection con = (HttpURLConnection) new URL(url).openConnection();
            con.setRequestMethod(method);
            con.setConnectTimeout(15000);
            con.setReadTimeout(20000);
            return con;
        } catch (IOException e) {
            throw new NetException("No internet connection.");
        }
    }

    private static int send(HttpURLConnection con, byte[] data) throws NetException {
        try {
            con.setDoOutput(true);
            try (OutputStream out = con.getOutputStream()) { out.write(data); }
            return con.getResponseCode();
        } catch (IOException e) {
            throw new NetException("No internet connection.");
        }
    }

    private static int statusOf(HttpURLConnection con) throws NetException {
        try {
            return con.getResponseCode();
        } catch (IOException e) {
            throw new NetException("No internet connection.");
        }
    }

    private static String body(HttpURLConnection con, int status) {
        try (InputStream in = status >= 400 ? con.getErrorStream() : con.getInputStream()) {
            return in == null ? "" : new String(readAll(in), StandardCharsets.UTF_8);
        } catch (IOException e) {
            return "";
        }
    }

    static byte[] readAll(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        return out.toByteArray();
    }

    static String enc(String s) {
        try {
            return URLEncoder.encode(s, "UTF-8");
        } catch (Exception e) {
            return s;
        }
    }
}
