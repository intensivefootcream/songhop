// Variables used by Scriptable.
// These must be at the very top of the file. Do not edit.
// icon-color: pink; icon-glyph: music; share-sheet-inputs: url, plain-text;
// SongHop for iPhone and iPad: runs in the free Scriptable app.
// Share a song or album link → pick your friend's music app → share the new link.
// https://github.com/intensivefootcream/songhop · MIT licence
//
// No account, no tracking, no SongHop server: the script asks the music
// services directly (iTunes Search, Deezer, YouTube, SoundCloud, Spotify pages).
// The converter below is the same as in the Android app (Music.java).

const VERSION = "1.1";

const SERVICES = [
  { id: "spotify", label: "Spotify" },
  { id: "apple", label: "Apple Music" },
  { id: "ytmusic", label: "YouTube Music" },
  { id: "youtube", label: "YouTube" },
  { id: "deezer", label: "Deezer" },
  { id: "tidal", label: "TIDAL" },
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
  soundcloud: /https?:\/\/(?:www\.|m\.)?soundcloud\.com\/([^/?#]+)\/(sets\/)?([^/?#]+)/i,
  amazon: /https?:\/\/music\.amazon\.[a-z.]+\/(albums|tracks)\/([A-Z0-9]+)(?:[^#]*[?&]trackAsin=([A-Z0-9]+))?/i,
};

function newItem(url) {
  return { source: null, sourceId: null, sourceUrl: url, album: false, title: "", artist: "", albumName: "", durationSec: 0, isrc: null, upc: null, country: null };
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

async function read(http, shared) {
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
    case "spotify": await readSpotify(http, it); break;
    case "deezer": await readDeezer(http, it); break;
    case "youtube": case "ytmusic": await readYouTube(http, it); break;
    case "soundcloud": await readSoundCloud(http, it); break;
    default: readGenericPage(it, await getText(http, it.sourceUrl));
  }
  if (!it.title) throw new Error(`Couldn't read the song name from ${LABEL[it.source]}.`);
  return it;
}

function findKnownLink(body) {
  const re = /https?:\\?\/\\?\/(?:open\.spotify\.com|music\.apple\.com|www\.deezer\.com|music\.youtube\.com|www\.youtube\.com|tidal\.com)[^"'\s<>]+/g;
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
  if (it.album) it.title = it.albumName;
  else { it.title = r.trackName || ""; it.durationSec = Math.floor((r.trackTimeMillis || 0) / 1000); }
}

async function readDeezer(http, it) {
  const j = await getJSON(http, `https://api.deezer.com/${it.album ? "album" : "track"}/${it.sourceId}`);
  if (j.error) throw new Error("Deezer didn't find this item.");
  it.title = j.title || "";
  it.artist = (j.artist && j.artist.name) || "";
  if (it.album) { it.albumName = it.title; it.upc = j.upc || null; }
  else {
    it.albumName = (j.album && j.album.title) || "";
    it.durationSec = j.duration || 0;
    it.isrc = j.isrc || null;
  }
}

// Spotify's normal page is an empty web-player shell for scripts, but its
// embed page (the one used for website players) carries the song details.
async function readSpotify(http, it) {
  const kind = it.album ? "album" : "track";
  const html = await getText(http, `https://open.spotify.com/embed/${kind}/${it.sourceId}`);
  let title = "", artist = "";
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
  if (!title) {
    const o = await getJSON(http, "https://open.spotify.com/oembed?url=" + encodeURIComponent(it.sourceUrl));
    title = o.title || "";
  }
  it.title = title;
  it.artist = artist;
  if (it.album) it.albumName = title;
  else {
    const d = html.match(/"duration":(\d+)/);
    if (d) it.durationSec = Math.floor(parseInt(d[1], 10) / 1000);
  }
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
  if (it.album) it.albumName = title;
}

function readGenericPage(it, html) {
  let title = meta(html, "og:title") || tag(html, "title");
  let artist = meta(html, "music:musician_description") || meta(html, "twitter:audio:artist_name");
  title = title.replace(/\s*(\||on) (TIDAL|Amazon Music|Spotify|Deezer).*$/, "").trim();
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

const engine = { jsonString, findUrl, identify, read, convert, enrich, searchLink, score, cleanTitle, primaryArtist, norm, similarity, meta, unescapeHtml, display, SERVICES, THRESHOLD, NotMusic };
if (typeof module !== "undefined") module.exports = engine;

// ---------------------------------------------------------- Scriptable app

const scriptableHttp = {
  async get(url, headers) {
    const req = new Request(url);
    req.headers = Object.assign({ "User-Agent": BROWSER_UA, "Accept-Language": "en" }, headers || {});
    req.timeoutInterval = 15;
    const body = await req.loadString();
    return { status: req.response.statusCode, url: req.response.url || url, body };
  },
  async post(url, body, headers) {
    const req = new Request(url);
    req.method = "POST";
    req.body = body;
    req.headers = Object.assign({ "User-Agent": BROWSER_UA }, headers || {});
    req.timeoutInterval = 15;
    const text = await req.loadString();
    return { status: req.response.statusCode, url, body: text };
  },
  base64(s) {
    return Data.fromString(s).toBase64String();
  },
};

const KEY = { target: "songhop.target", last: "songhop.last", spId: "songhop.spotify.id", spSecret: "songhop.spotify.secret" };
const kget = (k) => (Keychain.contains(k) ? Keychain.get(k) : "");
const kset = (k, v) => (v ? Keychain.set(k, v) : Keychain.contains(k) && Keychain.remove(k));

function options() {
  const loc = (Device.locale() || "").split(/[_-]/)[1] || "us";
  return { country: loc.toLowerCase(), spotifyClientId: kget(KEY.spId), spotifyClientSecret: kget(KEY.spSecret) };
}

async function pickTarget(source, title) {
  const last = kget(KEY.last);
  const list = SERVICES.filter((s) => s.id !== source);
  list.sort((a, b) => (a.id === last ? -1 : b.id === last ? 1 : 0));
  const a = new Alert();
  a.title = "Send as…";
  if (title) a.message = title;
  list.forEach((s) => a.addAction(s.label));
  a.addCancelAction("Cancel");
  const i = await a.presentSheet();
  if (i < 0) return null;
  kset(KEY.last, list[i].id);
  return list[i].id;
}

async function message(title, text, buttons) {
  const a = new Alert();
  a.title = title;
  a.message = text;
  (buttons || ["OK"]).forEach((b) => a.addAction(b));
  return a.presentAlert();
}

async function settings() {
  const a = new Alert();
  a.title = "SongHop " + VERSION;
  a.message = "How to use it:\n🎵 Tap Share on a song\n🔁 Run Script → SongHop → your friend's app\n💬 Send the new link\n\nNothing to copy or paste: start from the Share button in your music app.";
  a.addAction("Convert the link on the clipboard");
  a.addAction("Always send as… (" + (LABEL[kget(KEY.target)] || "ask every time") + ")");
  a.addAction("Optional: exact Spotify links");
  a.addCancelAction("Close");
  const i = await a.presentSheet();
  if (i === 0) return run(Pasteboard.pasteString() || "");
  if (i === 1) {
    const b = new Alert();
    b.title = "Always send as";
    b.addAction("Ask every time");
    SERVICES.forEach((s) => b.addAction(s.label));
    b.addCancelAction("Cancel");
    const j = await b.presentSheet();
    if (j === 0) kset(KEY.target, "");
    else if (j > 0) kset(KEY.target, SERVICES[j - 1].id);
    return;
  }
  if (i === 2) return spotifySetup();
}

const SPOTIFY_REDIRECT = "https://github.com/intensivefootcream/songhop";

// Optional: the user's own Spotify key, explained step by step.
async function spotifySetup() {
  for (;;) {
    const on = !!kget(KEY.spId);
    const a = new Alert();
    a.title = "Optional: exact Spotify links · " + (on ? "On ✅" : "Off");
    a.message = "Without a key: your friend gets a Spotify search for the song (one extra tap).\n" +
      "With a key: the exact song.\n\nNeeds Spotify Premium · about 5 minutes · only once.";
    a.addAction("1. Open the Spotify dashboard ↗");
    a.addAction("2. Copy the app details");
    a.addAction("3. Paste Client ID and secret");
    if (on) a.addDestructiveAction("Remove my key");
    a.addCancelAction("Close");
    const i = await a.presentSheet();
    if (i === 0) { Safari.open("https://developer.spotify.com/dashboard"); return; }
    if (i === 1) await spotifyDetails();
    else if (i === 2) await spotifyPaste();
    else if (i === 3 && on) { kset(KEY.spId, ""); kset(KEY.spSecret, ""); await message("Spotify key removed", ""); }
    else return;
  }
}

async function spotifyDetails() {
  const fields = [["App name", "SongHop"], ["App description", "Converts music links"], ["Redirect URI", SPOTIFY_REDIRECT]];
  for (;;) {
    const a = new Alert();
    a.title = "Tap Create app and fill in";
    a.message = fields.map(([k, v]) => `${k}: ${v}`).join("\n") +
      "\n\nAfter pasting the Redirect URI, tap Add. Tick Web API and the terms box, then Save." +
      "\n\nThen open Settings in your new app and copy the Client ID and the client secret.";
    fields.forEach(([k]) => a.addAction("Copy " + k.toLowerCase()));
    a.addCancelAction("Done");
    const i = await a.presentSheet();
    if (i < 0) return;
    Pasteboard.copyString(fields[i][1]);
  }
}

async function spotifyPaste() {
  const c = new Alert();
  c.title = "Paste Client ID and secret";
  c.message = "Stays in this device's keychain. Only sent to Spotify.";
  c.addTextField("Client ID", kget(KEY.spId));
  c.addSecureTextField("Client secret", kget(KEY.spSecret));
  c.addAction("Save and test");
  c.addCancelAction("Cancel");
  if ((await c.presentAlert()) < 0) return;
  const id = c.textFieldValue(0).trim(), secret = c.textFieldValue(1).trim();
  kset(KEY.spId, id);
  kset(KEY.spSecret, secret);
  if (!id && !secret) return message("Spotify key removed", "");
  try {
    await spotifyToken(scriptableHttp, id, secret);
    await message("Spotify key works ✅", "Spotify links will now be exact.");
  } catch (e) {
    await message("Saved, but it didn't work", e.message);
  }
}

async function run(shared) {
  const url = findUrl(shared);
  if (!url) return message("No music link found", "Share a song or album link, or copy one first.");
  const quick = identify(url);
  const reading = read(scriptableHttp, shared); // starts while the list is open
  reading.catch(() => {});
  let target = kget(KEY.target);
  if (!LABEL[target]) target = await pickTarget(quick && quick.source, null);
  if (!target) return;
  try {
    const it = await reading;
    if (target === "deezer" || (target === "spotify" && kget(KEY.spId))) await enrich(scriptableHttp, it);
    const r = await convert(scriptableHttp, it, target, options());
    if (!r.exact) {
      await message("Search link", `No exact match on ${LABEL[target]}, so this link opens a search for "${display(it)}".`, ["Share it"]);
    }
    await ShareSheet.present([r.url]);
  } catch (e) {
    const isNet = /network|offline|timed out|could not connect/i.test(String(e));
    const text = isNet ? "Couldn't reach the music service. Check the internet connection and try again." : e.message;
    if (quick && quick.sourceId && !(e instanceof NotMusic)) {
      const i = await message("Couldn't convert this link", text, ["Share a song.link page", "Close"]);
      if (i === 0) await ShareSheet.present([`https://${quick.album ? "album" : "song"}.link/${quick.sourceUrl}`]);
    } else {
      await message("Couldn't convert this link", text);
    }
  }
}

if (typeof Script !== "undefined") (async () => {
  const input = [].concat(args.urls || [], args.plainTexts || [], args.shortcutParameter ? [String(args.shortcutParameter)] : []).join(" ");
  if (findUrl(input)) await run(input);
  else if (config.runsInApp) await settings();
  else await message("No music link found", "Share a song or album link from a music app.");
  Script.complete();
})();
