package app.songhop;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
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
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

/** The home screen: a visual guide, your friends' apps (with optional keys for exact links) and settings. Built in code. */
public class MainActivity extends Activity {
    static final String SPOTIFY_REDIRECT = "https://github.com/intensivefootcream/songhop";
    private static final String SPOTIFY_DASHBOARD = "https://developer.spotify.com/dashboard";
    private static final String TIDAL_DASHBOARD = "https://developer.tidal.com/dashboard";
    private static final int ACCENT = 0xFFFF5A7A;
    private static final int GOOD = 0xFF2E9E5B;

    private Prefs prefs;
    private LinearLayout col;
    private EditText input;
    private float dp;
    private boolean night;

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        prefs = new Prefs(this);
        dp = getResources().getDisplayMetrics().density;
        night = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        FrameLayout frame = new FrameLayout(this);
        col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(px(20), px(24), px(20), px(40));
        frame.addView(col, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL));
        scroll.addView(frame);
        setContentView(scroll);
        scroll.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> limitWidth(r - l));

        header();
        howItWorks();
        friendsApps();
        settings();
        pasteSection();
        footer();
    }

    // ---------------------------------------------------------------- sections

    private void header() {
        LinearLayout row = hrow();
        row.setGravity(Gravity.CENTER_VERTICAL);
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.mipmap.ic_launcher);
        row.addView(logo, new LinearLayout.LayoutParams(px(64), px(64)));
        LinearLayout texts = vcol();
        texts.setPadding(px(14), 0, 0, 0);
        TextView title = text(getString(R.string.app_name), 28, true);
        title.setTextColor(ACCENT);
        texts.addView(title);
        texts.addView(text(getString(R.string.promise), 16, false));
        row.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        col.addView(row);
    }

    private void howItWorks() {
        heading(R.string.how_title);
        LinearLayout steps = hrow();
        steps.addView(step("🎵", R.string.step1), weight());
        steps.addView(arrow());
        steps.addView(step("🔁", R.string.step2), weight());
        steps.addView(arrow());
        steps.addView(step("💬", R.string.step3), weight());
        col.addView(steps);
        callout("💡", R.string.tip_share, ACCENT);
    }

    private void settings() {
        heading(R.string.settings_title);
        LinearLayout c = card();
        c.addView(text(getString(R.string.target_title), 16, true));
        TextView hint = text(getString(R.string.target_body), 14, false);
        hint.setAlpha(0.75f);
        c.addView(hint);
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
        c.addView(spinner, matchWrap(0));
        col.addView(c, matchWrap(px(8)));
    }

    /** One row per app: tick to show it in the share list, see what your friend gets, make it exact. */
    private void friendsApps() {
        heading(R.string.apps_title);
        TextView sub = text(getString(R.string.apps_body), 14, false);
        sub.setAlpha(0.8f);
        sub.setPadding(0, 0, 0, px(8));
        col.addView(sub);
        LinearLayout c = card();
        Music.Service[] all = Music.Service.values();
        for (int i = 0; i < all.length; i++) {
            if (i > 0) {
                View line = new View(this);
                line.setBackgroundColor(night ? 0x22FFFFFF : 0x14000000);
                c.addView(line, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, px(1) / 2)));
            }
            c.addView(appRow(all[i]));
        }
        col.addView(c);
    }

    private View appRow(Music.Service s) {
        LinearLayout box = vcol();
        LinearLayout row = hrow();
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(px(56));

        CheckBox cb = new CheckBox(this);
        cb.setChecked(prefs.shown(s));
        cb.setContentDescription(getString(R.string.show_in_list, s.label));
        cb.setOnCheckedChangeListener((b, on) -> prefs.setShown(s, on));
        row.addView(cb);

        View dot = new View(this);
        dot.setBackground(rounded(Prefs.color(s), 6));
        LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(px(12), px(12));
        dl.setMargins(px(2), 0, px(10), 0);
        row.addView(dot, dl);

        LinearLayout names = vcol();
        names.setPadding(0, px(6), 0, px(6));
        names.addView(text(s == Music.Service.UNIVERSAL ? getString(R.string.any_app) : s.label, 16, true));
        row.addView(names, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));

        TextView chip = new TextView(this);
        row.addView(chip);
        box.addView(row);

        if (s == Music.Service.SPOTIFY || s == Music.Service.TIDAL) {
            TextView make = new TextView(this);
            LinearLayout.LayoutParams ml = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            ml.setMargins(0, px(4), 0, 0);
            names.addView(make, ml);
            Runnable refresh = () -> {
                setChip(chip, s);
                boolean on = prefs.hasKey(s);
                outlinedPill(make, getString(on ? R.string.key_saved : R.string.make_exact), on ? 0xFF8A8494 : ACCENT);
            };
            View panel = s == Music.Service.SPOTIFY ? spotifyPanel(refresh) : tidalPanel(refresh);
            panel.setVisibility(View.GONE);
            make.setOnClickListener(v -> panel.setVisibility(panel.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE));
            box.addView(panel);
            refresh.run();
        } else {
            setChip(chip, s);
        }
        return box;
    }

    private void setChip(TextView chip, Music.Service s) {
        Boolean exact = prefs.exact(s);
        if (exact == null) pill(chip, getString(R.string.chip_any), ACCENT);
        else if (exact) pill(chip, getString(R.string.chip_exact), GOOD);
        else pill(chip, getString(R.string.chip_search), 0xFF8A8494);
    }

    private View spotifyPanel(Runnable onSaved) {
        LinearLayout body = vcol();
        body.setPadding(px(4), 0, 0, px(14));
        TextView needs = text(getString(R.string.sp_needs), 14, false);
        needs.setAlpha(0.8f);
        body.addView(needs);

        body.addView(stepTitle(1, R.string.sp_step1));
        Button open = button(R.string.sp_open_dashboard);
        open.setOnClickListener(v -> open(SPOTIFY_DASHBOARD));
        body.addView(open, buttonParams());

        body.addView(stepTitle(2, R.string.sp_step2));
        body.addView(fieldLabel(R.string.sp_app_name));
        body.addView(copyRow(getString(R.string.app_name)));
        body.addView(fieldLabel(R.string.sp_app_description));
        body.addView(copyRow(getString(R.string.sp_description_value)));
        body.addView(fieldLabel(R.string.sp_redirect));
        body.addView(copyRow(SPOTIFY_REDIRECT));
        body.addView(fieldLabel(R.string.sp_api));
        body.addView(text("☑  Web API", 16, true));
        TextView save = text(getString(R.string.sp_step2_end), 15, false);
        save.setPadding(0, px(8), 0, 0);
        body.addView(save);

        body.addView(stepTitle(3, R.string.sp_step3));
        keyFields(body, prefs.spotifyId(), prefs.spotifySecret(), R.string.sp_privacy, (id, secret) -> {
            prefs.setSpotify(id, secret);
            onSaved.run();
            testKey(id, secret, true);
        });
        return body;
    }

    private View tidalPanel(Runnable onSaved) {
        LinearLayout body = vcol();
        body.setPadding(px(4), 0, 0, px(14));
        TextView needs = text(getString(R.string.td_needs), 14, false);
        needs.setAlpha(0.8f);
        body.addView(needs);

        body.addView(stepTitle(1, R.string.td_step1));
        Button open = button(R.string.sp_open_dashboard);
        open.setOnClickListener(v -> open(TIDAL_DASHBOARD));
        body.addView(open, buttonParams());

        body.addView(stepTitle(2, R.string.td_step2));
        body.addView(copyRow(getString(R.string.app_name)));
        body.addView(fieldLabel(R.string.td_redirect));
        body.addView(copyRow(SPOTIFY_REDIRECT));

        body.addView(stepTitle(3, R.string.td_step3));
        keyFields(body, prefs.tidalId(), prefs.tidalSecret(), R.string.td_privacy, (id, secret) -> {
            prefs.setTidal(id, secret);
            onSaved.run();
            testKey(id, secret, false);
        });
        return body;
    }

    private interface KeySaver {
        void save(String id, String secret);
    }

    /** Step 4: the two fields with Paste buttons, then Save and test. */
    private void keyFields(LinearLayout body, String idValue, String secretValue, int privacyRes, KeySaver saver) {
        body.addView(stepTitle(4, R.string.sp_step4));
        EditText id = new EditText(this);
        id.setHint(R.string.client_id);
        id.setSingleLine(true);
        id.setText(idValue);
        body.addView(pasteRow(id));
        EditText secret = new EditText(this);
        secret.setHint(R.string.client_secret);
        secret.setSingleLine(true);
        secret.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        secret.setText(secretValue);
        body.addView(pasteRow(secret));
        Button test = button(R.string.save_test);
        test.setOnClickListener(v -> saver.save(id.getText().toString().trim(), secret.getText().toString().trim()));
        body.addView(test, buttonParams());
        TextView privacy = text(getString(privacyRes), 13, false);
        privacy.setAlpha(0.7f);
        body.addView(privacy);
    }

    private void pasteSection() {
        LinearLayout body = vcol();
        TextView note = text(getString(R.string.paste_note), 14, false);
        note.setAlpha(0.8f);
        body.addView(note);
        input = new EditText(this);
        input.setHint(R.string.paste_hint);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        input.setSingleLine(true);
        input.setMinHeight(px(52));
        body.addView(input, matchWrap(0));
        LinearLayout row = hrow();
        Button paste = button(R.string.paste);
        paste.setOnClickListener(v -> pasteClipboard());
        Button go = button(R.string.convert);
        go.setOnClickListener(v -> openConverter(input.getText().toString()));
        LinearLayout.LayoutParams a = new LinearLayout.LayoutParams(0, px(56), 1);
        a.setMargins(0, px(6), px(6), 0);
        LinearLayout.LayoutParams b = new LinearLayout.LayoutParams(0, px(56), 1);
        b.setMargins(px(6), px(6), 0, 0);
        row.addView(paste, a);
        row.addView(go, b);
        body.addView(row);
        LinearLayout c = card();
        c.addView(expander(getString(R.string.paste_title), null, body, false));
        col.addView(c, matchWrap(px(12)));
    }

    private void footer() {
        TextView p = text("🔒  " + getString(R.string.privacy_short), 14, false);
        p.setAlpha(0.8f);
        p.setPadding(0, px(24), 0, 0);
        col.addView(p);
        TextView ver = text(getString(R.string.version, BuildConfig.VERSION_NAME), 13, false);
        ver.setAlpha(0.6f);
        ver.setPadding(0, px(8), 0, 0);
        col.addView(ver);
        Button gh = button(R.string.project_page);
        gh.setOnClickListener(v -> open("https://github.com/intensivefootcream/songhop"));
        col.addView(gh, buttonParams());
    }

    // ------------------------------------------------------------------ actions

    private void testKey(String id, String secret, boolean spotify) {
        if (id.isEmpty() && secret.isEmpty()) {
            Toast.makeText(this, spotify ? R.string.spotify_cleared : R.string.tidal_cleared, Toast.LENGTH_SHORT).show();
            return;
        }
        Handler h = new Handler(Looper.getMainLooper());
        new Thread(() -> {
            String msg;
            try {
                if (spotify) Music.testSpotifyKey(id, secret);
                else Music.testTidalKey(id, secret);
                msg = getString(spotify ? R.string.spotify_ok : R.string.tidal_ok);
            } catch (Exception e) {
                msg = getString(R.string.spotify_bad, e.getMessage());
            }
            String m = msg;
            h.post(() -> Toast.makeText(this, m, Toast.LENGTH_LONG).show());
        }).start();
    }

    private String clipboardText() {
        ClipboardManager cm = getSystemService(ClipboardManager.class);
        ClipData clip = cm == null ? null : cm.getPrimaryClip();
        if (clip != null && clip.getItemCount() > 0) {
            CharSequence t = clip.getItemAt(0).coerceToText(this);
            if (t != null) return t.toString().trim();
        }
        return "";
    }

    private void copy(String value) {
        ClipboardManager cm = getSystemService(ClipboardManager.class);
        if (cm == null) return;
        cm.setPrimaryClip(ClipData.newPlainText("SongHop", value));
        // Android 13+ shows its own "Copied" confirmation.
        if (Build.VERSION.SDK_INT < 33) Toast.makeText(this, R.string.copied, Toast.LENGTH_SHORT).show();
    }

    private void pasteClipboard() {
        String t = clipboardText();
        if (!t.isEmpty()) input.setText(t);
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

    private View step(String emoji, int label) {
        LinearLayout box = vcol();
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setPadding(px(6), px(12), px(6), px(12));
        box.setBackground(rounded(cardColor(), 18));
        TextView e = text(emoji, 30, false);
        e.setGravity(Gravity.CENTER);
        box.addView(e);
        TextView l = text(getString(label), 14, true);
        l.setGravity(Gravity.CENTER);
        l.setPadding(0, px(6), 0, 0);
        box.addView(l);
        return box;
    }

    private View arrow() {
        TextView a = text("›", 28, true);
        a.setTextColor(ACCENT);
        a.setGravity(Gravity.CENTER);
        a.setPadding(px(4), 0, px(4), 0);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.MATCH_PARENT);
        a.setLayoutParams(lp);
        return a;
    }

    private void callout(String emoji, int res, int color) {
        LinearLayout row = hrow();
        row.setPadding(px(14), px(12), px(14), px(12));
        row.setBackground(rounded((color & 0x00FFFFFF) | 0x26000000, 16));
        row.addView(text(emoji, 20, false));
        TextView t = text(getString(res), 15, false);
        t.setPadding(px(10), 0, 0, 0);
        row.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        col.addView(row, matchWrap(px(12)));
    }

    private View stepTitle(int n, int res) {
        LinearLayout row = hrow();
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, px(18), 0, px(6));
        TextView num = text(Integer.toString(n), 15, true);
        num.setGravity(Gravity.CENTER);
        num.setTextColor(0xFFFFFFFF);
        num.setBackground(rounded(ACCENT, 14));
        row.addView(num, new LinearLayout.LayoutParams(px(28), px(28)));
        TextView t = text(getString(res), 16, true);
        t.setPadding(px(10), 0, 0, 0);
        row.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        return row;
    }

    private View fieldLabel(int res) {
        TextView t = text(getString(res), 13, false);
        t.setAlpha(0.75f);
        t.setPadding(0, px(8), 0, px(2));
        return t;
    }

    /** A value in a box with a Copy button next to it. */
    private View copyRow(String value) {
        LinearLayout row = hrow();
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView v = text(value, 14, false);
        v.setTypeface(Typeface.MONOSPACE);
        v.setTextIsSelectable(true);
        v.setPadding(px(12), px(10), px(12), px(10));
        v.setBackground(rounded(night ? 0xFF1B1726 : 0xFFFFFFFF, 10));
        row.addView(v, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        Button b = button(R.string.copy);
        b.setOnClickListener(x -> copy(value));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, px(52));
        lp.setMargins(px(8), 0, 0, 0);
        row.addView(b, lp);
        return row;
    }

    /** A text field with a Paste button next to it. */
    private View pasteRow(EditText field) {
        LinearLayout row = hrow();
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.addView(field, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        Button b = button(R.string.paste_short);
        b.setOnClickListener(x -> {
            String t = clipboardText();
            if (t.isEmpty()) Toast.makeText(this, R.string.clipboard_empty, Toast.LENGTH_SHORT).show();
            else field.setText(t);
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, px(52));
        lp.setMargins(px(8), 0, 0, 0);
        row.addView(b, lp);
        return row;
    }

    /** A tappable header that shows or hides its body. */
    private View expander(String title, TextView badge, View body, boolean openAtStart) {
        LinearLayout box = vcol();
        LinearLayout head = hrow();
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setMinimumHeight(px(48));
        TypedValue tv = new TypedValue();
        getTheme().resolveAttribute(android.R.attr.selectableItemBackground, tv, true);
        head.setBackgroundResource(tv.resourceId);
        TextView t = text(title, 16, true);
        head.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        if (badge != null) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(px(8), 0, px(8), 0);
            head.addView(badge, lp);
        }
        TextView chevron = text(openAtStart ? "▾" : "▸", 20, true);
        chevron.setTextColor(ACCENT);
        head.addView(chevron);
        box.addView(head);
        body.setVisibility(openAtStart ? View.VISIBLE : View.GONE);
        box.addView(body);
        head.setOnClickListener(v -> {
            boolean show = body.getVisibility() != View.VISIBLE;
            body.setVisibility(show ? View.VISIBLE : View.GONE);
            chevron.setText(show ? "▾" : "▸");
        });
        return box;
    }

    private void pill(TextView t, String label, int color) {
        t.setText(label);
        t.setTextSize(13);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setTextColor(0xFFFFFFFF);
        t.setPadding(px(10), px(3), px(10), px(3));
        t.setBackground(rounded(color, 12));
    }

    /** An outlined pill button: no underlined links in the app. */
    private void outlinedPill(TextView t, String label, int color) {
        t.setText(label);
        t.setTextSize(14);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setTextColor(color);
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setMinHeight(px(36));
        t.setPadding(px(14), px(4), px(14), px(4));
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(px(18));
        g.setColor(0x00000000);
        g.setStroke(px(2) / 2 + 1, color);
        t.setBackground(g);
        t.setClickable(true);
        t.setFocusable(true);
    }

    private void limitWidth(int width) {
        int w = Math.min(width, px(560));
        ViewGroup.LayoutParams lp = col.getLayoutParams();
        if (lp.width != w) {
            lp.width = w;
            col.setLayoutParams(lp);
        }
    }

    private int cardColor() {
        return night ? 0xFF2A2440 : 0xFFF6EEF6;
    }

    private GradientDrawable rounded(int color, int radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(px(radiusDp));
        g.setColor(color);
        return g;
    }

    private LinearLayout card() {
        LinearLayout c = vcol();
        c.setPadding(px(16), px(10), px(16), px(14));
        c.setBackground(rounded(cardColor(), 18));
        return c;
    }

    private LinearLayout vcol() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    private LinearLayout hrow() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.HORIZONTAL);
        return l;
    }

    private LinearLayout.LayoutParams weight() {
        return new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1);
    }

    private TextView text(String s, int sp, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setLineSpacing(0, 1.15f);
        return t;
    }

    private void heading(int res) {
        TextView h = text(getString(res), 19, true);
        h.setPadding(0, px(24), 0, px(8));
        col.addView(h);
    }

    private Button button(int res) {
        Button b = new Button(this);
        b.setText(res);
        b.setAllCaps(false);
        b.setTextSize(16);
        b.setMinHeight(px(52));
        return b;
    }

    private LinearLayout.LayoutParams matchWrap(int top) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, top, 0, 0);
        return lp;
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
