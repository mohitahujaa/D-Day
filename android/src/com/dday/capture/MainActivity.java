package com.dday.capture;

import android.app.Activity;
import android.app.StatusBarManager;
import android.content.ComponentName;
import android.content.Intent;
import android.graphics.drawable.Icon;
import android.os.Build;
import android.os.Bundle;
import android.text.format.DateUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;


/** Setup screen: Google sign-in, quick tile, send clipboard, recent messages. */
public class MainActivity extends Activity {
    private LinearLayout root;
    private TextView status;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        ScrollView scroll = new ScrollView(this);
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(20);
        root.setPadding(pad, pad, pad, pad);
        scroll.addView(root);
        setContentView(scroll);
    }

    @Override
    protected void onResume() {
        super.onResume();
        render();
        if (Store.signedIn(this) && Store.queue(this).length() > 0) {
            new Thread(() -> {
                try { Google.flushQueue(this); } catch (Exception ignored) { }
                runOnUiThread(this::render);
            }).start();
        }
    }

    // ------------------------------------------------------------ UI
    private void render() {
        root.removeAllViews();
        TextView h = text("D-Day", 26);
        h.setTypeface(null, android.graphics.Typeface.BOLD);
        root.addView(h);
        status = text(Store.prefs(this).getString(SignInService.STATUS, ""), 14);
        root.addView(status);

        boolean signedIn = Store.signedIn(this);
        if (!signedIn) {
            root.addView(text("Sign in once. Messages go to the “D-Day” list in your Google Tasks; "
                    + "D-Day on your PC reads them with its local model.", 15));
            root.addView(button("Sign in with Google", v -> signIn()));
            return;
        }

        root.addView(text("Ways to send a message", 18));
        root.addView(text("• Copy it (e.g. in WhatsApp), pull down quick settings and tap the "
                + "“D-Day” tile.\n• Share → D-Day (SMS, Gmail, most apps).\n• Select text → ⋮ → D-Day.", 15));
        if (Build.VERSION.SDK_INT >= 33) root.addView(button("Add the quick tile", v -> addTile()));
        else root.addView(text("Add the tile: pull down quick settings → ✎ edit → drag “D-Day” in.", 14));
        root.addView(button("Send what I copied now", v -> SendActivity.send(this, SendActivity.readClipboard(this))));

        int queued = Store.queue(this).length();
        if (queued > 0) root.addView(text(queued + " message(s) waiting for internet.", 14));

        root.addView(text("Sent from this phone", 18));
        JSONArray sent = Store.sent(this);
        if (sent.length() == 0) root.addView(text("Nothing yet.", 14));
        for (int i = 0; i < sent.length(); i++) {
            JSONObject e = sent.optJSONObject(i);
            if (e == null) continue;
            String t = e.optString("text");
            if (t.length() > 160) t = t.substring(0, 157) + "…";
            CharSequence when = DateUtils.getRelativeTimeSpanString(e.optLong("at"));
            TextView row = text(when + "\n" + t, 14);
            row.setPadding(0, dp(8), 0, dp(8));
            root.addView(row);
        }
        root.addView(text("Status on the PC: see the D-Day dashboard (or Sent in the D-Day web app).", 13));
        root.addView(button("Sign out", v -> {
            try { Store.setRefreshToken(this, null); } catch (Exception ignored) { }
            Store.prefs(this).edit().remove(SignInService.STATUS).apply();
            render();
        }));
    }

    private TextView text(String s, int sp) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setPadding(0, dp(6), 0, dp(6));
        return t;
    }

    private Button button(String label, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setGravity(Gravity.CENTER);
        b.setOnClickListener(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(8);
        b.setLayoutParams(lp);
        return b;
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }

    private void setStatus(String s) {
        runOnUiThread(() -> { if (status != null) status.setText(s); });
    }

    private void addTile() {
        if (Build.VERSION.SDK_INT < 33) return;
        StatusBarManager sbm = getSystemService(StatusBarManager.class);
        sbm.requestAddTileService(new ComponentName(this, ClipTile.class), "D-Day",
                Icon.createWithResource(this, R.drawable.ic_tile), getMainExecutor(),
                result -> setStatus(result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED
                        || result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED
                        ? "Tile added. Copy something, pull down, tap D-Day." : "Tile not added."));
    }

    // ------------------------------------------------------------ Google sign-in
    private void signIn() {
        Store.prefs(this).edit().putString(SignInService.STATUS, "Opening Google sign-in…").apply();
        Intent i = new Intent(this, SignInService.class);
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(i); else startService(i);
        setStatus("Opening Google sign-in…");
    }

    private final android.content.SharedPreferences.OnSharedPreferenceChangeListener prefsListener = (prefs, key) -> {
        if (SignInService.STATUS.equals(key) || "rt".equals(key)) runOnUiThread(this::render);
    };

    @Override
    protected void onStart() {
        super.onStart();
        Store.prefs(this).registerOnSharedPreferenceChangeListener(prefsListener);
    }

    @Override
    protected void onStop() {
        Store.prefs(this).unregisterOnSharedPreferenceChangeListener(prefsListener);
        super.onStop();
    }
}
