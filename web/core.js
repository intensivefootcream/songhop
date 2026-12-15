// SongHop converter, shared by the web app (index.html) and the Node tests.
// https://github.com/intensivefootcream/songhop · MIT licence
//
// No account, no tracking, no SongHop server: it asks the music services
// directly (iTunes Search, Deezer, YouTube, SoundCloud, Spotify).
// Same rules as the Android app (Music.java).


const SERVICES = [
  { id: "spotify", label: "Spotify" },
  { id: "apple", label: "Apple Music" },
  { id: "ytmusic", label: "YouTube Music" },
  { id: "youtube", label: "YouTube" },
  { id: "deezer", label: "Deezer" },
  { id: "tidal", label: "TIDAL" },
  { id: "qobuz", label: "Qobuz" },
  { id: "amazon", label: "Amazon Music" },
  { id: "soundcloud", label: "SoundCloud" },
  { id: "universal", label: "Any app (song.link page)" },
];
const LABEL = Object.fromEntries(SERVICES.map((s) => [s.id, s.label]));

const BROWSER_UA =
  "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Safari/537.36";

class NotMusic extends Error {}

// ------------------------------------------------------------------ links

function findUrl(text) {
  if (!text) return null;
  const m = String(text).match(/https?:\/\/[^\s<>"']+/);
  if (!m) return null;
  return m[0].replace(/[.,;:!?)\]}]+$/, "");
}

