package app.songhop;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Settings, stored only on this device. */
final class Prefs {
    static final String ASK = "ask";

    private final SharedPreferences p;

    Prefs(Context c) {
        p = c.getSharedPreferences("songhop", Context.MODE_PRIVATE);
    }

    /** "ask" or a Service id. */
    String target() {
        return p.getString("target", ASK);
    }

    void setTarget(String id) {
        p.edit().putString("target", id).apply();
    }

    String last() {
        return p.getString("last", "");
    }

    void setLast(String id) {
        p.edit().putString("last", id).apply();
    }

    boolean shown(Music.Service s) {
        return !p.getStringSet("hidden", new HashSet<>()).contains(s.id);
    }

    void setShown(Music.Service s, boolean shown) {
        Set<String> h = new HashSet<>(p.getStringSet("hidden", new HashSet<>()));
        if (shown) h.remove(s.id); else h.add(s.id);
        p.edit().putStringSet("hidden", h).apply();
    }

    /** Services for the picker: last used first, the source service left out. */
    List<Music.Service> choices(Music.Service source) {
        List<Music.Service> out = new ArrayList<>();
        Music.Service last = Music.Service.byId(last());
        if (last != null && last != source && shown(last)) out.add(last);
        for (Music.Service s : Music.Service.values()) {
            if (s != source && s != last && shown(s)) out.add(s);
        }
        if (out.isEmpty()) {
            for (Music.Service s : Music.Service.values()) if (s != source) out.add(s);
        }
        return out;
    }

    String spotifyId() {
        return p.getString("sp_id", "");
    }

    String spotifySecret() {
        return p.getString("sp_secret", "");
    }

    void setSpotify(String id, String secret) {
        p.edit().putString("sp_id", id.trim()).putString("sp_secret", secret.trim()).apply();
    }

    String tidalId() {
        return p.getString("td_id", "");
    }

    String tidalSecret() {
        return p.getString("td_secret", "");
    }

    void setTidal(String id, String secret) {
        p.edit().putString("td_id", id.trim()).putString("td_secret", secret.trim()).apply();
    }

    boolean hasTidalKey() {
        return !tidalId().isEmpty() && !tidalSecret().isEmpty();
    }

    boolean hasKey(Music.Service s) {
        return s == Music.Service.SPOTIFY ? hasSpotifyKey() : s == Music.Service.TIDAL && hasTidalKey();
    }

    /** What a friend gets: true = the exact song, false = a search, null = a page with every app. */
    Boolean exact(Music.Service s) {
        switch (s) {
            case APPLE_MUSIC:
            case DEEZER: return true;
            case SPOTIFY:
            case TIDAL: return hasKey(s);
            case UNIVERSAL: return null;
            default: return false;
        }
    }

    /** The same colours as the web page. */
    static int color(Music.Service s) {
        switch (s) {
            case SPOTIFY: return 0xFF1DB954;
            case APPLE_MUSIC: return 0xFFFA2D48;
            case YOUTUBE_MUSIC: return 0xFFFF0000;
            case YOUTUBE: return 0xFFFF3D3D;
            case DEEZER: return 0xFFA238FF;
            case TIDAL: return 0xFF7F8C99;
            case QOBUZ: return 0xFF3B82F6;
            case AMAZON_MUSIC: return 0xFF25D1DA;
            case SOUNDCLOUD: return 0xFFFF5500;
            default: return 0xFFFF5A7A;
        }
    }

    Music.Options options() {
        Music.Options o = new Music.Options();
        String cc = Locale.getDefault().getCountry().toLowerCase(Locale.ROOT);
        o.country = cc.length() == 2 ? cc : "us";
        o.spotifyClientId = spotifyId();
        o.spotifyClientSecret = spotifySecret();
        o.tidalClientId = tidalId();
        o.tidalClientSecret = tidalSecret();
        return o;
    }

    boolean hasSpotifyKey() {
        return !spotifyId().isEmpty() && !spotifySecret().isEmpty();
    }
}
