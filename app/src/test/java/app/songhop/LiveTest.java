package app.songhop;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assume.assumeTrue;

import org.junit.Before;
import org.junit.Test;

/**
 * Calls the real music services, the same way the app does on a phone.
 * Runs only with SONGHOP_LIVE=1 (see .github/workflows/build.yml).
 */
public class LiveTest {
    private final Music.Options opt = new Music.Options();
    private static Boolean deezerUp;

    /** Deezer refuses some cloud servers ("Access Denied"); phones are fine. */
    private static boolean deezerUp() {
        if (deezerUp == null) {
            try {
                deezerUp = Http.get("https://api.deezer.com/track/3135556").startsWith("{");
            } catch (Exception e) {
                deezerUp = false;
            }
            if (!deezerUp) System.out.println("NOTE  Deezer API refuses this server; Deezer checks skipped");
        }
        return deezerUp;
    }

    private void assertDeezerExact(Music.Result r) {
        if (deezerUp()) assertTrue(r.exact);
    }

    @Before
    public void onlyWhenAsked() {
        assumeTrue("set SONGHOP_LIVE=1 to call the real services",
                "1".equals(System.getProperty("songhop.live")));
        opt.spotifyClientId = System.getenv("SPOTIFY_CLIENT_ID");
        opt.spotifyClientSecret = System.getenv("SPOTIFY_CLIENT_SECRET");
        opt.tidalClientId = System.getenv("TIDAL_CLIENT_ID");
        opt.tidalClientSecret = System.getenv("TIDAL_CLIENT_SECRET");
    }

    private Music.Item read(String url) throws Exception {
        Music.Item it = Music.read(url);
        System.out.println("READ  " + url + "\n   -> " + it.display() + " | album=" + it.album
                + " | " + it.durationSec + "s | isrc=" + it.isrc);
        return it;
    }

    private Music.Result to(Music.Item it, Music.Service s) throws Exception {
        if (s == Music.Service.DEEZER || s == Music.Service.SPOTIFY || s == Music.Service.TIDAL) Music.enrich(it);
        Music.Result r = Music.convert(it, s, opt);
        System.out.println("   => " + s.label + (r.exact ? " [exact] " : " [search] ") + r.url);
        return r;
    }

    @Test
    public void spotifyTrack() throws Exception {
        Music.Item it = read("https://open.spotify.com/track/4PTG3Z6ehGkBFwjybzWkR8?si=test");
        assertTrue(it.title.toLowerCase().contains("never gonna give you up"));
        assertTrue(it.artist.toLowerCase().contains("rick astley"));
        Music.Result apple = to(it, Music.Service.APPLE_MUSIC);
        assertTrue(apple.exact);
        assertTrue(apple.url.startsWith("https://music.apple.com/"));
        assertDeezerExact(to(it, Music.Service.DEEZER));
        to(it, Music.Service.YOUTUBE_MUSIC);
        to(it, Music.Service.TIDAL);
        to(it, Music.Service.UNIVERSAL);
    }

    @Test
    public void appleTrackToSpotify() throws Exception {
        // Find an Apple Music link first, then convert it back, like a user would.
        Music.Item seed = new Music.Item();
        seed.title = "Bohemian Rhapsody";
        seed.artist = "Queen";
        String appleUrl = Music.convert(seed, Music.Service.APPLE_MUSIC, opt).url;
        Music.Item it = read(appleUrl);
        assertTrue(it.title.toLowerCase().contains("bohemian rhapsody"));
        assertEquals("Queen", it.artist);
        Music.Result sp = to(it, Music.Service.SPOTIFY);
        assertTrue(sp.url.startsWith("https://open.spotify.com/"));
        assertDeezerExact(to(it, Music.Service.DEEZER));
    }

    @Test
    public void spotifyAlbum() throws Exception {
        Music.Item it = read("https://open.spotify.com/album/6N9PS4QXF1D0OWPk0Sxtb4");
        assertTrue(it.album);
        to(it, Music.Service.APPLE_MUSIC);
        to(it, Music.Service.DEEZER);
    }