const P = {
  apple: /https?:\/\/(?:music|itunes|geo\.music)\.apple\.com\/(?:([a-z]{2})\/)?(album|song|playlist|artist|music-video)\/(?:[^/?#]+\/)?(?:id)?([A-Za-z0-9.]+)/i,
  appleI: /[?&]i=(\d+)/,
  spotify: /https?:\/\/open\.spotify\.com\/(?:intl-[a-z-]+\/)?(?:embed\/)?(track|album|playlist|artist|episode|show)\/([A-Za-z0-9]+)/i,
  deezer: /https?:\/\/(?:www\.)?deezer\.com\/(?:[a-z]{2}(?:-[a-z]{2})?\/)?(track|album|playlist|artist)\/(\d+)/i,
  youtube: /https?:\/\/(?:www\.|m\.|music\.)?(?:youtube\.com\/(?:watch\?(?:[^#]*&)?v=|shorts\/|embed\/|live\/)|youtu\.be\/)([A-Za-z0-9_-]{11})/i,
  tidal: /https?:\/\/(?:www\.|listen\.)?tidal\.com\/(?:browse\/)?(track|album|playlist|artist)\/(\d+)/i,
  qobuz: /https?:\/\/(?:www\.|open\.|play\.)?qobuz\.com\/(?:[a-z]{2}-[a-z]{2}\/)?(track|album|playlist|artist|interpreter|label)\/(?:([^/?#]+)\/)?([A-Za-z0-9]+)(?=[/?#]|$)/i,
  soundcloud: /https?:\/\/(?:www\.|m\.)?soundcloud\.com\/([^/?#]+)\/(sets\/)?([^/?#]+)/i,
  amazon: /https?:\/\/music\.amazon\.[a-z.]+\/(albums|tracks)\/([A-Z0-9]+)(?:[^#]*[?&]trackAsin=([A-Z0-9]+))?/i,
};

function newItem(url) {
  return { source: null, sourceId: null, sourceUrl: url, album: false, title: "", artist: "", albumName: "", durationSec: 0, isrc: null, upc: null, country: null, artwork: "" };
}

function identify(url) {
  if (!url) return null;
  const it = newItem(url);
  let m;
  if ((m = url.match(P.spotify))) {
    it.source = "spotify";
    const kind = m[1].toLowerCase();
    it.album = kind === "album";
    if (!it.album && kind !== "track") return it;
    it.sourceId = m[2];
    it.sourceUrl = `https://open.spotify.com/${it.album ? "album" : "track"}/${it.sourceId}`;
    return it;
  }
  if ((m = url.match(P.apple))) {
    it.source = "apple";
    it.country = m[1] ? m[1].toLowerCase() : null;
    const kind = m[2].toLowerCase();
    const mi = url.match(P.appleI);
    if (kind === "album" && mi) it.sourceId = mi[1];
    else if (kind === "album") { it.album = true; it.sourceId = m[3]; }
    else if (kind === "song") it.sourceId = m[3];
    return it;
  }
  if ((m = url.match(P.deezer))) {
    it.source = "deezer";
    const kind = m[1].toLowerCase();
    if (kind !== "track" && kind !== "album") return it;
    it.album = kind === "album";
    it.sourceId = m[2];
    it.sourceUrl = `https://www.deezer.com/${kind}/${it.sourceId}`;
    return it;
  }
  if ((m = url.match(P.youtube))) {
    it.source = url.includes("music.youtube.com") ? "ytmusic" : "youtube";
    it.sourceId = m[1];
    it.sourceUrl = (it.source === "ytmusic" ? "https://music.youtube.com/watch?v=" : "https://www.youtube.com/watch?v=") + it.sourceId;
    return it;
  }
  if ((m = url.match(P.tidal))) {
    it.source = "tidal";
    const kind = m[1].toLowerCase();
    if (kind !== "track" && kind !== "album") return it;
    it.album = kind === "album";
    it.sourceId = m[2];
    it.sourceUrl = `https://tidal.com/browse/${kind}/${it.sourceId}`;
    return it;
  }
  if ((m = url.match(P.qobuz))) {
    it.source = "qobuz";
    const kind = m[1].toLowerCase();
    if (kind !== "track" && kind !== "album") return it;
    it.album = kind === "album";
    it.sourceId = m[3];
    it.sourceUrl = m[0];
    return it;
  }
  if ((m = url.match(P.amazon))) {
    it.source = "amazon";
    it.album = !m[3] && m[1].toLowerCase() === "albums";
    it.sourceId = m[3] || m[2];
    return it;
  }
  if ((m = url.match(P.soundcloud)) && !/^https?:\/\/on\.soundcloud/.test(url)) {
    const user = m[1].toLowerCase();
    if (["search", "discover", "you"].includes(user)) return null;
    it.source = "soundcloud";
    it.album = !!m[2];
    it.sourceId = `${m[1]}/${it.album ? "sets/" : ""}${m[3]}`;
    it.sourceUrl = `https://soundcloud.com/${it.sourceId}`;
    return it;
  }
  return null;
}

// ------------------------------------------------------------- step 1: read

async function read(http, shared, opt) {
  const url = findUrl(shared);
  if (!url) throw new NotMusic("No link found in what was shared.");
  let it = identify(url);
  if (!it) {
    const r = await http.get(url); // short link: follow redirects
    it = identify(r.url);
    if (!it) {
      const found = findKnownLink(r.body || "");
      if (found) it = identify(found);
    }
    if (!it) {
      it = newItem(r.url);
      readGenericPage(it, r.body || "");
      if (!it.title) throw new NotMusic("This doesn't look like a song or album link.");
      return it;
    }
  }
  if (!it.sourceId) throw new NotMusic("Only songs and albums can be converted, not playlists, artists or podcasts.");
  switch (it.source) {
    case "apple": await readApple(http, it); break;
    case "spotify": await readSpotify(http, it, opt || {}); break;
    case "deezer": await readDeezer(http, it); break;
    case "youtube": case "ytmusic": await readYouTube(http, it); break;
    case "soundcloud": await readSoundCloud(http, it); break;
    case "qobuz": await readQobuz(http, it); break;
    default: readGenericPage(it, await getText(http, it.sourceUrl));
  }
  if (!it.title) throw new Error(`Couldn't read the song name from ${LABEL[it.source]}.`);
  return it;
}

function findKnownLink(body) {
  const re = /https?:\\?\/\\?\/(?:open\.spotify\.com|music\.apple\.com|www\.deezer\.com|music\.youtube\.com|www\.youtube\.com|tidal\.com|open\.qobuz\.com)[^"'\s<>]+/g;
  let m;
  while ((m = re.exec(body))) {
    const u = m[0].replace(/\\\//g, "/");
    const it = identify(u);
    if (it && it.sourceId) return u;
  }
  return null;
}

async function getText(http, url) {
  const r = await http.get(url);
  if (r.status >= 400) throw new Error(`HTTP ${r.status} from ${url.split("/")[2]}`);
  return r.body;
}

async function getJSON(http, url, headers) {
  const r = await http.get(url, headers);
  try { return JSON.parse(r.body); } catch (e) { throw new Error("Unexpected answer from the music service."); }
}

async function readApple(http, it) {
  const cc = it.country || "us";
  const j = await getJSON(http, `https://itunes.apple.com/lookup?id=${it.sourceId}&country=${cc}`);
  const r = (j.results || [])[0];
  if (!r) throw new Error(`Apple Music didn't find this item in store ${cc.toUpperCase()}.`);
  it.artist = r.artistName || "";
  it.albumName = r.collectionName || "";
  it.artwork = (r.artworkUrl100 || "").replace("100x100", "300x300");
  if (it.album) it.title = it.albumName;
  else { it.title = r.trackName || ""; it.durationSec = Math.floor((r.trackTimeMillis || 0) / 1000); }
}

async function readDeezer(http, it) {
  const j = await getJSON(http, `https://api.deezer.com/${it.album ? "album" : "track"}/${it.sourceId}`);
  if (j.error) throw new Error("Deezer didn't find this item.");
  it.title = j.title || "";
  it.artist = (j.artist && j.artist.name) || "";
  it.artwork = j.cover_medium || (j.album && j.album.cover_medium) || "";
  if (it.album) { it.albumName = it.title; it.upc = j.upc || null; }
  else {
    it.albumName = (j.album && j.album.title) || "";
    it.durationSec = j.duration || 0;
    it.isrc = j.isrc || null;
  }
}

// Spotify's normal page is an empty web-player shell for scripts, but its
// embed page (the one used for website players) carries the song details.
async function readSpotify(http, it, opt) {
  const kind = it.album ? "album" : "track";
  // 1. With the user's own Spotify key: exact details from Spotify's API.
  if (opt.spotifyClientId && opt.spotifyClientSecret) {
    try {
      const token = await spotifyToken(http, opt.spotifyClientId.trim(), opt.spotifyClientSecret.trim());
      const j = await getJSON(http, `https://api.spotify.com/v1/${kind}s/${it.sourceId}`, { Authorization: "Bearer " + token });
      if (j.name) {
        it.title = j.name;
        it.artist = (j.artists && j.artists[0] && j.artists[0].name) || "";
        const imgs = (it.album ? j.images : j.album && j.album.images) || [];
        it.artwork = (imgs[1] || imgs[0] || {}).url || "";
        if (it.album) { it.albumName = it.title; it.upc = (j.external_ids || {}).upc || null; }
        else { it.durationSec = Math.floor((j.duration_ms || 0) / 1000); it.isrc = (j.external_ids || {}).isrc || null; }
        return;
      }
    } catch (e) { /* fall through */ }
  }
  // 2. Spotify's embed page has title, artist and length. Apps can read it; browsers can't (CORS).
  let html = "";
  try { html = await getText(http, `https://open.spotify.com/embed/${kind}/${it.sourceId}`); } catch (e) { html = ""; }
  let title = "", artist = "";
  if (html) {
    const esc = it.sourceId.replace(/[.*+?^${}()|[\]\\]/g, "\\$&");
    const name = html.match(new RegExp(`"name":"((?:[^"\\\\]|\\\\.)*)","uri":"spotify:${kind}:${esc}`));
    if (name) title = jsonString(name[1]);
    const a = html.match(/"artists":\[\{"name":"((?:[^"\\]|\\.)*)"/);
    if (a) artist = jsonString(a[1]);
    const pageTitle = tag(html, "title").replace(/\s*\|\s*Spotify\s*$/, "");
    const dash = pageTitle.lastIndexOf(" - ");
    if (dash > 0) {
      if (!title) title = pageTitle.slice(0, dash).trim();
      if (!artist) artist = pageTitle.slice(dash + 3).trim();
    }
    const d = html.match(/"duration":(\d+)/);
    if (d && !it.album) it.durationSec = Math.floor(parseInt(d[1], 10) / 1000);
  }
  // 3. oEmbed works everywhere but only gives the title and cover; the page then asks "which one?".
  try {
    const o = await getJSON(http, "https://open.spotify.com/oembed?url=" + encodeURIComponent(it.sourceUrl));
    if (!title) title = o.title || "";
    it.artwork = o.thumbnail_url || "";
  } catch (e) { if (!title) throw e; }
  it.title = title;
  it.artist = artist;
  if (it.album) it.albumName = title;
}

/** Songs with this title, to let the user pick when the artist is unknown (Spotify in a browser). */
async function candidates(http, it, opt) {
  const cc = country(it, opt);
  const j = await getJSON(http, `https://itunes.apple.com/search?term=${encodeURIComponent(cleanTitle(it.title))}&country=${cc}&limit=25&entity=${it.album ? "album" : "song"}`);
  const seen = new Set(), out = [];
  const want = norm(cleanTitle(it.title));
  for (const r of j.results || []) {
    const t = it.album ? r.collectionName : r.trackName;
    if (similarity(want, norm(cleanTitle(t || ""))) < 0.6) continue;
    if (versionTag(it.title) !== versionTag(t || "")) continue; // no live/remix/cover unless asked
    const key = norm(r.artistName || "");
    if (seen.has(key)) continue;
    seen.add(key);
    out.push({ title: t, artist: r.artistName || "", artwork: (r.artworkUrl100 || "").replace("100x100", "300x300"),
      durationSec: it.album ? 0 : Math.floor((r.trackTimeMillis || 0) / 1000),
      apple: (r[it.album ? "collectionViewUrl" : "trackViewUrl"] || "").replace(/[?&]uo=\d+/, "") });
    if (out.length >= 6) break;
  }
  return out;
}

function jsonString(raw) {
  try { return JSON.parse('"' + raw + '"'); } catch (e) { return raw; }
}

const YT_JUNK = /\s*[(\[][^)\]]*(official|video|audio|lyric|visuali[sz]er|music video|hd|hq|4k|remaster|mv)[^)\]]*[)\]]/gi;

async function readYouTube(http, it) {
  const o = await getJSON(http, "https://www.youtube.com/oembed?format=json&url=" +
    encodeURIComponent("https://www.youtube.com/watch?v=" + it.sourceId));
  let title = o.title || "";
  const author = o.author_name || "";
  let artist = author.replace(/\s*-\s*Topic$/, "").replace(/VEVO$/i, "").trim();
  title = title.replace(YT_JUNK, "").trim();
  let dash = title.indexOf(" - ");
  if (dash < 0) dash = title.indexOf(" – ");
  if (dash > 0) {
    const left = title.slice(0, dash).trim();
    const right = title.slice(dash + 3).trim();
    if (!artist || similarity(norm(left), norm(artist)) > 0.4 || !author.endsWith(" - Topic")) {
      artist = left;
      title = right;
    }
  }
  it.title = title;
  it.artist = artist;
  it.artwork = o.thumbnail_url || "";
}

async function readSoundCloud(http, it) {
  const o = await getJSON(http, "https://soundcloud.com/oembed?format=json&url=" + encodeURIComponent(it.sourceUrl));
  let author = o.author_name || "";
  let title = o.title || "";
  if (author && title.endsWith(" by " + author)) title = title.slice(0, title.length - author.length - 4);
  const dash = title.indexOf(" - ");
  if (dash > 0) { author = title.slice(0, dash).trim(); title = title.slice(dash + 3).trim(); }
  it.title = title;
  it.artist = author;
  it.artwork = o.thumbnail_url || "";
  if (it.album) it.albumName = title;
}

// Qobuz has no public API: read the page, else use the name in the link (".../album/after-hours-the-weeknd/id").
async function readQobuz(http, it) {
  try {
    const html = await getText(http, it.sourceUrl);
    readGenericPage(it, html);
    // Title is "After Hours (Deluxe), The Weeknd - Qobuz (United States)";
    // the description says "... download After Hours (Deluxe) by The Weeknd."
    const d = meta(html, "og:description").match(/(?:download|stream) (.+?) by (.+?)\.(?:\s|$)/);
    if (d) { it.title = d[1].trim(); it.artist = d[2].trim(); }
    else if (!it.artist && it.title.lastIndexOf(", ") > 0) {
      const c = it.title.lastIndexOf(", ");
      it.artist = it.title.slice(c + 2).trim();
      it.title = it.title.slice(0, c).trim();
    }
  } catch (e) { /* browsers can't read it */ }
  if (/^\s*$|^qobuz(\s|:|$)/i.test(it.title || "")) it.title = "";
  if (!it.title) {
    const m = it.sourceUrl.match(P.qobuz);
    if (m && m[2]) { it.title = m[2].replace(/-/g, " ").trim(); it.artist = ""; await splitSlug(http, it); }
  }
}

// "after hours the weeknd" -> title "After Hours", artist "The Weeknd", using iTunes Search.
async function splitSlug(http, it) {
  try {
    const j = JSON.parse((await http.get(`https://itunes.apple.com/search?term=${encodeURIComponent(it.title)}&limit=10&entity=${it.album ? "album" : "song"}`)).body);
    const want = norm(it.title);
    for (const x of j.results || []) {
      const name = (it.album ? x.collectionName : x.trackName) || "";
      if (similarity(want, norm(name + " " + (x.artistName || ""))) > 0.9) { it.title = name; it.artist = x.artistName || ""; return; }
    }
  } catch (e) { /* keep the words from the link */ }
}

function readGenericPage(it, html) {
  let title = meta(html, "og:title") || tag(html, "title");
  let artist = meta(html, "music:musician_description") || meta(html, "twitter:audio:artist_name");
  title = title.replace(/\s*(\||-|on) (TIDAL|Amazon Music|Spotify|Deezer|Qobuz)\b.*$/, "").trim();
  const by = title.match(/^(.*) by (.*)$/);
  if (!artist && by) { title = by[1].trim(); artist = by[2].trim(); }
  const dash = title.indexOf(" - ");
  if (!artist && dash > 0) { artist = title.slice(0, dash).trim(); title = title.slice(dash + 3).trim(); }
  it.title = title;
  it.artist = artist;
}

// ---------------------------------------------------------- step 2: convert

async function convert(http, it, target, opt) {
  opt = opt || {};
  const r = { service: target, url: null, exact: false, item: it };
  if (target === it.source && it.sourceUrl) { r.url = it.sourceUrl; r.exact = true; return r; }
  if (target === "universal") {
    r.url = `https://${it.album ? "album" : "song"}.link/${it.sourceUrl}`;
    r.exact = true;
    return r;
  }
  let found = null;
  try {
    if (target === "apple") found = await findApple(http, it, opt);
    else if (target === "deezer") found = await findDeezer(http, it);
    else if (target === "spotify") found = await findSpotify(http, it, opt);
    else if (target === "tidal") found = await findTidal(http, it, opt);
  } catch (e) {
    found = null;
  }
  if (found) { r.url = found; r.exact = true; }
  else r.url = searchLink(target, it, opt);
  return r;
}

async function enrich(http, it) {
  if (it.album || it.isrc || !it.title) return;
  try {
    const best = await bestDeezerTrack(http, it);
    if (best) {
      it.isrc = best.isrc || null;
      if (!it.durationSec) it.durationSec = best.duration || 0;
      if (!it.artist && best.artist) it.artist = best.artist.name || "";
    }
  } catch (e) { /* optional */ }
}

function searchLink(s, it, opt) {
  const q = (cleanTitle(it.title) + (it.artist ? " " + primaryArtist(it.artist) : "")).trim();
  const e = encodeURIComponent(q);
  const plus = e.replace(/%20/g, "+");
  switch (s) {
    case "spotify": return "https://open.spotify.com/search/" + e;
    case "apple": return `https://music.apple.com/${country(it, opt)}/search?term=${plus}`;
    case "ytmusic": return "https://music.youtube.com/search?q=" + plus;
    case "youtube": return "https://www.youtube.com/results?search_query=" + plus;
    case "deezer": return "https://www.deezer.com/search/" + e;
    case "tidal": return "https://listen.tidal.com/search?q=" + plus;
    case "amazon": return "https://music.amazon.com/search/" + e;
    case "soundcloud": return "https://soundcloud.com/search?q=" + plus;
    case "qobuz": return "https://www.qobuz.com/us-en/search?q=" + plus;
    default: return it.sourceUrl;
  }
}

function country(it, opt) {
  if (it.country) return it.country;
  if (opt && /^[a-z]{2}$/.test(opt.country || "")) return opt.country;
  return "us";
}

async function findApple(http, it, opt) {
  const cc = country(it, opt);
  const term = (cleanTitle(it.title) + " " + primaryArtist(it.artist)).trim();
  const j = await getJSON(http, `https://itunes.apple.com/search?term=${encodeURIComponent(term)}&country=${cc}&limit=15&entity=${it.album ? "album" : "song"}`);
  let best = null, bestScore = 0;
  for (const r of j.results || []) {
    const t = it.album ? r.collectionName : r.trackName;
    const dur = it.album ? 0 : Math.floor((r.trackTimeMillis || 0) / 1000);
    const s = score(it, t || "", r.artistName || "", dur);
    if (s > bestScore) { bestScore = s; best = r; }
  }
  if (!best || bestScore < THRESHOLD) return null;
  const link = best[it.album ? "collectionViewUrl" : "trackViewUrl"] || "";
  return link ? link.replace(/[?&]uo=\d+/, "") : null;
}

async function findDeezer(http, it) {
  if (it.album) {
    if (it.upc) {
      const a = await getJSON(http, "https://api.deezer.com/album/upc:" + it.upc);
      if (!a.error && a.link) return a.link;
    }
    const q = `artist:"${primaryArtist(it.artist)}" album:"${cleanTitle(it.title)}"`;
    const j = await getJSON(http, "https://api.deezer.com/search/album?q=" + encodeURIComponent(q));
    const best = pick(it, j.data, true);
    return best ? best.link : null;
  }
  if (it.isrc) {
    const t = await getJSON(http, "https://api.deezer.com/track/isrc:" + it.isrc);
    if (!t.error && t.link) return t.link;
  }
  const best = await bestDeezerTrack(http, it);
  return best ? best.link : null;
}

async function bestDeezerTrack(http, it) {
  let best = null;
  if (it.artist) {
    const strict = `artist:"${primaryArtist(it.artist)}" track:"${cleanTitle(it.title)}"`;
    best = pick(it, (await getJSON(http, "https://api.deezer.com/search?q=" + encodeURIComponent(strict))).data, false);
  }
  if (!best) {
    const loose = (cleanTitle(it.title) + " " + primaryArtist(it.artist)).trim();
    best = pick(it, (await getJSON(http, "https://api.deezer.com/search?q=" + encodeURIComponent(loose))).data, false);
  }
  if (best && !best.isrc) {
    try {
      const full = await getJSON(http, "https://api.deezer.com/track/" + best.id);
      if (!full.error) best = full;
    } catch (e) { /* keep the search result */ }
  }
  return best;
}

function pick(it, data, album) {
  let best = null, bestScore = 0;
  for (const d of (data || []).slice(0, 15)) {
    const s = score(it, d.title || "", (d.artist && d.artist.name) || "", album ? 0 : d.duration || 0);
    if (s > bestScore) { bestScore = s; best = d; }
  }
  return bestScore >= THRESHOLD ? best : null;
}

const tokenCache = {};

async function findSpotify(http, it, opt) {
  if (!opt.spotifyClientId || !opt.spotifyClientSecret) return null;
  const token = await spotifyToken(http, opt.spotifyClientId.trim(), opt.spotifyClientSecret.trim());
  const type = it.album ? "album" : "track";
  const queries = [];
  if (!it.album && it.isrc) queries.push("isrc:" + it.isrc);
  if (it.album && it.upc) queries.push("upc:" + it.upc);
  queries.push((it.album ? "album:" : "track:") + cleanTitle(it.title) + (it.artist ? " artist:" + primaryArtist(it.artist) : ""));
  for (const q of queries) {
    const r = await http.get(`https://api.spotify.com/v1/search?type=${type}&limit=10&q=${encodeURIComponent(q)}`,
      { Authorization: "Bearer " + token });
    if (r.status === 401) { delete tokenCache[opt.spotifyClientId.trim()]; throw new Error("Spotify rejected the key."); }
    if (r.status >= 400) continue;
    let items = [];
    try { items = (JSON.parse(r.body)[type + "s"] || {}).items || []; } catch (e) { continue; }
    let best = null, bestScore = 0;
    for (const x of items) {
      if (!x) continue;
      const an = (x.artists && x.artists[0] && x.artists[0].name) || "";
      let s = score(it, x.name || "", an, it.album ? 0 : Math.floor((x.duration_ms || 0) / 1000));
      if (q.startsWith("isrc:") || q.startsWith("upc:")) s += 0.3;
      if (s > bestScore) { bestScore = s; best = x; }
    }
    if (best && bestScore >= THRESHOLD && best.external_urls && best.external_urls.spotify) return best.external_urls.spotify;
  }
  return null;
}

async function spotifyToken(http, id, secret) {
  const c = tokenCache[id];
  if (c && c.exp > Date.now()) return c.token;
  const r = await http.post("https://accounts.spotify.com/api/token", "grant_type=client_credentials", {
    Authorization: "Basic " + http.base64(id + ":" + secret),
    "Content-Type": "application/x-www-form-urlencoded",
  });
  if (r.status !== 200) throw new Error("Spotify didn't accept the Client ID and secret.");
  const j = JSON.parse(r.body);
  tokenCache[id] = { token: j.access_token, exp: Date.now() + ((j.expires_in || 3600) - 60) * 1000 };
  return j.access_token;
}

// Exact TIDAL link with the user's own free TIDAL developer key: songs by ISRC, albums by barcode,
// else a title search that must match the title and the length (the answer has no artist).
const TIDAL_API = "https://openapi.tidal.com/v2/";

async function findTidal(http, it, opt) {
  if (!opt.tidalClientId || !opt.tidalClientSecret) return null;
  const id = opt.tidalClientId.trim();
  const token = await tidalToken(http, id, opt.tidalClientSecret.trim());
  const cc = (/^[a-z]{2}$/.test(opt.country || "") ? opt.country : "us").toUpperCase();
  const get = async (path) => {
    const r = await http.get(TIDAL_API + path, { Authorization: "Bearer " + token, Accept: "application/vnd.api+json" });
    if (r.status === 401) { delete tokenCache["tidal:" + id]; throw new Error("TIDAL rejected the key."); }
    if (r.status >= 400) return null;
    try { return JSON.parse(r.body); } catch (e) { return null; }
  };
  const firstId = (res) => {
    if (!res) return null;
    const d = Array.isArray(res.data) ? res.data[0] : res.data;
    return d && d.id ? String(d.id) : null;
  };
  if (!it.album && it.isrc) {
    const tid = firstId(await get(`tracks?countryCode=${cc}&filter%5Bisrc%5D=${encodeURIComponent(it.isrc)}`));
    if (tid) return "https://tidal.com/browse/track/" + tid;
  }
  if (it.album && it.upc) {
    const aid = firstId(await get(`albums?countryCode=${cc}&filter%5BbarcodeId%5D=${encodeURIComponent(it.upc)}`));
    if (aid) return "https://tidal.com/browse/album/" + aid;
  }
  // No code: search, then score title, artist and length like the other services.
  const type = it.album ? "albums" : "tracks";
  const q = (cleanTitle(it.title) + (it.artist ? " " + primaryArtist(it.artist) : "")).trim();
  const res = await get(`searchResults?countryCode=${cc}&filter%5Bquery%5D=${encodeURIComponent(q)}&include=${type},${type}.artists`);
  const inc = (res && res.included) || [];
  const names = {};
  for (const x of inc) if (x && x.type === "artists" && x.attributes) names[x.id] = x.attributes.name || "";
  let best = null, bestScore = 0;
  for (const x of inc) {
    if (!x || x.type !== type || !x.attributes) continue;
    const a = x.attributes;
    const first = (((x.relationships || {}).artists || {}).data || [])[0];
    const artist = (first && names[first.id]) || "";
    let title = a.title || "";
    if (a.version && !title.toLowerCase().includes(a.version.toLowerCase())) title += ` (${a.version})`;
    let sc;
    if (!artist) {
      const same = similarity(norm(cleanTitle(it.title)), norm(cleanTitle(title))) > 0.92;
      sc = !it.album && same && it.durationSec && Math.abs(isoSeconds(a.duration) - it.durationSec) <= 2 ? 1 : 0;
    } else {
      sc = score(it, title, artist, it.album ? 0 : isoSeconds(a.duration));
    }
    if (sc > bestScore) { bestScore = sc; best = x; }
  }
  return best && bestScore >= THRESHOLD ? `https://tidal.com/browse/${it.album ? "album" : "track"}/${best.id}` : null;
}

// "PT3M20S" -> 200
function isoSeconds(iso) {
  const m = /^PT(?:(\d+)H)?(?:(\d+)M)?(?:(\d+)(?:\.\d+)?S)?$/.exec(iso || "");
  return m ? (+(m[1] || 0)) * 3600 + (+(m[2] || 0)) * 60 + (+(m[3] || 0)) : 0;
}

async function tidalToken(http, id, secret) {
  const c = tokenCache["tidal:" + id];
  if (c && c.exp > Date.now()) return c.token;
  const r = await http.post("https://auth.tidal.com/v1/oauth2/token", "grant_type=client_credentials&client_id=" + encodeURIComponent(id), {
    Authorization: "Basic " + http.base64(id + ":" + secret),
    "Content-Type": "application/x-www-form-urlencoded",
  });
  if (r.status !== 200) throw new Error("TIDAL didn't accept the Client ID and secret.");
  const j = JSON.parse(r.body);
  if (!j.access_token) throw new Error("TIDAL didn't send a token.");
  tokenCache["tidal:" + id] = { token: j.access_token, exp: Date.now() + ((j.expires_in || 3600) - 60) * 1000 };
  return j.access_token;
}

// ----------------------------------------------------------------- matching

const THRESHOLD = 0.72;
const VERSION_WORDS = ["live", "remix", "acoustic", "instrumental", "karaoke", "cover", "sped up", "slowed", "demo"];

function score(it, title, artist, durationSec) {
  const t = Math.max(similarity(norm(cleanTitle(it.title)), norm(cleanTitle(title))), similarity(norm(it.title), norm(title)));
  const a = !it.artist ? 0.6 : Math.max(similarity(norm(it.artist), norm(artist)),
    similarity(norm(primaryArtist(it.artist)), norm(primaryArtist(artist))));
  let d;
  if (it.durationSec <= 0 || durationSec <= 0) d = 0.6;
  else {
    const diff = Math.abs(it.durationSec - durationSec);
    d = diff <= 3 ? 1 : diff <= 10 ? 0.6 : diff <= 30 ? 0.2 : 0;
  }
  let s = 0.55 * t + 0.35 * a + 0.1 * d;
  if (versionTag(it.title) !== versionTag(title)) s -= 0.15;
  return s;
}

function cleanTitle(t) {
  if (!t) return "";
  let s = t.replace(/\s*[(\[](feat\.?|ft\.?|featuring|with|prod\.?)\s[^)\]]*[)\]]/gi, "");
  s = s.replace(/\s*(?:[(\[][^)\]]*(remaster|remastered|deluxe|explicit|clean|bonus|anniversary|expanded|mono|stereo)[^)\]]*[)\]]|\s-\s[^-]*(remaster|remastered|mono|stereo)[^-]*$)/gi, "");
  s = s.replace(/\s+(feat\.?|ft\.?|featuring)\s.*$/i, "");
  return s.trim();
}

function primaryArtist(a) {
  if (!a) return "";
  const parts = a.split(/\s*(?:,|&|\bfeat\.?|\bft\.?|\bfeaturing\b|\bx\b|\bwith\b| and )\s*/i);
  return parts[0] && parts[0].trim() ? parts[0].trim() : a.trim();
}

function versionTag(title) {
  const n = " " + norm(title) + " ";
  let bits = 0;
  VERSION_WORDS.forEach((w, i) => { if (n.includes(" " + w + " ")) bits |= 1 << i; });
  return bits;
}

function norm(s) {
  if (!s) return "";
  return s.normalize("NFD").replace(/\p{M}+/gu, "").toLowerCase()
    .replace(/&/g, " and ").replace(/[’']/g, "")
    .replace(/[^\p{L}\p{N}]+/gu, " ").trim();
}

function similarity(a, b) {
  if (!a || !b) return 0;
  if (a === b) return 1;
  const x = new Set(a.split(" ")), y = new Set(b.split(" "));
  let common = 0;
  for (const w of x) if (y.has(w)) common++;
  let dice = (2 * common) / (x.size + y.size);
  if (x.size === 1 && y.size === 1 && (a.includes(b) || b.includes(a))) dice = Math.max(dice, 0.8);
  return dice;
}

function meta(html, key) {
  const k = key.replace(/[.*+?^${}()|[\]\\]/g, "\\$&");
  let m = html.match(new RegExp(`<meta[^>]+(?:property|name)=["']${k}["'][^>]*content=["']([^"']*)["']`, "i"));
  if (m) return unescapeHtml(m[1]).trim();
  m = html.match(new RegExp(`<meta[^>]+content=["']([^"']*)["'][^>]*(?:property|name)=["']${k}["']`, "i"));
  return m ? unescapeHtml(m[1]).trim() : "";
}

function tag(html, name) {
  const m = html.match(new RegExp(`<${name}[^>]*>([^<]*)</${name}>`, "i"));
  return m ? unescapeHtml(m[1]).trim() : "";
}

function unescapeHtml(s) {
  return s.replace(/&amp;/g, "&").replace(/&quot;/g, '"').replace(/&#39;|&#x27;|&apos;/g, "'")
    .replace(/&lt;/g, "<").replace(/&gt;/g, ">")
    .replace(/&#(x?)([0-9a-fA-F]+);/g, (_, x, n) => String.fromCodePoint(parseInt(n, x ? 16 : 10)));
}

function display(it) {
  if (!it.title) return it.sourceUrl;
  return it.artist ? `${it.title} – ${it.artist}` : it.title;
}

const engine = { candidates, spotifyToken, tidalToken, isoSeconds, LABEL, jsonString, findUrl, identify, read, convert, enrich, searchLink, score, cleanTitle, primaryArtist, norm, similarity, meta, unescapeHtml, display, SERVICES, THRESHOLD, NotMusic };
if (typeof module !== "undefined") module.exports = engine;

