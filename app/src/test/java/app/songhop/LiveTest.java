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

    @Before
    public void onlyWhenAsked() {
        assumeTrue("set SONGHOP_LIVE=1 to call the real services",
                "1".equals(System.getProperty("songhop.live")));
        opt.spotifyClientId = System.getenv("SPOTIFY_CLIENT_ID");
        opt.spotifyClientSecret = System.getenv("SPOTIFY_CLIENT_SECRET");
    }

    private Music.Item read(String url) throws Exception {
        Music.Item it = Music.read(url);
        System.out.println("READ  " + url + "\n   -> " + it.display() + " | album=" + it.album
                + " | " + it.durationSec + "s | isrc=" + it.isrc);
        return it;
    }

    private Music.Result to(Music.Item it, Music.Service s) throws Exception {
        if (s == Music.Service.DEEZER || s == Music.Service.SPOTIFY) Music.enrich(it);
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
        Music.Result deezer = to(it, Music.Service.DEEZER);
        assertTrue(deezer.exact);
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
        assertTrue(to(it, Music.Service.DEEZER).exact);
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
        assertTrue(to(it, Music.Service.DEEZER).exact);
    }

    @Test
    public void deezerTrack() throws Exception {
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
                "https://soundcloud.com/rick-astley-official/never-gonna-give-you-up-4",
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
    public void dumpSpotifyPages() throws Exception {
        for (String u : new String[]{"https://open.spotify.com/track/4PTG3Z6ehGkBFwjybzWkR8",
                "https://open.spotify.com/embed/track/4PTG3Z6ehGkBFwjybzWkR8"}) {
            String html = Http.get(u);
            System.out.println("PAGE " + u + " (" + html.length() + " chars) title=" + Music.tag(html, "title"));
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("<meta[^>]{0,300}>").matcher(html);
            while (m.find()) System.out.println("   META " + m.group());
            for (String key : new String[]{"\"artists\"", "\"isrc\"", "\"duration\"", "\"subtitle\""}) {
                int i = html.indexOf(key);
                System.out.println("   KEY " + key + " -> " + (i < 0 ? "none" : html.substring(i, Math.min(html.length(), i + 200))));
            }
        }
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
