package app.songhop;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Offline tests: link recognition and matching rules. No network. */
public class MusicTest {

    @Test
    public void findsLinkInSharedText() {
        assertEquals("https://open.spotify.com/track/4PTG3Z6ehGkBFwjybzWkR8?si=abc",
                Music.findUrl("Listen to this! https://open.spotify.com/track/4PTG3Z6ehGkBFwjybzWkR8?si=abc."));
        assertNull(Music.findUrl("no link here"));
    }

    @Test
    public void recognisesServices() {
        Music.Item s = Music.identify("https://open.spotify.com/intl-de/track/4PTG3Z6ehGkBFwjybzWkR8?si=x");
        assertEquals(Music.Service.SPOTIFY, s.source);
        assertEquals("4PTG3Z6ehGkBFwjybzWkR8", s.sourceId);
        assertEquals("https://open.spotify.com/track/4PTG3Z6ehGkBFwjybzWkR8", s.sourceUrl);
        assertFalse(s.album);

        Music.Item a = Music.identify("https://music.apple.com/gb/album/never-gonna-give-you-up/1558533900?i=1558534271");
        assertEquals(Music.Service.APPLE_MUSIC, a.source);
        assertEquals("1558534271", a.sourceId);
        assertEquals("gb", a.country);
        assertFalse(a.album);

        Music.Item al = Music.identify("https://music.apple.com/us/album/whenever-you-need-somebody/1558533900");
        assertTrue(al.album);
        assertEquals("1558533900", al.sourceId);

        Music.Item song = Music.identify("https://music.apple.com/us/song/never-gonna-give-you-up/1558534271");
        assertEquals("1558534271", song.sourceId);

        Music.Item d = Music.identify("https://www.deezer.com/en/track/781592622");
        assertEquals(Music.Service.DEEZER, d.source);
        assertEquals("781592622", d.sourceId);

        Music.Item y = Music.identify("https://music.youtube.com/watch?v=lYBUbBu4W08&si=abc");
        assertEquals(Music.Service.YOUTUBE_MUSIC, y.source);
        assertEquals("lYBUbBu4W08", y.sourceId);
        assertEquals(Music.Service.YOUTUBE, Music.identify("https://youtu.be/dQw4w9WgXcQ?t=3").source);

        assertEquals(Music.Service.TIDAL, Music.identify("https://tidal.com/browse/track/1234567").source);
        Music.Item q = Music.identify("https://www.qobuz.com/us-en/album/after-hours-the-weeknd/plh8ylzjzsyob");
        assertEquals(Music.Service.QOBUZ, q.source);
        assertTrue(q.album);
        assertEquals("plh8ylzjzsyob", q.sourceId);
        Music.Item qt = Music.identify("https://open.qobuz.com/track/58411946?si=x");
        assertEquals(Music.Service.QOBUZ, qt.source);
        assertEquals("58411946", qt.sourceId);
        assertFalse(qt.album);
        assertNull(Music.identify("https://play.qobuz.com/playlist/1234").sourceId);
        Music.Item sc = Music.identify("https://soundcloud.com/rick-astley-official/never-gonna-give-you-up-4");
        assertEquals(Music.Service.SOUNDCLOUD, sc.source);

        assertNull(Music.identify("https://spotify.link/abcdef"));
        assertNull(Music.identify("https://example.com/"));
        Music.Item playlist = Music.identify("https://open.spotify.com/playlist/37i9dQZF1DXcBWIGoYBM5M");
        assertNotNull(playlist);
        assertNull(playlist.sourceId);
    }

    @Test
    public void cleansTitles() {
        assertEquals("Here Comes the Sun", Music.cleanTitle("Here Comes the Sun - Remastered 2009"));
        assertEquals("Stay", Music.cleanTitle("Stay (feat. Justin Bieber)"));
        assertEquals("Song", Music.cleanTitle("Song [2015 Remaster]"));
        assertEquals("Daft Punk", Music.primaryArtist("Daft Punk, Pharrell Williams"));
        assertEquals("Simon", Music.primaryArtist("Simon & Garfunkel"));
    }

    @Test
    public void scoresMatches() {
        Music.Item it = new Music.Item();
        it.title = "Here Comes the Sun - Remastered 2009";
        it.artist = "The Beatles";
        it.durationSec = 185;
        assertTrue(Music.score(it, "Here Comes The Sun (Remastered 2009)", "The Beatles", 186) > Music.THRESHOLD);
        assertTrue(Music.score(it, "Here Comes the Sun (Live)", "The Beatles", 200) < Music.score(it, "Here Comes the Sun", "The Beatles", 185));
        assertTrue(Music.score(it, "Yesterday", "The Beatles", 125) < Music.THRESHOLD);
        assertTrue(Music.score(it, "Here Comes the Sun", "Nina Simone", 220) < Music.THRESHOLD);
    }

    @Test
    public void readsMetaTags() {
        String html = "<html><head><title>Never Gonna Give You Up - song and lyrics by Rick Astley | Spotify</title>"
                + "<meta property=\"og:title\" content=\"Never Gonna Give You Up\"/>"
                + "<meta content=\"Rick Astley\" name=\"music:musician_description\"/></head></html>";
        assertEquals("Never Gonna Give You Up", Music.meta(html, "og:title"));
        assertEquals("Rick Astley", Music.meta(html, "music:musician_description"));
        assertEquals("Tom & Jerry's", Music.unescape("Tom &amp; Jerry&#x27;s"));
    }

    @Test
    public void tidalDurations() {
        assertEquals(200, Music.isoSeconds("PT3M20S"));
        assertEquals(3725, Music.isoSeconds("PT1H2M5S"));
        assertEquals(59, Music.isoSeconds("PT59.4S"));
        assertEquals(0, Music.isoSeconds("bad"));
    }

    @Test
    public void searchLinks() {
        Music.Item it = new Music.Item();
        it.title = "Never Gonna Give You Up";
        it.artist = "Rick Astley";
        assertEquals("https://open.spotify.com/search/Never%20Gonna%20Give%20You%20Up%20Rick%20Astley",
                Music.searchLink(Music.Service.SPOTIFY, it, null));
        assertEquals("https://music.youtube.com/search?q=Never+Gonna+Give+You+Up+Rick+Astley",
                Music.searchLink(Music.Service.YOUTUBE_MUSIC, it, null));
        assertEquals("https://www.qobuz.com/us-en/search?q=Never+Gonna+Give+You+Up+Rick+Astley",
                Music.searchLink(Music.Service.QOBUZ, it, null));
    }
}
