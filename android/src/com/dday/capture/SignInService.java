package com.dday.capture;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.net.Uri;
import android.os.Build;
import android.os.IBinder;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

/**
 * Google sign-in, loopback flow. While Chrome shows Google's page, Android would
 * freeze a background app, so the tiny local server that receives Google's
 * redirect runs in this short foreground service (with a notification).
 * It listens only for connections from the phone itself (loopback).
 */
public class SignInService extends Service {
    static final String STATUS = "signin_status";
    private static final String CHANNEL = "signin";
    private static final int TIMEOUT_MS = 170_000; // shortService limit is ~3 minutes
    private volatile ServerSocket server;
    private volatile boolean running;

    @Override
    public IBinder onBind(Intent intent) { return null; }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (running) return START_NOT_STICKY;
        running = true;
        goForeground();
        try {
            // Wildcard (IPv4 + IPv6) so both 127.0.0.1 and localhost work; non-loopback peers are rejected below.
            server = new ServerSocket(0, 4);
            server.setSoTimeout(TIMEOUT_MS);
            String redirect = "http://127.0.0.1:" + server.getLocalPort();
            String verifier = Google.randomToken();
            String state = Google.randomToken();
            Uri uri = Google.authUri(this, redirect, verifier, state);
            Intent browse = new Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(browse);
            setStatus("Waiting for Google sign-in…");
            new Thread(() -> waitForCode(redirect, verifier, state), "dday-signin").start();
        } catch (Exception e) {
            setStatus("Sign-in failed: " + e.getMessage());
            finish();
        }
        return START_NOT_STICKY;
    }

    private void goForeground() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel(CHANNEL, "Google sign-in", NotificationManager.IMPORTANCE_LOW));
        Notification n = new Notification.Builder(this, CHANNEL)
                .setSmallIcon(R.drawable.ic_tile)
                .setContentTitle("D-Day")
                .setContentText("Finishing Google sign-in…")
                .setOngoing(true)
                .build();
        if (Build.VERSION.SDK_INT >= 34) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SHORT_SERVICE);
        else startForeground(1, n);
    }

    private void waitForCode(String redirect, String verifier, String state) {
        try {
            String code = null, error = null;
            while (code == null && error == null) {
                try (Socket s = server.accept()) {
                    InetAddress peer = s.getInetAddress();
                    if (peer == null || !peer.isLoopbackAddress()) continue; // only this phone
                    BufferedReader in = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
                    String line = in.readLine(); // GET /?code=...&state=... HTTP/1.1
                    String path = line != null && line.split(" ").length > 1 ? line.split(" ")[1] : "/";
                    Uri req = Uri.parse("http://x" + path);
                    boolean ours = state.equals(req.getQueryParameter("state"));
                    if (ours) {
                        code = req.getQueryParameter("code");
                        if (code == null) error = String.valueOf(req.getQueryParameter("error"));
                    }
                    respond(s, ours && code != null);
                }
            }
            if (error != null) {
                setStatus("Sign-in cancelled (" + error + ").");
                return;
            }
            setStatus("Finishing sign-in…");
            Google.exchangeCode(this, code, verifier, redirect);
            setStatus("Signed in. Messages you send go to Google Tasks → your PC.");
            SendActivity.toast(this, "D-Day: signed in ✓");
        } catch (java.net.SocketTimeoutException e) {
            setStatus("Sign-in timed out. Tap Sign in again.");
        } catch (Exception e) {
            setStatus("Sign-in failed: " + e.getMessage());
        } finally {
            finish();
        }
    }

    private static void respond(Socket s, boolean ok) throws Exception {
        String back = "intent://open#Intent;scheme=dday;package=com.dday.capture;end";
        String page = ok
                ? "<h2>D-Day is connected ✓</h2><p><a href='" + back + "' style='font-size:20px'>Return to D-Day</a></p>"
                : "<h2>Sign-in didn't finish.</h2><p><a href='" + back + "'>Return to D-Day</a> and try again.</p>";
        byte[] body = ("<!doctype html><meta charset=utf-8><meta name=viewport content='width=device-width'>"
                + "<body style='font-family:sans-serif;padding:24px'>" + page).getBytes(StandardCharsets.UTF_8);
        OutputStream out = s.getOutputStream();
        out.write(("HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: " + body.length
                + "\r\nCache-Control: no-store\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
        out.write(body);
        out.flush();
    }

    private void setStatus(String s) {
        Store.prefs(this).edit().putString(STATUS, s).apply();
    }

    private void finish() {
        running = false;
        ServerSocket sv = server;
        server = null;
        if (sv != null) try { sv.close(); } catch (Exception ignored) { }
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf();
    }

    @Override
    public void onTimeout(int startId) { // Android 14+: shortService ran out of time
        setStatus("Sign-in timed out. Tap Sign in again.");
        finish();
    }

    @Override
    public void onDestroy() {
        ServerSocket sv = server;
        if (sv != null) try { sv.close(); } catch (Exception ignored) { }
        super.onDestroy();
    }
}
