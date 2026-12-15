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

/** The home screen: a visual guide, settings and the optional Spotify key. Built in code, no layouts. */
public class MainActivity extends Activity {
    static final String SPOTIFY_REDIRECT = "https://github.com/intensivefootcream/songhop";
    private static final String SPOTIFY_DASHBOARD = "https://developer.spotify.com/dashboard";
    private static final String TIDAL_DASHBOARD = "https://developer.tidal.com/dashboard";
    private static final int ACCENT = 0xFFFF5A7A;
    private static final int GOOD = 0xFF2E9E5B;

    private Prefs prefs;
    private LinearLayout col;
    private EditText input;
    private TextView spotifyBadge;
    private TextView tidalBadge;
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
        whatTheyGet();
        settings();
        spotify();
        tidal();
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

    private void whatTheyGet() {
        heading(R.string.get_title);
        LinearLayout c = card();
        c.addView(getRow("✅", R.string.get_exact, R.string.get_exact_apps));
        c.addView(getRow("🔍", R.string.get_search, R.string.get_search_apps));
        c.addView(getRow("🌐", R.string.get_any, R.string.get_any_apps));
        col.addView(c, matchWrap(px(8)));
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

        LinearLayout list = vcol();
        for (Music.Service s : Music.Service.values()) {
            CheckBox cb = new CheckBox(this);
            cb.setText(s.label);
            cb.setTextSize(16);
            cb.setMinHeight(px(48));
            cb.setChecked(prefs.shown(s));
            cb.setOnCheckedChangeListener((b, on) -> prefs.setShown(s, on));
            list.addView(cb);
        }
        c.addView(expander(getString(R.string.list_title), null, list, false));
        col.addView(c, matchWrap(px(8)));
    }

    private void spotify() {
        LinearLayout body = vcol();

        // With vs without, side by side.
        LinearLayout compare = hrow();
        compare.addView(compareBox(R.string.sp_without_title, R.string.sp_without_body, false), weight());
        View gap = new View(this);
        compare.addView(gap, new LinearLayout.LayoutParams(px(10), 1));
        compare.addView(compareBox(R.string.sp_with_title, R.string.sp_with_body, true), weight());
        body.addView(compare, matchWrap(px(4)));
        TextView needs = text(getString(R.string.sp_needs), 14, false);
        needs.setAlpha(0.8f);
        needs.setPadding(0, px(10), 0, 0);
        body.addView(needs);

        // Step 1
        body.addView(stepTitle(1, R.string.sp_step1));
        Button open = button(R.string.sp_open_dashboard);
        open.setOnClickListener(v -> open(SPOTIFY_DASHBOARD));
        body.addView(open, buttonParams());

        // Step 2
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

        // Step 3
        body.addView(stepTitle(3, R.string.sp_step3));

        // Step 4
        body.addView(stepTitle(4, R.string.sp_step4));
        EditText id = new EditText(this);
        id.setHint(R.string.client_id);
        id.setSingleLine(true);
        id.setText(prefs.spotifyId());
        body.addView(pasteRow(id));
        EditText secret = new EditText(this);
        secret.setHint(R.string.client_secret);
        secret.setSingleLine(true);
        secret.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        secret.setText(prefs.spotifySecret());
        body.addView(pasteRow(secret));
        Button test = button(R.string.save_test);
        test.setOnClickListener(v -> saveSpotify(id.getText().toString(), secret.getText().toString()));
        body.addView(test, buttonParams());
        TextView privacy = text(getString(R.string.sp_privacy), 13, false);
        privacy.setAlpha(0.7f);
        body.addView(privacy);

        spotifyBadge = new TextView(this);
        updateSpotifyBadge();
        LinearLayout c = card();
        c.addView(expander(getString(R.string.spotify_title), spotifyBadge, body, false));
        col.addView(c, matchWrap(px(16)));
    }

