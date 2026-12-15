package app.songhop;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/**
 * Opens from the share sheet: pick your friend's app, SongHop finds the song
 * there and opens the share sheet again with the new link.
 */
public class ShareActivity extends Activity {
    static final String EXTRA_TEXT = "app.songhop.TEXT";

    private final ExecutorService pool = Executors.newFixedThreadPool(2);
    private final Handler ui = new Handler(Looper.getMainLooper());
    private Prefs prefs;
    private String shared;
    private Future<Music.Item> reading;
    private AlertDialog dialog;
    private boolean done;

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        prefs = new Prefs(this);
        Intent in = getIntent();
        shared = in.getStringExtra(EXTRA_TEXT);
        if (shared == null) shared = in.getStringExtra(Intent.EXTRA_TEXT);
        if (Music.findUrl(shared) == null) {
            String subject = in.getStringExtra(Intent.EXTRA_SUBJECT);
            if (Music.findUrl(subject) != null) shared = subject;
        }
        String url = Music.findUrl(shared);
        if (url == null) {
            Toast.makeText(this, R.string.no_link, Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        // Start reading the song right away, while the user picks a service.
        reading = pool.submit(() -> Music.read(shared));

        Music.Service fixed = Music.Service.byId(prefs.target());
        if (fixed != null) {
            convert(fixed);
        } else {
            showPicker(Music.identify(url));
        }
    }

    private void showPicker(Music.Item quick) {
        Music.Service source = quick == null ? null : quick.source;
        List<Music.Service> choices = prefs.choices(source);
        String[] labels = new String[choices.size()];
        for (int i = 0; i < labels.length; i++) {
            Music.Service s = choices.get(i);
            Boolean exact = prefs.exact(s);
            String mark = exact == null ? "🌐" : exact ? "✅" : "🔍";
            labels[i] = mark + "  " + (s == Music.Service.UNIVERSAL ? getString(R.string.any_app) : s.label);
        }
        dialog = new AlertDialog.Builder(this)
                .setTitle(R.string.send_as)
                .setItems(labels, (d, which) -> {
                    Music.Service s = choices.get(which);
                    prefs.setLast(s.id);
                    convert(s);
                })
                .setNegativeButton(android.R.string.cancel, (d, w) -> finish())
                .setOnCancelListener(d -> finish())
                .create();
        dialog.show();
        // Show the song name in the title once it is known.
        pool.submit(() -> {
            try {
                Music.Item it = reading.get();
                ui.post(() -> {
                    if (dialog != null && dialog.isShowing() && !done) {
                        dialog.setTitle(getString(R.string.send_x_as, it.display()));
                    }
                });
            } catch (Exception ignored) {
            }
        });
    }

    private void convert(Music.Service target) {
        done = true;
        if (dialog != null) {
            dialog.setOnCancelListener(null);
            dialog.dismiss();
        }
        dialog = progress(getString(R.string.finding_on, target.label));
        dialog.show();
        Music.Options opt = prefs.options();
        pool.submit(() -> {
            try {
                Music.Item it = reading.get();
                if (target == Music.Service.DEEZER
                        || (target == Music.Service.SPOTIFY && prefs.hasSpotifyKey())
                        || (target == Music.Service.TIDAL && prefs.hasTidalKey())) {
                    Music.enrich(it);
                }
                Music.Result r = Music.convert(it, target, opt);
                ui.post(() -> share(r));
            } catch (Exception e) {
                Throwable cause = e.getCause() != null ? e.getCause() : e;
                ui.post(() -> fail(cause));
            }
        });
    }

    private void share(Music.Result r) {
        if (isFinishing()) return;
        dismiss();
        if (!r.exact) {
            Toast.makeText(this, getString(R.string.search_link_note, r.service.label), Toast.LENGTH_LONG).show();
        }
        Intent send = new Intent(Intent.ACTION_SEND)
                .setType("text/plain")
                .putExtra(Intent.EXTRA_TEXT, r.url)
                .putExtra(Intent.EXTRA_SUBJECT, r.item.display());
        Intent chooser = Intent.createChooser(send, getString(R.string.share_title, r.item.display(), r.service.label));
        startActivity(chooser);
        finish();
    }

    private void fail(Throwable e) {
        if (isFinishing()) return;
        dismiss();
        String msg = e instanceof java.io.IOException && e.getMessage() != null
                ? e.getMessage() : getString(R.string.error_network);
        if (e instanceof java.net.UnknownHostException || e instanceof java.net.SocketTimeoutException) {
            msg = getString(R.string.error_network);
        }
        AlertDialog.Builder b = new AlertDialog.Builder(this)
                .setTitle(R.string.error_title)
                .setMessage(msg)
                .setNegativeButton(R.string.close, (d, w) -> finish())
                .setOnCancelListener(d -> finish());
        Music.Item quick = Music.identify(Music.findUrl(shared));
        if (quick != null && quick.sourceId != null && !(e instanceof Music.NotMusicException)) {
            b.setPositiveButton(R.string.share_universal, (d, w) -> {
                Music.Result r = new Music.Result();
                r.service = Music.Service.UNIVERSAL;
                r.item = quick;
                r.exact = true;
                r.url = "https://" + (quick.album ? "album" : "song") + ".link/" + quick.sourceUrl;
                share(r);
            });
        }
        dialog = b.create();
        dialog.show();
    }

    private AlertDialog progress(String text) {
        int pad = (int) (24 * getResources().getDisplayMetrics().density);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(pad, pad, pad, pad);
        ProgressBar bar = new ProgressBar(this);
        row.addView(bar);
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(17);
        t.setPadding(pad, 0, 0, 0);
        row.addView(t);
        return new AlertDialog.Builder(this)
                .setView(row)
                .setOnCancelListener(d -> finish())
                .create();
    }

    private void dismiss() {
        if (dialog != null) {
            dialog.setOnCancelListener(null);
            dialog.dismiss();
            dialog = null;
        }
    }

    @Override
    protected void onDestroy() {
        dismiss();
        pool.shutdownNow();
        super.onDestroy();
    }
}
