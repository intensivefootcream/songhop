package app.songhop;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

/** The home screen: how to use it, a paste box, and settings. Built in code, no layouts. */
public class MainActivity extends Activity {
    private static final int ACCENT = 0xFFFF5A7A;

    private Prefs prefs;
    private LinearLayout col;
    private EditText input;
    private float dp;

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        prefs = new Prefs(this);
        dp = getResources().getDisplayMetrics().density;

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        FrameLayout frame = new FrameLayout(this);
        col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        int pad = px(20);
        col.setPadding(pad, px(28), pad, px(40));
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER_HORIZONTAL);
        frame.addView(col, lp);
        scroll.addView(frame);
        setContentView(scroll);
        scroll.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> limitWidth(r - l));

        TextView title = text(R.string.app_name, 30, true);
        title.setTextColor(ACCENT);
        col.addView(title);
        TextView promise = text(R.string.promise, 17, false);
        promise.setPadding(0, px(4), 0, px(18));
        col.addView(promise);

        card(R.string.how_title, R.string.how_body);

        heading(R.string.paste_title);
        input = new EditText(this);
        input.setHint(R.string.paste_hint);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        input.setSingleLine(true);
        input.setMinHeight(px(52));
        col.addView(input, matchWrap());
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        Button paste = button(R.string.paste);
        paste.setOnClickListener(v -> pasteClipboard());
        Button go = button(R.string.convert);
        go.setOnClickListener(v -> openConverter(input.getText().toString()));
        LinearLayout.LayoutParams half = new LinearLayout.LayoutParams(0, px(56), 1);
        half.setMargins(0, px(6), px(6), 0);
        row.addView(paste, half);
        LinearLayout.LayoutParams half2 = new LinearLayout.LayoutParams(0, px(56), 1);
        half2.setMargins(px(6), px(6), 0, 0);
        row.addView(go, half2);
        col.addView(row);

        heading(R.string.target_title);
        col.addView(text(R.string.target_body, 15, false));
        Spinner spinner = new Spinner(this);
        String[] labels = new String[Music.Service.values().length + 1];
        labels[0] = getString(R.string.ask_every_time);
        for (int i = 0; i < Music.Service.values().length; i++) labels[i + 1] = Music.Service.values()[i].label;
        spinner.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, labels));
        Music.Service cur = Music.Service.byId(prefs.target());
        spinner.setSelection(cur == null ? 0 : cur.ordinal() + 1);
        spinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> p, View v, int pos, long id) {
                prefs.setTarget(pos == 0 ? Prefs.ASK : Music.Service.values()[pos - 1].id);
            }

            @Override
            public void onNothingSelected(AdapterView<?> p) {
            }
        });
        spinner.setMinimumHeight(px(52));
        col.addView(spinner, matchWrap());

        heading(R.string.list_title);
        for (Music.Service s : Music.Service.values()) {
            CheckBox cb = new CheckBox(this);
            cb.setText(s.label);
            cb.setTextSize(16);
            cb.setMinHeight(px(48));
            cb.setChecked(prefs.shown(s));
            cb.setOnCheckedChangeListener((b, on) -> prefs.setShown(s, on));
            col.addView(cb);
        }

        heading(R.string.links_title);
        col.addView(text(R.string.links_body, 15, false));

        heading(R.string.spotify_title);
        col.addView(text(R.string.spotify_body, 15, false));
        Button dash = button(R.string.spotify_dashboard);
        dash.setOnClickListener(v -> open("https://developer.spotify.com/dashboard"));
        col.addView(dash, buttonParams());
        EditText id = new EditText(this);
        id.setHint(R.string.client_id);
        id.setSingleLine(true);
        id.setText(prefs.spotifyId());
        col.addView(id, matchWrap());
        EditText secret = new EditText(this);
        secret.setHint(R.string.client_secret);
        secret.setSingleLine(true);
        secret.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        secret.setText(prefs.spotifySecret());
        col.addView(secret, matchWrap());
        Button save = button(R.string.save_test);
        save.setOnClickListener(v -> saveSpotify(id.getText().toString(), secret.getText().toString()));
        col.addView(save, buttonParams());

        heading(R.string.privacy_title);
        col.addView(text(R.string.privacy_body, 15, false));

        TextView ver = text(0, 13, false);
        ver.setText(getString(R.string.version, BuildConfig.VERSION_NAME));
        ver.setAlpha(0.6f);
        ver.setPadding(0, px(24), 0, 0);
        col.addView(ver);
        Button gh = button(R.string.project_page);
        gh.setOnClickListener(v -> open("https://github.com/intensivefootcream/songhop"));
        col.addView(gh, buttonParams());
    }

    private void saveSpotify(String id, String secret) {
        prefs.setSpotify(id, secret);
        if (id.trim().isEmpty() && secret.trim().isEmpty()) {
            Toast.makeText(this, R.string.spotify_cleared, Toast.LENGTH_SHORT).show();
            return;
        }
        Handler h = new Handler(Looper.getMainLooper());
        new Thread(() -> {
            String msg;
            try {
                Music.testSpotifyKey(id, secret);
                msg = getString(R.string.spotify_ok);
            } catch (Exception e) {
                msg = getString(R.string.spotify_bad, e.getMessage());
            }
            String m = msg;
            h.post(() -> Toast.makeText(this, m, Toast.LENGTH_LONG).show());
        }).start();
    }

    private void pasteClipboard() {
        ClipboardManager cm = getSystemService(ClipboardManager.class);
        ClipData clip = cm == null ? null : cm.getPrimaryClip();
        if (clip != null && clip.getItemCount() > 0) {
            CharSequence t = clip.getItemAt(0).coerceToText(this);
            if (t != null) input.setText(t);
        }
        if (input.getText().length() > 0) openConverter(input.getText().toString());
        else Toast.makeText(this, R.string.clipboard_empty, Toast.LENGTH_SHORT).show();
    }

    private void openConverter(String text) {
        if (Music.findUrl(text) == null) {
            Toast.makeText(this, R.string.no_link, Toast.LENGTH_LONG).show();
            return;
        }
        startActivity(new Intent(this, ShareActivity.class).putExtra(ShareActivity.EXTRA_TEXT, text));
    }

    private void open(String url) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (Exception e) {
            Toast.makeText(this, url, Toast.LENGTH_LONG).show();
        }
    }

    // ------------------------------------------------------------ view helpers

    private void limitWidth(int width) {
        int max = px(560);
        int w = Math.min(width, max);
        ViewGroup.LayoutParams lp = col.getLayoutParams();
        if (lp.width != w) {
            lp.width = w;
            col.setLayoutParams(lp);
        }
    }

    private TextView text(int res, int sp, boolean bold) {
        TextView t = new TextView(this);
        if (res != 0) t.setText(res);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setLineSpacing(0, 1.15f);
        return t;
    }

    private void heading(int res) {
        TextView h = text(res, 19, true);
        h.setPadding(0, px(26), 0, px(6));
        col.addView(h);
    }

    private void card(int titleRes, int bodyRes) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(px(16), px(14), px(16), px(16));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(px(18));
        boolean night = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
        bg.setColor(night ? 0xFF2A2440 : 0xFFF6EEF6);
        c.setBackground(bg);
        TextView t = text(titleRes, 17, true);
        t.setPadding(0, 0, 0, px(6));
        c.addView(t);
        c.addView(text(bodyRes, 16, false));
        col.addView(c, matchWrap());
    }

    private Button button(int res) {
        Button b = new Button(this);
        b.setText(res);
        b.setAllCaps(false);
        b.setTextSize(16);
        b.setMinHeight(px(52));
        return b;
    }

    private LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private LinearLayout.LayoutParams buttonParams() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(56));
        lp.setMargins(0, px(6), 0, px(6));
        return lp;
    }

    private int px(int v) {
        return Math.round(v * dp);
    }
}