    @Test
    public void youtubeVideo() throws Exception {
        Music.Item it = read("https://www.youtube.com/watch?v=dQw4w9WgXcQ");
        assertTrue(it.title.toLowerCase().contains("never gonna give you up"));
        assertTrue(to(it, Music.Service.APPLE_MUSIC).exact);
        assertDeezerExact(to(it, Music.Service.DEEZER));
    }

    @Test
    public void deezerTrack() throws Exception {
        assumeTrue(deezerUp());
        Music.Item seed = new Music.Item();
        seed.title = "Blinding Lights";
        seed.artist = "The Weeknd";
        String dz = Music.convert(seed, Music.Service.DEEZER, opt).url;
        Music.Item it = read(dz);
        assertTrue(it.isrc != null);
        assertTrue(to(it, Music.Service.APPLE_MUSIC).exact);
        to(it, Music.Service.SPOTIFY);
    }

    @Test
    public void shortLinkAndOthers() throws Exception {
        String[] links = {
                "https://tidal.com/browse/track/77646170",
                                "https://music.youtube.com/watch?v=lYBUbBu4W08",
        };
        for (String l : links) {
            try {
                Music.Item it = read(l);
                to(it, Music.Service.APPLE_MUSIC);
            } catch (Exception e) {
                System.out.println("   !! " + l + " -> " + e);
            }
        }
    }

    @Test
    public void tidalWithKey() throws Exception {
        assumeTrue("no TIDAL key in secrets", opt.tidalClientId != null && !opt.tidalClientId.isEmpty());
        Music.testTidalKey(opt.tidalClientId, opt.tidalClientSecret);
        Music.Item it = new Music.Item();
        it.title = "Never Gonna Give You Up";
        it.artist = "Rick Astley";
        it.durationSec = 213;
        it.isrc = "GBARL9300135";
        Music.Result r = Music.convert(it, Music.Service.TIDAL, opt);
        System.out.println("TIDAL isrc -> " + (r.exact ? "[exact] " : "[search] ") + r.url);
        assertTrue(r.exact);
        assertTrue(r.url.matches("https://tidal\\.com/browse/track/\\d+"));
        to(read("https://www.youtube.com/watch?v=dQw4w9WgXcQ"), Music.Service.TIDAL);
        Music.Item q = new Music.Item();
        q.title = "Bohemian Rhapsody - Remastered 2011";
        q.artist = "Queen";
        q.durationSec = 355;
        Music.Result s = Music.convert(q, Music.Service.TIDAL, opt);
        System.out.println("TIDAL search -> " + (s.exact ? "[exact] " : "[search] ") + s.url);
        assertTrue(s.exact);
    }

    @Test
    public void qobuzAlbumPage() throws Exception {
        Music.Item it = read("https://www.qobuz.com/us-en/album/after-hours-the-weeknd/plh8ylzjzsyob");
        assertTrue(it.title.toLowerCase(java.util.Locale.ROOT).contains("after hours"));
        assertTrue(it.artist.toLowerCase(java.util.Locale.ROOT).contains("weeknd"));
        to(it, Music.Service.APPLE_MUSIC);
        Http.Response r = Http.request("GET", Music.searchLink(Music.Service.QOBUZ, it, opt), null, null, true);
        System.out.println("Qobuz search -> HTTP " + r.code + " " + r.url
                + (r.code == 403 ? " (Qobuz refuses servers; not checked)" : ""));
        assertTrue(r.code < 400 || r.code == 403);
    }

    @Test
    public void universalPageWorks() throws Exception {
        Http.Response r = Http.request("GET", "https://song.link/https://open.spotify.com/track/4PTG3Z6ehGkBFwjybzWkR8",
                null, null, true);
        System.out.println("song.link -> HTTP " + r.code + " " + r.url + " has Apple link: "
                + r.body.contains("music.apple.com"));
        assertTrue(r.code < 400);
    }
}
