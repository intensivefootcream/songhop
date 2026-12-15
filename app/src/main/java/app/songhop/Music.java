package app.songhop;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The SongHop converter. Plain Java plus org.json, so the same code runs in the
 * app and in the JVM tests.
 *
 * 1. read():    shared link -> song details (title, artist, album, length, ISRC)
 * 2. convert(): song details -> link in the chosen service
 *
 * All lookups use public, keyless endpoints of the services themselves
 * (iTunes Search, Deezer API, oEmbed, page metadata). Exact Spotify links need
 * the user's own Spotify developer key; without it SongHop shares a Spotify
 * search link instead.
 */
public final class Music {

    public enum Service {
        SPOTIFY("spotify", "Spotify"),
        APPLE_MUSIC("apple", "Apple Music"),
        YOUTUBE_MUSIC("ytmusic", "YouTube Music"),
        YOUTUBE("youtube", "YouTube"),
        DEEZER("deezer", "Deezer"),
        TIDAL("tidal", "TIDAL"),
        QOBUZ("qobuz", "Qobuz"),
        AMAZON_MUSIC("amazon", "Amazon Music"),
        SOUNDCLOUD("soundcloud", "SoundCloud"),
        UNIVERSAL("universal", "Any app (song.link page)");

        public final String id;
        public final String label;

        Service(String id, String label) {
            this.id = id;
            this.label = label;
        }

        public static Service byId(String id) {
            for (Service s : values()) if (s.id.equals(id)) return s;
            return null;
        }
    }

    /** What a shared link points at. */
    public static final class Item {
        public Service source;
        public String sourceId;
        public String sourceUrl;
        public boolean album;
        public String title = "";
        public String artist = "";
        public String albumName = "";
        public int durationSec;
        public String isrc;
        public String upc;
        public String country;

        public String display() {
            if (title.isEmpty()) return sourceUrl;
            return artist.isEmpty() ? title : title + " – " + artist;
        }
    }

    public static final class Result {
        public Service service;
        public String url;
        public boolean exact;
        public Item item;
    }

    /** Credentials for exact Spotify links (the user's own; optional). */
    public static final class Options {
        public String country = "us";
        public String spotifyClientId;
        public String spotifyClientSecret;
        public String tidalClientId;
        public String tidalClientSecret;
    }

    public static final class NotMusicException extends IOException {
        public NotMusicException(String m) {
            super(m);
        }
    }

    private Music() {}

    // ------------------------------------------------------------------ links

    private static final Pattern URL_IN_TEXT = Pattern.compile("https?://[^\\s<>\"']+");

    /** First link in shared text, without trailing punctuation. */
    public static String findUrl(String text) {
        if (text == null) return null;
        Matcher m = URL_IN_TEXT.matcher(text);
        if (!m.find()) return null;
        String u = m.group();
        while (!u.isEmpty() && ".,;:!?)]}".indexOf(u.charAt(u.length() - 1)) >= 0) {
            u = u.substring(0, u.length() - 1);
        }
        return u;
    }

