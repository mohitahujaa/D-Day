package com.dday.capture;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.widget.Toast;

/**
 * Invisible screen that sends one message to D-Day and closes:
 *  - Share sheet (SEND), "D-Day" in the text-selection menu (PROCESS_TEXT)
 *  - the quick tile (ACTION_CLIP): Android only lets the app read the clipboard
 *    while it has focus, so it waits for focus, reads it, and closes again.
 */
public class SendActivity extends Activity {
    static final String ACTION_CLIP = "com.dday.capture.CLIP";
    private boolean waitingForClip;
    private boolean handled;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        Intent i = getIntent();
        String action = i == null ? null : i.getAction();
        if (ACTION_CLIP.equals(action)) {
            waitingForClip = true; // read in onWindowFocusChanged
            return;
        }
        String text = null;
        if (Intent.ACTION_SEND.equals(action)) {
            CharSequence body = i.getCharSequenceExtra(Intent.EXTRA_TEXT);
            CharSequence subject = i.getCharSequenceExtra(Intent.EXTRA_SUBJECT);
            text = join(subject, body);
        } else if (Intent.ACTION_PROCESS_TEXT.equals(action)) {
            CharSequence sel = i.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT);
            text = sel == null ? null : sel.toString();
        }
        handled = true;
        send(this, text);
        finish();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (!hasFocus || !waitingForClip || handled) return;
        handled = true;
        send(this, readClipboard(this));
        finish();
    }

    static String readClipboard(Context c) {
        ClipboardManager cm = (ClipboardManager) c.getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm == null || !cm.hasPrimaryClip()) return null;
        ClipData clip = cm.getPrimaryClip();
        if (clip == null || clip.getItemCount() == 0) return null;
        CharSequence t = clip.getItemAt(0).coerceToText(c);
        return t == null ? null : t.toString();
    }

    private static String join(CharSequence subject, CharSequence body) {
        String s = subject == null ? "" : subject.toString().trim();
        String b = body == null ? "" : body.toString().trim();
        if (s.isEmpty() || b.contains(s)) return b;
        return b.isEmpty() ? s : s + "\n" + b;
    }

    /** Sends in the background and reports with a toast; queues it when offline. */
    static void send(Context ctx, String raw) {
        final Context c = ctx.getApplicationContext();
        final String text = raw == null ? "" : raw.trim();
        if (text.length() < 2) {
            toast(c, "Nothing to send: copy or select a message first.");
            return;
        }
        if (!Store.signedIn(c)) {
            toast(c, "Open the D-Day app and sign in with Google first.");
            Intent open = new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            try { c.startActivity(open); } catch (Exception ignored) { }
            return;
        }
        final String msg = text.length() > 20000 ? text.substring(0, 20000) : text;
        final long at = System.currentTimeMillis();
        toast(c, "Sending to D-Day…");
        new Thread(() -> {
            try {
                Google.flushQueue(c);
                Google.addTask(c, msg);
                Store.addSent(c, msg, at);
                toast(c, "Sent to D-Day ✓");
            } catch (Google.NetException e) {
                Store.enqueue(c, msg, at);
                toast(c, "No internet: saved, it will be sent next time.");
            } catch (Exception e) {
                toast(c, "D-Day: " + e.getMessage());
            }
        }, "dday-send").start();
    }

    static void toast(Context c, String text) {
        new android.os.Handler(android.os.Looper.getMainLooper())
                .post(() -> Toast.makeText(c, text, Toast.LENGTH_SHORT).show());
    }
}