    private void tidal() {
        LinearLayout body = vcol();

        LinearLayout compare = hrow();
        compare.addView(compareBox(R.string.sp_without_title, R.string.td_without_body, false), weight());
        View gap = new View(this);
        compare.addView(gap, new LinearLayout.LayoutParams(px(10), 1));
        compare.addView(compareBox(R.string.sp_with_title, R.string.sp_with_body, true), weight());
        body.addView(compare, matchWrap(px(4)));
        TextView needs = text(getString(R.string.td_needs), 14, false);
        needs.setAlpha(0.8f);
        needs.setPadding(0, px(10), 0, 0);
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

        body.addView(stepTitle(4, R.string.sp_step4));
        EditText id = new EditText(this);
        id.setHint(R.string.client_id);
        id.setSingleLine(true);
        id.setText(prefs.tidalId());
        body.addView(pasteRow(id));
        EditText secret = new EditText(this);
        secret.setHint(R.string.client_secret);
        secret.setSingleLine(true);
        secret.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        secret.setText(prefs.tidalSecret());
        body.addView(pasteRow(secret));
        Button test = button(R.string.save_test);
        test.setOnClickListener(v -> saveTidal(id.getText().toString(), secret.getText().toString()));
        body.addView(test, buttonParams());
        TextView privacy = text(getString(R.string.td_privacy), 13, false);
        privacy.setAlpha(0.7f);
        body.addView(privacy);

        tidalBadge = new TextView(this);
        updateTidalBadge();
        LinearLayout c = card();
        c.addView(expander(getString(R.string.tidal_title), tidalBadge, body, false));
        col.addView(c, matchWrap(px(12)));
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

    private void saveSpotify(String id, String secret) {
        prefs.setSpotify(id, secret);
        updateSpotifyBadge();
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

    private void saveTidal(String id, String secret) {
        prefs.setTidal(id, secret);
        updateTidalBadge();
        if (id.trim().isEmpty() && secret.trim().isEmpty()) {
            Toast.makeText(this, R.string.tidal_cleared, Toast.LENGTH_SHORT).show();
            return;
        }
        Handler h = new Handler(Looper.getMainLooper());
        new Thread(() -> {
            String msg;
            try {
                Music.testTidalKey(id, secret);
                msg = getString(R.string.tidal_ok);
            } catch (Exception e) {
                msg = getString(R.string.spotify_bad, e.getMessage());
            }
            String m = msg;
            h.post(() -> Toast.makeText(this, m, Toast.LENGTH_LONG).show());
        }).start();
    }

    private void updateTidalBadge() {
        boolean on = prefs.hasTidalKey();
        pill(tidalBadge, getString(on ? R.string.badge_on : R.string.badge_off), on ? GOOD : 0xFF8A8494);
    }

    private void updateSpotifyBadge() {
        boolean on = prefs.hasSpotifyKey();
        pill(spotifyBadge, getString(on ? R.string.badge_on : R.string.badge_off), on ? GOOD : 0xFF8A8494);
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

    private View getRow(String emoji, int title, int apps) {
        LinearLayout row = hrow();
        row.setPadding(0, px(6), 0, px(6));
        TextView e = text(emoji, 20, false);
        row.addView(e, new LinearLayout.LayoutParams(px(36), ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout t = vcol();
        t.addView(text(getString(title), 16, true));
        TextView a = text(getString(apps), 14, false);
        a.setAlpha(0.8f);
        t.addView(a);
        row.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        return row;
    }

    private View compareBox(int title, int body, boolean good) {
        LinearLayout box = vcol();
        box.setPadding(px(12), px(10), px(12), px(12));
        int base = good ? GOOD : 0xFF8A8494;
        box.setBackground(rounded((base & 0x00FFFFFF) | 0x2E000000, 14));
        TextView t = text(getString(title), 15, true);
        if (good) t.setTextColor(night ? 0xFF6FD99A : GOOD);
        box.addView(t);
        TextView b = text(getString(body), 14, false);
        b.setPadding(0, px(4), 0, 0);
        box.addView(b);
        return box;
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