    private static final Pattern P_APPLE = Pattern.compile(
            "https?://(?:music|itunes|geo\\.music)\\.apple\\.com/(?:([a-z]{2})/)?(album|song|playlist|artist|music-video)/(?:[^/?#]+/)?(?:id)?([A-Za-z0-9.]+)",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern P_APPLE_I = Pattern.compile("[?&]i=(\\d+)");
    private static final Pattern P_SPOTIFY = Pattern.compile(
            "https?://open\\.spotify\\.com/(?:intl-[a-z-]+/)?(?:embed/)?(track|album|playlist|artist|episode|show)/([A-Za-z0-9]+)",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern P_DEEZER = Pattern.compile(
            "https?://(?:www\\.)?deezer\\.com/(?:[a-z]{2}(?:-[a-z]{2})?/)?(track|album|playlist|artist)/(\\d+)",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern P_YOUTUBE = Pattern.compile(
            "https?://(?:www\\.|m\\.|music\\.)?(?:youtube\\.com/(?:watch\\?(?:[^#]*&)?v=|shorts/|embed/|live/)|youtu\\.be/)([A-Za-z0-9_-]{11})",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern P_TIDAL = Pattern.compile(
            "https?://(?:www\\.|listen\\.)?tidal\\.com/(?:browse/)?(track|album|playlist|artist)/(\\d+)",
            Pattern.CASE_INSENSITIVE);
    /** open.qobuz.com/track/123, play.qobuz.com/album/abc, www.qobuz.com/us-en/album/name-artist/abc */
    private static final Pattern P_QOBUZ = Pattern.compile(
            "https?://(?:www\\.|open\\.|play\\.)?qobuz\\.com/(?:[a-z]{2}-[a-z]{2}/)?(track|album|playlist|artist|interpreter|label)/(?:([^/?#]+)/)?([A-Za-z0-9]+)(?=[/?#]|$)",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern P_SOUNDCLOUD = Pattern.compile(
            "https?://(?:www\\.|m\\.)?soundcloud\\.com/([^/?#]+)/(sets/)?([^/?#]+)",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern P_AMAZON = Pattern.compile(
            "https?://music\\.amazon\\.[a-z.]+/(albums|tracks)/([A-Z0-9]+)(?:[^#]*[?&]trackAsin=([A-Z0-9]+))?",
            Pattern.CASE_INSENSITIVE);

    /** Hosts that only redirect to the real link. */
    private static final String[] SHORT_HOSTS = {
            "spotify.link", "spoti.fi", "link.deezer.com", "deezer.page.link", "dzr.page.link",
            "on.soundcloud.com", "tidal.link", "amzn.to", "apple.co", "music.app.goo.gl",
            "youtube.com/redirect", "song.link", "album.link", "odesli.co", "lnk.to"
    };

    /** Recognises a link without using the network. Returns null for unknown or short links. */
    public static Item identify(String url) {
        if (url == null) return null;
        Item it = new Item();
        it.sourceUrl = url;
        Matcher m;
        if ((m = P_SPOTIFY.matcher(url)).find()) {
            it.source = Service.SPOTIFY;
            it.album = m.group(1).equalsIgnoreCase("album");
            if (!it.album && !m.group(1).equalsIgnoreCase("track")) return unsupported(it);
            it.sourceId = m.group(2);
            it.sourceUrl = "https://open.spotify.com/" + (it.album ? "album/" : "track/") + it.sourceId;
            return it;
        }
        if ((m = P_APPLE.matcher(url)).find()) {
            it.source = Service.APPLE_MUSIC;
            it.country = m.group(1) == null ? null : m.group(1).toLowerCase(Locale.ROOT);
            String kind = m.group(2).toLowerCase(Locale.ROOT);
            Matcher mi = P_APPLE_I.matcher(url);
            if (kind.equals("album") && mi.find()) {
                it.sourceId = mi.group(1);
            } else if (kind.equals("album")) {
                it.album = true;
                it.sourceId = m.group(3);
            } else if (kind.equals("song")) {
                it.sourceId = m.group(3);
            } else {
                return unsupported(it);
            }
            return it;
        }
        if ((m = P_DEEZER.matcher(url)).find()) {
            it.source = Service.DEEZER;
            String kind = m.group(1).toLowerCase(Locale.ROOT);
            if (!kind.equals("track") && !kind.equals("album")) return unsupported(it);
            it.album = kind.equals("album");
            it.sourceId = m.group(2);
            it.sourceUrl = "https://www.deezer.com/" + kind + "/" + it.sourceId;
            return it;
        }
        if ((m = P_YOUTUBE.matcher(url)).find()) {
            it.source = url.contains("music.youtube.com") ? Service.YOUTUBE_MUSIC : Service.YOUTUBE;
            it.sourceId = m.group(1);
            it.sourceUrl = (it.source == Service.YOUTUBE_MUSIC
                    ? "https://music.youtube.com/watch?v=" : "https://www.youtube.com/watch?v=") + it.sourceId;
            return it;
        }
        if ((m = P_TIDAL.matcher(url)).find()) {
            it.source = Service.TIDAL;
            String kind = m.group(1).toLowerCase(Locale.ROOT);
            if (!kind.equals("track") && !kind.equals("album")) return unsupported(it);
            it.album = kind.equals("album");
            it.sourceId = m.group(2);
            it.sourceUrl = "https://tidal.com/browse/" + kind + "/" + it.sourceId;
            return it;
        }
        if ((m = P_QOBUZ.matcher(url)).find()) {
            it.source = Service.QOBUZ;
            String kind = m.group(1).toLowerCase(Locale.ROOT);
            if (!kind.equals("track") && !kind.equals("album")) return unsupported(it);
            it.album = kind.equals("album");
            it.sourceId = m.group(3);
            it.sourceUrl = m.group();
            return it;
        }
        if ((m = P_AMAZON.matcher(url)).find()) {
            it.source = Service.AMAZON_MUSIC;
            String track = m.group(3);
            it.album = track == null && m.group(1).equalsIgnoreCase("albums");
            it.sourceId = track != null ? track : m.group(2);
            return it;
        }
        if ((m = P_SOUNDCLOUD.matcher(url)).find() && !isShort(url)) {
            String user = m.group(1).toLowerCase(Locale.ROOT);
            if (user.equals("search") || user.equals("discover") || user.equals("you")) return null;
            it.source = Service.SOUNDCLOUD;
            it.album = m.group(2) != null;
            it.sourceId = m.group(1) + "/" + (it.album ? "sets/" : "") + m.group(3);
            it.sourceUrl = "https://soundcloud.com/" + it.sourceId;
            return it;
        }
        return null;
    }

    private static Item unsupported(Item it) {
        it.sourceId = null;
        return it;
    }

    private static boolean isShort(String url) {
        String u = url.toLowerCase(Locale.ROOT);
        for (String h : SHORT_HOSTS) {
            if (u.startsWith("https://" + h) || u.startsWith("http://" + h)
                    || u.startsWith("https://www." + h)) return true;
        }
        return false;
    }

    // ------------------------------------------------------------- step 1: read

    /** Turns a shared text or link into song details. Uses the network. */
    public static Item read(String sharedText) throws IOException {
        String url = findUrl(sharedText);
        if (url == null) throw new NotMusicException("No link found in what was shared.");
        Item it = identify(url);
        if (it == null) {
            // Short link or unknown page: follow redirects, then look for a known link.
            Http.Response r = Http.request("GET", url, null, null, true);
            it = identify(r.url);
            if (it == null && r.body != null) {
                String found = findKnownLink(r.body);
                if (found != null) it = identify(found);
            }
            if (it == null) {
                it = new Item();
                it.sourceUrl = r.url;
                readGenericPage(it, r.body);
                if (it.title.isEmpty()) throw new NotMusicException("This doesn't look like a song or album link.");
                return it;
            }
        }
        if (it.sourceId == null) {
            throw new NotMusicException("Only songs and albums can be converted, not playlists, artists or podcasts.");
        }
        switch (it.source) {
            case APPLE_MUSIC: readApple(it); break;
            case SPOTIFY: readSpotify(it); break;
            case DEEZER: readDeezer(it); break;
            case YOUTUBE:
            case YOUTUBE_MUSIC: readYouTube(it); break;
            case SOUNDCLOUD: readSoundCloud(it); break;
            case QOBUZ: readQobuz(it); break;
            default: readGenericPage(it, Http.get(it.sourceUrl)); break;
        }
        if (it.title.isEmpty()) throw new IOException("Couldn't read the song name from " + it.source.label + ".");
        return it;
    }

    private static final Pattern P_ANY_KNOWN = Pattern.compile(
            "https?:\\\\?/\\\\?/(?:open\\.spotify\\.com|music\\.apple\\.com|www\\.deezer\\.com|music\\.youtube\\.com|www\\.youtube\\.com|tidal\\.com|open\\.qobuz\\.com)[^\"'\\s<>]+");

    private static String findKnownLink(String body) {
        Matcher m = P_ANY_KNOWN.matcher(body);
        while (m.find()) {
            String u = m.group().replace("\\/", "/");
            Item it = identify(u);
            if (it != null && it.sourceId != null) return u;
        }
        return null;
    }

    private static void readApple(Item it) throws IOException {
        String cc = it.country == null ? "us" : it.country;
        JSONObject j = json(Http.get("https://itunes.apple.com/lookup?id=" + it.sourceId + "&country=" + cc));
        JSONArray res = j.optJSONArray("results");
        if (res == null || res.length() == 0) throw new IOException("Apple Music didn't find this item in store " + cc.toUpperCase(Locale.ROOT) + ".");
        JSONObject r = res.optJSONObject(0);
        if (r == null) throw new IOException("Unexpected answer from Apple Music.");
        it.artist = r.optString("artistName", "");
        it.albumName = r.optString("collectionName", "");
        if (it.album) {
            it.title = it.albumName;
        } else {
            it.title = r.optString("trackName", "");
            it.durationSec = r.optInt("trackTimeMillis", 0) / 1000;
        }
    }

    private static void readDeezer(Item it) throws IOException {
        JSONObject j = json(Http.get("https://api.deezer.com/" + (it.album ? "album/" : "track/") + it.sourceId));
        if (j.has("error")) throw new IOException("Deezer didn't find this item.");
        it.title = j.optString("title", "");
        JSONObject a = j.optJSONObject("artist");
        it.artist = a == null ? "" : a.optString("name", "");
        if (it.album) {
            it.albumName = it.title;
            it.upc = emptyToNull(j.optString("upc", ""));
        } else {
            JSONObject al = j.optJSONObject("album");
            it.albumName = al == null ? "" : al.optString("title", "");
            it.durationSec = j.optInt("duration", 0);
            it.isrc = emptyToNull(j.optString("isrc", ""));
        }
    }

    private static final Pattern P_SP_ARTIST = Pattern.compile("\"artists\":\\[\\{\"name\":\"((?:[^\"\\\\]|\\\\.)*)\"");
    private static final Pattern P_SP_DURATION = Pattern.compile("\"duration\":(\\d+)");

    /**
     * Spotify's normal page is an empty web-player shell for scripts, but its
     * embed page (the one used for website players) carries the song details.
     */
    private static void readSpotify(Item it) throws IOException {
        String kind = it.album ? "album" : "track";
        String html = Http.get("https://open.spotify.com/embed/" + kind + "/" + it.sourceId);
        String title = "";
        String artist = "";
        Matcher name = Pattern.compile("\"name\":\"((?:[^\"\\\\]|\\\\.)*)\",\"uri\":\"spotify:" + kind + ":"
                + Pattern.quote(it.sourceId)).matcher(html);
        if (name.find()) title = jsonString(name.group(1));
        Matcher a = P_SP_ARTIST.matcher(html);
        if (a.find()) artist = jsonString(a.group(1));
        // Page title: "Song - Artist | Spotify"
        String pageTitle = tag(html, "title").replaceFirst("\\s*\\|\\s*Spotify\\s*$", "");
        int dash = pageTitle.lastIndexOf(" - ");
        if (dash > 0) {
            if (title.isEmpty()) title = pageTitle.substring(0, dash).trim();
            if (artist.isEmpty()) artist = pageTitle.substring(dash + 3).trim();
        }
        if (title.isEmpty()) {
            JSONObject o = json(Http.get("https://open.spotify.com/oembed?url=" + Http.enc(it.sourceUrl)));
            title = o.optString("title", "");
        }
        it.title = title;
        it.artist = artist;
        if (it.album) {
            it.albumName = title;
        } else {
            Matcher d = P_SP_DURATION.matcher(html);
            if (d.find()) {
                try {
                    it.durationSec = (int) (Long.parseLong(d.group(1)) / 1000);
                } catch (NumberFormatException ignored) {
                }
            }
        }
    }

    private static String jsonString(String raw) {
        try {
            return new JSONObject("{\"v\":\"" + raw + "\"}").optString("v", raw);
        } catch (Exception e) {
            return raw;
        }
    }

    private static final Pattern P_YT_JUNK = Pattern.compile(
            "\\s*[(\\[][^)\\]]*(official|video|audio|lyric|visuali[sz]er|music video|hd|hq|4k|remaster|mv)[^)\\]]*[)\\]]",
            Pattern.CASE_INSENSITIVE);

    private static void readYouTube(Item it) throws IOException {
        JSONObject o = json(Http.get("https://www.youtube.com/oembed?format=json&url="
                + Http.enc("https://www.youtube.com/watch?v=" + it.sourceId)));
        String title = o.optString("title", "");
        String author = o.optString("author_name", "");
        String artist = author.replaceFirst("\\s*-\\s*Topic$", "").replaceFirst("(?i)VEVO$", "").trim();
        title = P_YT_JUNK.matcher(title).replaceAll("").trim();
        int dash = title.indexOf(" - ");
        if (dash < 0) dash = title.indexOf(" – ");
        if (dash > 0) {
            String left = title.substring(0, dash).trim();
            String right = title.substring(dash + 3).trim();
            // "Artist - Song" is the usual video title pattern.
            if (artist.isEmpty() || similarity(norm(left), norm(artist)) > 0.4 || !author.endsWith(" - Topic")) {
                artist = left;
                title = right;
            }
        }
        it.title = title;
        it.artist = artist;
    }

    private static void readSoundCloud(Item it) throws IOException {
        JSONObject o = json(Http.get("https://soundcloud.com/oembed?format=json&url=" + Http.enc(it.sourceUrl)));
        String author = o.optString("author_name", "");
        String title = o.optString("title", "");
        if (!author.isEmpty() && title.endsWith(" by " + author)) {
            title = title.substring(0, title.length() - author.length() - 4);
        }
        int dash = title.indexOf(" - ");
        if (dash > 0) {
            author = title.substring(0, dash).trim();
            title = title.substring(dash + 3).trim();
        }
        it.title = title;
        it.artist = author;
        if (it.album) it.albumName = title;
    }

    /** Qobuz has no public API: read the page, else use the name in the link (".../album/after-hours-the-weeknd/id"). */
    private static void readQobuz(Item it) {
        try {
            String html = Http.get(it.sourceUrl);
            readGenericPage(it, html);
            // Title is "After Hours (Deluxe), The Weeknd - Qobuz (United States)";
            // the description says "... download After Hours (Deluxe) by The Weeknd."
            Matcher d = P_QOBUZ_DESC.matcher(meta(html, "og:description"));
            if (d.find()) {
                it.title = d.group(1).trim();
                it.artist = d.group(2).trim();
            } else if (it.artist.isEmpty() && it.title.lastIndexOf(", ") > 0) {
                int c = it.title.lastIndexOf(", ");
                it.artist = it.title.substring(c + 2).trim();
                it.title = it.title.substring(0, c).trim();
            }
        } catch (IOException ignored) {
        }
        if (looksLikeSiteName(it.title)) it.title = "";
        if (it.title.isEmpty()) {
            Matcher m = P_QOBUZ.matcher(it.sourceUrl);
            if (m.find() && m.group(2) != null) {
                it.title = m.group(2).replace('-', ' ').trim();
                it.artist = "";
                splitSlug(it);
            }
        }
    }

    /** "after hours the weeknd" -> title "After Hours", artist "The Weeknd", using iTunes Search. */
    private static void splitSlug(Item it) {
        try {
            String url = "https://itunes.apple.com/search?term=" + Http.enc(it.title) + "&limit=10&entity="
                    + (it.album ? "album" : "song");
            JSONArray res = json(Http.get(url)).optJSONArray("results");
            if (res == null) return;
            String want = norm(it.title);
            for (int i = 0; i < res.length(); i++) {
                JSONObject x = res.optJSONObject(i);
                if (x == null) continue;
                String name = x.optString(it.album ? "collectionName" : "trackName", "");
                String artist = x.optString("artistName", "");
                if (similarity(want, norm(name + " " + artist)) > 0.9) {
                    it.title = name;
                    it.artist = artist;
                    return;
                }
            }
        } catch (Exception ignored) {
        }
    }

    private static final Pattern P_QOBUZ_DESC = Pattern.compile("(?:download|stream) (.+?) by (.+?)\\.(?:\\s|$)");

    private static boolean looksLikeSiteName(String t) {
        String n = t.trim().toLowerCase(Locale.ROOT);
        return n.isEmpty() || n.equals("qobuz") || n.startsWith("qobuz ") || n.startsWith("qobuz:");
    }

    /** Last resort for TIDAL, Amazon and unknown pages: the page's own metadata. */
    private static void readGenericPage(Item it, String html) {
        if (html == null) return;
        String title = meta(html, "og:title");
        if (title.isEmpty()) title = tag(html, "title");
        String artist = meta(html, "music:musician_description");
        if (artist.isEmpty()) artist = meta(html, "twitter:audio:artist_name");
        title = title.replaceFirst("\\s*(\\||-|on) (TIDAL|Amazon Music|Spotify|Deezer|Qobuz)\\b.*$", "").trim();
        Matcher by = Pattern.compile("^(.*) by (.*)$").matcher(title);
        if (artist.isEmpty() && by.find()) {
            title = by.group(1).trim();
            artist = by.group(2).trim();
        }
        int dash = title.indexOf(" - ");
        if (artist.isEmpty() && dash > 0) {
            artist = title.substring(0, dash).trim();
            title = title.substring(dash + 3).trim();
        }
        it.title = title;
        it.artist = artist;
    }

    // ---------------------------------------------------------- step 2: convert

    public static Result convert(Item it, Service target, Options opt) throws IOException {
        Result r = new Result();
        r.service = target;
        r.item = it;
        if (target == it.source && it.sourceUrl != null) {
            r.url = it.sourceUrl;
            r.exact = true;
            return r;
        }
        if (target == Service.UNIVERSAL) {
            r.url = "https://" + (it.album ? "album" : "song") + ".link/" + it.sourceUrl;
            r.exact = true;
            return r;
        }
        String found = null;
        try {
            switch (target) {
                case APPLE_MUSIC: found = findApple(it, opt); break;
                case DEEZER: found = findDeezer(it); break;
                case SPOTIFY: found = findSpotify(it, opt); break;
                case TIDAL: found = findTidal(it, opt); break;
                default: break;
            }
        } catch (IOException e) {
            found = null; // fall back to a search link below
        }
        if (found != null) {
            r.url = found;
            r.exact = true;
        } else {
            r.url = searchLink(target, it, opt);
            r.exact = false;
        }
        return r;
    }

    /** Fills in the ISRC (exact recording ID) through Deezer, which helps every later match. */
    public static void enrich(Item it) {
        if (it.album || it.isrc != null || it.title.isEmpty()) return;
        try {
            JSONObject best = bestDeezerTrack(it);
            if (best != null) {
                it.isrc = emptyToNull(best.optString("isrc", ""));
                if (it.durationSec == 0) it.durationSec = best.optInt("duration", 0);
                if (it.artist.isEmpty()) {
                    JSONObject a = best.optJSONObject("artist");
                    if (a != null) it.artist = a.optString("name", "");
                }
            }
        } catch (Exception ignored) {
        }
    }

    static String searchLink(Service s, Item it, Options opt) {
        String q = cleanTitle(it.title) + (it.artist.isEmpty() ? "" : " " + primaryArtist(it.artist));
        q = q.trim();
        switch (s) {
            case SPOTIFY: return "https://open.spotify.com/search/" + Http.encPath(q);
            case APPLE_MUSIC: return "https://music.apple.com/" + country(it, opt) + "/search?term=" + Http.enc(q);
            case YOUTUBE_MUSIC: return "https://music.youtube.com/search?q=" + Http.enc(q);
            case YOUTUBE: return "https://www.youtube.com/results?search_query=" + Http.enc(q);
            case DEEZER: return "https://www.deezer.com/search/" + Http.encPath(q);
            case TIDAL: return "https://listen.tidal.com/search?q=" + Http.enc(q);
            case AMAZON_MUSIC: return "https://music.amazon.com/search/" + Http.encPath(q);
            case SOUNDCLOUD: return "https://soundcloud.com/search?q=" + Http.enc(q);
            case QOBUZ: return "https://www.qobuz.com/us-en/search?q=" + Http.enc(q);
            default: return it.sourceUrl;
        }
    }

    private static String country(Item it, Options opt) {
        if (it.country != null) return it.country;
        if (opt != null && opt.country != null && opt.country.matches("[a-z]{2}")) return opt.country;
        return "us";
    }

    private static String findApple(Item it, Options opt) throws IOException {
        String cc = country(it, opt);
        String term = cleanTitle(it.title) + " " + primaryArtist(it.artist);
        String url = "https://itunes.apple.com/search?term=" + Http.enc(term.trim())
                + "&country=" + cc + "&limit=15&entity=" + (it.album ? "album" : "song");
        JSONArray res = json(Http.get(url)).optJSONArray("results");
        if (res == null) return null;
        JSONObject best = null;
        double bestScore = 0;
        for (int i = 0; i < res.length(); i++) {
            JSONObject r = res.optJSONObject(i);
            if (r == null) continue;
            String t = it.album ? r.optString("collectionName", "") : r.optString("trackName", "");
            int dur = it.album ? 0 : r.optInt("trackTimeMillis", 0) / 1000;
            double s = score(it, t, r.optString("artistName", ""), dur);
            if (s > bestScore) {
                bestScore = s;
                best = r;
            }
        }
        if (best == null || bestScore < THRESHOLD) return null;
        String link = best.optString(it.album ? "collectionViewUrl" : "trackViewUrl", "");
        return link.isEmpty() ? null : link.replaceAll("[?&]uo=\\d+", "");
    }

    private static String findDeezer(Item it) throws IOException {
        if (it.album) {
            if (it.upc != null) {
                JSONObject a = json(Http.get("https://api.deezer.com/album/upc:" + it.upc));
                if (!a.has("error") && a.has("link")) return a.optString("link");
            }
            String q = "artist:\"" + primaryArtist(it.artist) + "\" album:\"" + cleanTitle(it.title) + "\"";
            JSONArray data = json(Http.get("https://api.deezer.com/search/album?q=" + Http.enc(q))).optJSONArray("data");
            JSONObject best = pick(it, data, true);
            return best == null ? null : best.optString("link", null);
        }
        if (it.isrc != null) {
            JSONObject t = json(Http.get("https://api.deezer.com/track/isrc:" + it.isrc));
            if (!t.has("error") && t.has("link")) return t.optString("link");
        }
        JSONObject best = bestDeezerTrack(it);
        return best == null ? null : best.optString("link", null);
    }

    private static JSONObject bestDeezerTrack(Item it) throws IOException {
        String strict = "artist:\"" + primaryArtist(it.artist) + "\" track:\"" + cleanTitle(it.title) + "\"";
        JSONObject best = null;
        if (!it.artist.isEmpty()) {
            best = pick(it, json(Http.get("https://api.deezer.com/search?q=" + Http.enc(strict))).optJSONArray("data"), false);
        }
        if (best == null) {
            String loose = cleanTitle(it.title) + " " + primaryArtist(it.artist);
            best = pick(it, json(Http.get("https://api.deezer.com/search?q=" + Http.enc(loose.trim()))).optJSONArray("data"), false);
        }
        if (best != null && !best.has("isrc")) {
            // Search results leave out the ISRC; one more call fetches the full track.
            try {
                JSONObject full = json(Http.get("https://api.deezer.com/track/" + best.optLong("id")));
                if (!full.has("error")) best = full;
            } catch (IOException ignored) {
            }
        }
        return best;
    }

    private static JSONObject pick(Item it, JSONArray data, boolean album) {
        if (data == null) return null;
        JSONObject best = null;
        double bestScore = 0;
        for (int i = 0; i < data.length() && i < 15; i++) {
            JSONObject d = data.optJSONObject(i);
            if (d == null) continue;
            JSONObject a = d.optJSONObject("artist");
            double s = score(it, d.optString("title", ""), a == null ? "" : a.optString("name", ""),
                    album ? 0 : d.optInt("duration", 0));
            if (s > bestScore) {
                bestScore = s;
                best = d;
            }
        }
        return bestScore >= THRESHOLD ? best : null;
    }

    private static final Map<String, String[]> TOKEN_CACHE = new HashMap<>();

    private static String findSpotify(Item it, Options opt) throws IOException {
        if (opt == null || isBlank(opt.spotifyClientId) || isBlank(opt.spotifyClientSecret)) return null;
        String token = spotifyToken(opt.spotifyClientId.trim(), opt.spotifyClientSecret.trim());
        Map<String, String> h = new HashMap<>();
        h.put("Authorization", "Bearer " + token);
        String type = it.album ? "album" : "track";
        List<String> queries = new ArrayList<>();
        if (!it.album && it.isrc != null) queries.add("isrc:" + it.isrc);
        if (it.album && it.upc != null) queries.add("upc:" + it.upc);
        queries.add((it.album ? "album:" : "track:") + cleanTitle(it.title)
                + (it.artist.isEmpty() ? "" : " artist:" + primaryArtist(it.artist)));
        for (String q : queries) {
            Http.Response r = Http.request("GET", "https://api.spotify.com/v1/search?type=" + type
                    + "&limit=10&q=" + Http.enc(q), null, h, true);
            if (r.code == 401) {
                TOKEN_CACHE.clear();
                throw new IOException("Spotify rejected the key.");
            }
            if (r.code >= 400) continue;
            JSONObject box = json(r.body).optJSONObject(type + "s");
            JSONArray items = box == null ? null : box.optJSONArray("items");
            if (items == null) continue;
            JSONObject best = null;
            double bestScore = 0;
            for (int i = 0; i < items.length(); i++) {
                JSONObject x = items.optJSONObject(i);
                if (x == null) continue;
                JSONArray artists = x.optJSONArray("artists");
                JSONObject first = artists == null ? null : artists.optJSONObject(0);
                String an = first == null ? "" : first.optString("name", "");
                double s = score(it, x.optString("name", ""), an, it.album ? 0 : x.optInt("duration_ms", 0) / 1000);
                if (q.startsWith("isrc:") || q.startsWith("upc:")) s += 0.3;
                if (s > bestScore) {
                    bestScore = s;
                    best = x;
                }
            }
            if (best != null && bestScore >= THRESHOLD) {
                JSONObject ext = best.optJSONObject("external_urls");
                if (ext != null && ext.has("spotify")) return ext.optString("spotify");
            }
        }
        return null;
    }

    private static synchronized String spotifyToken(String id, String secret) throws IOException {
        String[] cached = TOKEN_CACHE.get(id);
        if (cached != null && Long.parseLong(cached[1]) > System.currentTimeMillis()) return cached[0];
        Map<String, String> h = new HashMap<>();
        h.put("Authorization", "Basic " + Base64.getEncoder().encodeToString(
                (id + ":" + secret).getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        h.put("Content-Type", "application/x-www-form-urlencoded");
        Http.Response r = Http.request("POST", "https://accounts.spotify.com/api/token",
                "grant_type=client_credentials", h, false);
        if (r.code != 200) throw new IOException("Spotify didn't accept the Client ID and secret.");
        JSONObject j = json(r.body);
        String tok = j.optString("access_token", "");
        long exp = System.currentTimeMillis() + (j.optInt("expires_in", 3600) - 60) * 1000L;
        TOKEN_CACHE.put(id, new String[]{tok, Long.toString(exp)});
        return tok;
    }

    /** Checks a Spotify key from the settings screen. */
    public static void testSpotifyKey(String id, String secret) throws IOException {
        TOKEN_CACHE.remove(id == null ? "" : id.trim());
        if (isBlank(id) || isBlank(secret)) throw new IOException("Fill in both fields.");
        spotifyToken(id.trim(), secret.trim());
    }

    // -------------------------------------------------------------------- TIDAL

    private static final String TIDAL_API = "https://openapi.tidal.com/v2/";

    /**
     * Exact TIDAL link with the user's own free TIDAL developer key: songs by their ISRC code,
     * albums by their barcode, else a title search that must match the title and the length.
     */
    private static String findTidal(Item it, Options opt) throws IOException {
        if (opt == null || isBlank(opt.tidalClientId) || isBlank(opt.tidalClientSecret)) return null;
        String token = tidalToken(opt.tidalClientId.trim(), opt.tidalClientSecret.trim());
        String cc = (opt.country != null && opt.country.matches("[a-z]{2}") ? opt.country : "us").toUpperCase(Locale.ROOT);
        String kind = it.album ? "album" : "track";
        if (!it.album && it.isrc != null) {
            String id = firstId(tidalGet(token, "tracks?countryCode=" + cc + "&filter%5Bisrc%5D=" + Http.enc(it.isrc)));
            if (id != null) return "https://tidal.com/browse/track/" + id;
        }
        if (it.album && it.upc != null) {
            String id = firstId(tidalGet(token, "albums?countryCode=" + cc + "&filter%5BbarcodeId%5D=" + Http.enc(it.upc)));
            if (id != null) return "https://tidal.com/browse/album/" + id;
        }
        // No code: search, then score title, artist and length like the other services.
        String type = it.album ? "albums" : "tracks";
        String q = cleanTitle(it.title) + (it.artist.isEmpty() ? "" : " " + primaryArtist(it.artist));
        JSONObject res = tidalGet(token, "searchResults?countryCode=" + cc + "&filter%5Bquery%5D=" + Http.encPath(q.trim())
                + "&include=" + type + "," + type + ".artists");
        JSONArray inc = res == null ? null : res.optJSONArray("included");
        if (inc == null) return null;
        Map<String, String> artistNames = new HashMap<>();
        for (int i = 0; i < inc.length(); i++) {
            JSONObject x = inc.optJSONObject(i);
            JSONObject a = x == null ? null : x.optJSONObject("attributes");
            if (a != null && "artists".equals(x.optString("type"))) artistNames.put(x.optString("id"), a.optString("name", ""));
        }
        String bestId = null;
        double bestScore = 0;
        for (int i = 0; i < inc.length(); i++) {
            JSONObject x = inc.optJSONObject(i);
            if (x == null || !type.equals(x.optString("type"))) continue;
            JSONObject a = x.optJSONObject("attributes");
            if (a == null) continue;
            String artist = "";
            JSONObject rel = x.optJSONObject("relationships");
            JSONObject ar = rel == null ? null : rel.optJSONObject("artists");
            JSONArray ad = ar == null ? null : ar.optJSONArray("data");
            JSONObject first = ad == null ? null : ad.optJSONObject(0);
            if (first != null) artist = artistNames.getOrDefault(first.optString("id"), "");
            String title = a.optString("title", "");
            String version = a.optString("version", "");
            if (!version.isEmpty() && !title.toLowerCase(Locale.ROOT).contains(version.toLowerCase(Locale.ROOT))) {
                title = title + " (" + version + ")";
            }
            double sc;
            if (artist.isEmpty()) {
                // No artist in the answer: only the same title with the same length counts.
                int d = isoSeconds(a.optString("duration", ""));
                boolean same = similarity(norm(cleanTitle(it.title)), norm(cleanTitle(title))) > 0.92;
                sc = !it.album && same && it.durationSec > 0 && Math.abs(d - it.durationSec) <= 2 ? 1 : 0;
            } else {
                sc = score(it, title, artist, it.album ? 0 : isoSeconds(a.optString("duration", "")));
            }
            if (sc > bestScore) {
                bestScore = sc;
                bestId = x.optString("id");
            }
        }
        if (bestId != null && bestScore >= THRESHOLD) return "https://tidal.com/browse/" + kind + "/" + bestId;
        return null;
    }

    private static JSONObject tidalGet(String token, String path) throws IOException {
        Map<String, String> h = new HashMap<>();
        h.put("Authorization", "Bearer " + token);
        h.put("Accept", "application/vnd.api+json");
        Http.Response r = Http.request("GET", TIDAL_API + path, null, h, true);
        if (r.code == 401) {
            TOKEN_CACHE.clear();
            throw new IOException("TIDAL rejected the key.");
        }
        if (r.code >= 400 || r.body == null) return null;
        return json(r.body);
    }

    /** "data" is a list for filters, an object for single items. */
    private static String firstId(JSONObject res) {
        if (res == null) return null;
        JSONArray arr = res.optJSONArray("data");
        JSONObject first = arr != null ? arr.optJSONObject(0) : res.optJSONObject("data");
        if (first == null) return null;
        String id = first.optString("id", "");
        return id.isEmpty() ? null : id;
    }

    /** "PT3M20S" -> 200 */
    static int isoSeconds(String iso) {
        Matcher m = Pattern.compile("^PT(?:(\\d+)H)?(?:(\\d+)M)?(?:(\\d+)(?:\\.\\d+)?S)?$").matcher(iso == null ? "" : iso);
        if (!m.find()) return 0;
        int h = m.group(1) == null ? 0 : Integer.parseInt(m.group(1));
        int mi = m.group(2) == null ? 0 : Integer.parseInt(m.group(2));
        int se = m.group(3) == null ? 0 : Integer.parseInt(m.group(3));
        return h * 3600 + mi * 60 + se;
    }

    private static synchronized String tidalToken(String id, String secret) throws IOException {
        String[] cached = TOKEN_CACHE.get("tidal:" + id);
        if (cached != null && Long.parseLong(cached[1]) > System.currentTimeMillis()) return cached[0];
        Map<String, String> h = new HashMap<>();
        h.put("Authorization", "Basic " + Base64.getEncoder().encodeToString(
                (id + ":" + secret).getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        h.put("Content-Type", "application/x-www-form-urlencoded");
        Http.Response r = Http.request("POST", "https://auth.tidal.com/v1/oauth2/token",
                "grant_type=client_credentials&client_id=" + Http.enc(id), h, false);
        if (r.code != 200) throw new IOException("TIDAL didn't accept the Client ID and secret.");
        JSONObject j = json(r.body);
        String tok = j.optString("access_token", "");
        if (tok.isEmpty()) throw new IOException("TIDAL didn't send a token.");
        long exp = System.currentTimeMillis() + (j.optInt("expires_in", 3600) - 60) * 1000L;
        TOKEN_CACHE.put("tidal:" + id, new String[]{tok, Long.toString(exp)});
        return tok;
    }

    /** Checks a TIDAL key from the settings screen. */
    public static void testTidalKey(String id, String secret) throws IOException {
        TOKEN_CACHE.remove("tidal:" + (id == null ? "" : id.trim()));
        if (isBlank(id) || isBlank(secret)) throw new IOException("Fill in both fields.");
        tidalToken(id.trim(), secret.trim());
    }

    // ----------------------------------------------------------------- matching

    static final double THRESHOLD = 0.72;

    /** 0..1: how sure we are that a search result is the same song. */
    static double score(Item it, String title, String artist, int durationSec) {
        double t = Math.max(similarity(norm(cleanTitle(it.title)), norm(cleanTitle(title))),
                similarity(norm(it.title), norm(title)));
        double a;
        if (it.artist.isEmpty()) {
            a = 0.6;
        } else {
            a = Math.max(similarity(norm(it.artist), norm(artist)),
                    similarity(norm(primaryArtist(it.artist)), norm(primaryArtist(artist))));
        }
        double d;
        if (it.durationSec <= 0 || durationSec <= 0) {
            d = 0.6;
        } else {
            int diff = Math.abs(it.durationSec - durationSec);
            d = diff <= 3 ? 1 : diff <= 10 ? 0.6 : diff <= 30 ? 0.2 : 0;
        }
        double s = 0.55 * t + 0.35 * a + 0.10 * d;
        // A different version (live, remix, acoustic...) is not the same song.
        if (versionTag(it.title) != versionTag(title)) s -= 0.15;
        return s;
    }

    private static final Pattern P_FEAT = Pattern.compile(
            "\\s*[(\\[](feat\\.?|ft\\.?|featuring|with|prod\\.?)\\s[^)\\]]*[)\\]]", Pattern.CASE_INSENSITIVE);
    private static final Pattern P_REMASTER = Pattern.compile(
            "\\s*(?:[(\\[][^)\\]]*(remaster|remastered|deluxe|explicit|clean|bonus|anniversary|expanded|mono|stereo)[^)\\]]*[)\\]]"
                    + "|\\s-\\s[^-]*(remaster|remastered|mono|stereo)[^-]*$)",
            Pattern.CASE_INSENSITIVE);

    static String cleanTitle(String t) {
        if (t == null) return "";
        String s = P_FEAT.matcher(t).replaceAll("");
        s = P_REMASTER.matcher(s).replaceAll("");
        s = s.replaceFirst("(?i)\\s+(feat\\.?|ft\\.?|featuring)\\s.*$", "");
        return s.trim();
    }

    static String primaryArtist(String a) {
        if (a == null) return "";
        String[] parts = a.split("(?i)\\s*(,|&|\\bfeat\\.?|\\bft\\.?|\\bfeaturing\\b|\\bx\\b|\\bwith\\b| and )\\s*");
        return parts.length > 0 && !parts[0].trim().isEmpty() ? parts[0].trim() : a.trim();
    }

    private static final String[] VERSION_WORDS = {"live", "remix", "acoustic", "instrumental", "karaoke", "cover", "sped up", "slowed", "demo"};

    private static int versionTag(String title) {
        String n = " " + norm(title) + " ";
        int bits = 0;
        for (int i = 0; i < VERSION_WORDS.length; i++) {
            if (n.contains(" " + VERSION_WORDS[i] + " ")) bits |= 1 << i;
        }
        return bits;
    }

    static String norm(String s) {
        if (s == null) return "";
        String n = Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
        n = n.toLowerCase(Locale.ROOT).replace("&", " and ").replace("’", "'").replace("'", "");
        n = n.replaceAll("[^\\p{L}\\p{N}]+", " ").trim();
        return n;
    }

    /** Dice coefficient over words: 1 for the same words, 0 for none shared. */
    static double similarity(String a, String b) {
        if (a.isEmpty() || b.isEmpty()) return 0;
        if (a.equals(b)) return 1;
        Set<String> x = new HashSet<>(Arrays.asList(a.split(" ")));
        Set<String> y = new HashSet<>(Arrays.asList(b.split(" ")));
        int common = 0;
        for (String w : x) if (y.contains(w)) common++;
        double dice = 2.0 * common / (x.size() + y.size());
        // Scripts without spaces (Japanese, Chinese...) compare as whole strings.
        if (x.size() == 1 && y.size() == 1) {
            if (a.contains(b) || b.contains(a)) dice = Math.max(dice, 0.8);
        }
        return dice;
    }

    // ------------------------------------------------------------------ helpers

    static JSONObject json(String s) throws IOException {
        try {
            return new JSONObject(s);
        } catch (Exception e) {
            throw new IOException("Unexpected answer from the music service.");
        }
    }

    /** Reads <meta property|name="key" content="..."> in either attribute order. */
    static String meta(String html, String key) {
        String k = Pattern.quote(key);
        Matcher m = Pattern.compile("<meta[^>]+(?:property|name)=[\"']" + k + "[\"'][^>]*content=[\"']([^\"']*)[\"']",
                Pattern.CASE_INSENSITIVE).matcher(html);
        if (m.find()) return unescape(m.group(1)).trim();
        m = Pattern.compile("<meta[^>]+content=[\"']([^\"']*)[\"'][^>]*(?:property|name)=[\"']" + k + "[\"']",
                Pattern.CASE_INSENSITIVE).matcher(html);
        return m.find() ? unescape(m.group(1)).trim() : "";
    }

    static String tag(String html, String name) {
        Matcher m = Pattern.compile("<" + name + "[^>]*>([^<]*)</" + name + ">", Pattern.CASE_INSENSITIVE).matcher(html);
        return m.find() ? unescape(m.group(1)).trim() : "";
    }

    static String unescape(String s) {
        String r = s.replace("&amp;", "&").replace("&quot;", "\"").replace("&#39;", "'")
                .replace("&#x27;", "'").replace("&apos;", "'").replace("&lt;", "<").replace("&gt;", ">");
        Matcher m = Pattern.compile("&#(x?)([0-9a-fA-F]+);").matcher(r);
        StringBuffer sb = new StringBuffer();
        while (m.find()) {
            int cp;
            try {
                cp = Integer.parseInt(m.group(2), m.group(1).isEmpty() ? 10 : 16);
            } catch (NumberFormatException e) {
                cp = '?';
            }
            m.appendReplacement(sb, Matcher.quoteReplacement(new String(Character.toChars(cp))));
        }
        m.appendTail(sb);
        return sb.toString();
    }

    private static String emptyToNull(String s) {
        return s == null || s.isEmpty() ? null : s;
    }

    private static boolean isBlank(String s) {
        return s == null || s.trim().isEmpty();
    }
}
