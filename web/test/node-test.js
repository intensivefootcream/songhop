// Runs the web converter (web/core.js) in Node with fetch, against the
// real services, using the same cases as the Android live tests.
// Usage: node web/test/node-test.js            (offline checks only)
//        SONGHOP_LIVE=1 node web/test/node-test.js
const assert = require("assert");
const path = require("path");
const S = require(path.join(__dirname, "..", "core.js"));

const UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Safari/537.36";
const http = {
  async get(url, headers) {
    const r = await fetch(url, { headers: Object.assign({ "User-Agent": UA, "Accept-Language": "en" }, headers || {}) });
    return { status: r.status, url: r.url, body: await r.text() };
  },
  async post(url, body, headers) {
    const r = await fetch(url, { method: "POST", body, headers: Object.assign({ "User-Agent": UA }, headers || {}) });
    return { status: r.status, url: r.url, body: await r.text() };
  },
  base64: (s) => Buffer.from(s).toString("base64"),
};
const opt = { country: "us", spotifyClientId: process.env.SPOTIFY_CLIENT_ID, spotifyClientSecret: process.env.SPOTIFY_CLIENT_SECRET,
  tidalClientId: process.env.TIDAL_CLIENT_ID, tidalClientSecret: process.env.TIDAL_CLIENT_SECRET };

function offline() {
  assert.strictEqual(S.findUrl("hey https://open.spotify.com/track/4PTG3Z6ehGkBFwjybzWkR8?si=abc."), "https://open.spotify.com/track/4PTG3Z6ehGkBFwjybzWkR8?si=abc");
  const a = S.identify("https://music.apple.com/gb/album/x/1558533900?i=1558534271");
  assert.strictEqual(a.source, "apple"); assert.strictEqual(a.sourceId, "1558534271"); assert.strictEqual(a.country, "gb");
  assert.strictEqual(S.identify("https://youtu.be/dQw4w9WgXcQ").source, "youtube");
  assert.strictEqual(S.identify("https://spotify.link/abc"), null);
  assert.strictEqual(S.cleanTitle("Here Comes the Sun - Remastered 2009"), "Here Comes the Sun");
  assert.strictEqual(S.primaryArtist("Simon & Garfunkel"), "Simon");
  const it = { title: "Here Comes the Sun - Remastered 2009", artist: "The Beatles", durationSec: 185 };
  assert.ok(S.score(it, "Here Comes The Sun (Remastered 2009)", "The Beatles", 186) > S.THRESHOLD);
  assert.ok(S.score(it, "Yesterday", "The Beatles", 125) < S.THRESHOLD);
  assert.strictEqual(S.searchLink("spotify", { title: "Never Gonna Give You Up", artist: "Rick Astley" }),
    "https://open.spotify.com/search/Never%20Gonna%20Give%20You%20Up%20Rick%20Astley");
  const q = S.identify("https://www.qobuz.com/us-en/album/after-hours-the-weeknd/plh8ylzjzsyob");
  assert.deepStrictEqual([q.source, q.album, q.sourceId], ["qobuz", true, "plh8ylzjzsyob"]);
  assert.strictEqual(S.identify("https://open.qobuz.com/track/58411946").sourceId, "58411946");
  assert.strictEqual(S.searchLink("qobuz", { title: "Never Gonna Give You Up", artist: "Rick Astley" }),
    "https://www.qobuz.com/us-en/search?q=Never+Gonna+Give+You+Up+Rick+Astley");
  assert.strictEqual(S.isoSeconds("PT3M20S"), 200);
  assert.strictEqual(S.isoSeconds("PT1H2M5S"), 3725);
  assert.strictEqual(S.isoSeconds("nope"), 0);
  console.log("offline checks passed");
}

async function show(url, targets) {
  const it = await S.read(http, url);
  console.log(`READ  ${url}\n   -> ${S.display(it)} | album=${it.album} | ${it.durationSec}s`);
  const out = {};
  for (const t of targets) {
    if (t === "deezer" || t === "spotify") await S.enrich(http, it);
    const r = await S.convert(http, it, t, opt);
    console.log(`   => ${t} ${r.exact ? "[exact]" : "[search]"} ${r.url}`);
    out[t] = r;
  }
  return { it, out };
}

async function deezerUp() {
  try { return (await http.get("https://api.deezer.com/track/3135556")).body.startsWith("{"); } catch (e) { return false; }
}

async function live() {
  const dz = await deezerUp();
  if (!dz) console.log("NOTE  Deezer API refuses this server; Deezer checks skipped");
  let { it, out } = await show("https://open.spotify.com/track/4PTG3Z6ehGkBFwjybzWkR8?si=x", ["apple", "deezer", "ytmusic"]);
  assert.ok(/never gonna give you up/i.test(it.title));
  assert.ok(out.apple.exact && (out.deezer.exact || !dz));
  const apple = (await S.convert(http, { title: "Bohemian Rhapsody", artist: "Queen", durationSec: 0 }, "apple", opt)).url;
  ({ it, out } = await show(apple, ["spotify", "deezer"]));
  assert.strictEqual(it.artist, "Queen");
  assert.ok(out.deezer.exact || !dz);
  ({ it, out } = await show("https://www.youtube.com/watch?v=dQw4w9WgXcQ", ["apple", "deezer"]));
  assert.ok(out.apple.exact);
  await show("https://open.spotify.com/album/6N9PS4QXF1D0OWPk0Sxtb4", ["apple", "deezer"]);
  // Qobuz has no public API: check its search link opens a real page and the album page gives a name.
  const qs = await http.get(S.searchLink("qobuz", { title: "Blinding Lights", artist: "The Weeknd" }));
  console.log(`QOBUZ search -> ${qs.status} ${qs.url}`);
  if (qs.status === 403) console.log("NOTE  Qobuz refuses this server (bot check); search page not checked");
  else assert.ok(qs.status === 200, "Qobuz search link should open");
  const qa = await S.read(http, "https://www.qobuz.com/us-en/album/after-hours-the-weeknd/plh8ylzjzsyob");
  console.log(`QOBUZ album -> ${S.display(qa)}`);
  assert.ok(/after hours/i.test(qa.title) && /weeknd/i.test(qa.artist), "artist found from page or link");
  if (opt.tidalClientId) await tidalLive();
  else console.log("NOTE  no TIDAL key in secrets; TIDAL exact checks skipped");
  console.log("live checks passed");
}

async function tidalLive() {
  // Can a browser page use TIDAL's API? Print the CORS answers for the README.
  for (const [u, m] of [["https://auth.tidal.com/v1/oauth2/token", "POST"], ["https://openapi.tidal.com/v2/tracks?countryCode=US", "GET"]]) {
    try {
      const r = await fetch(u, { method: "OPTIONS", headers: { Origin: "https://intensivefootcream.github.io",
        "Access-Control-Request-Method": m, "Access-Control-Request-Headers": "authorization,content-type,accept" } });
      console.log(`CORS  ${u} -> ${r.status} allow-origin=${r.headers.get("access-control-allow-origin")} allow-headers=${r.headers.get("access-control-allow-headers")}`);
    } catch (e) { console.log(`CORS  ${u} -> ${e.message}`); }
  }
  await S.tidalToken(http, opt.tidalClientId, opt.tidalClientSecret);
  // By ISRC (Never Gonna Give You Up), by barcode, and by title search.
  let r = await S.convert(http, { title: "Never Gonna Give You Up", artist: "Rick Astley", durationSec: 213, isrc: "GBARL9300135" }, "tidal", opt);
  console.log(`TIDAL isrc   -> ${r.exact ? "[exact]" : "[search]"} ${r.url}`);
  assert.ok(r.exact && /tidal\.com\/browse\/track\/\d+/.test(r.url));
  const tok = await S.tidalToken(http, opt.tidalClientId, opt.tidalClientSecret);
  for (const u of ["searchResults/Bohemian?countryCode=US&include=tracks",
                   "searchResults/Bohemian+Rhapsody?countryCode=US&include=tracks",
                   "searchResults/bohemian%2520rhapsody?countryCode=US&include=tracks",
                   "searchResults/Bohemian/relationships/tracks?countryCode=US&include=tracks",
                   "searchResults?countryCode=US&filter%5Bquery%5D=Bohemian%20Rhapsody&include=tracks"]) {
    const raw = await http.get("https://openapi.tidal.com/v2/" + u, { Authorization: "Bearer " + tok, Accept: "application/vnd.api+json" });
    console.log(`TIDAL raw ${u} -> ${raw.status} ${raw.body.slice(0, 900)}`);
  }
  r = await S.convert(http, { title: "Bohemian Rhapsody", artist: "Queen", durationSec: 355 }, "tidal", opt);
  console.log(`TIDAL search -> ${r.exact ? "[exact]" : "[search]"} ${r.url}`);
  const { it, out } = await show("https://open.spotify.com/album/6N9PS4QXF1D0OWPk0Sxtb4", ["tidal"]);
  console.log(`TIDAL album upc=${it.upc} -> ${out.tidal.url}`);
}

async function offlineSpotify() {
  const html = String.raw`<title>Never Gonna Give You Up - Rick Astley | Spotify</title>{"name":"Never Gonna \"Give\" You Up","uri":"spotify:track:4PTG3Z6ehGkBFwjybzWkR8","artists":[{"name":"Rick Astley","uri":"x"}],"duration":213573}`;
  const fake = { get: async (u) => ({ status: 200, url: u, body: html }) };
  const it = await S.read(fake, "https://open.spotify.com/track/4PTG3Z6ehGkBFwjybzWkR8");
  assert.deepStrictEqual([it.title, it.artist, it.durationSec], ['Never Gonna "Give" You Up', "Rick Astley", 213]);
  console.log("offline Spotify page check passed");
  const qhtml = `<title>After Hours (Deluxe), The Weeknd - Qobuz (United States)</title><meta property="og:title" content="After Hours (Deluxe), The Weeknd - Qobuz (United States)"><meta property="og:description" content="Listen to unlimited streaming or download After Hours (Deluxe) by The Weeknd. Subscriptions from $10.83/month.">`;
  const qfake = { get: async (u) => ({ status: 200, url: u, body: qhtml }) };
  const q = await S.read(qfake, "https://www.qobuz.com/us-en/album/after-hours-the-weeknd/plh8ylzjzsyob");
  assert.deepStrictEqual([q.title, q.artist], ["After Hours (Deluxe)", "The Weeknd"]);
  const blocked = { get: async () => { throw new TypeError("Failed to fetch"); } };
  const q2 = await S.read(blocked, "https://www.qobuz.com/us-en/album/after-hours-the-weeknd/plh8ylzjzsyob");
  assert.strictEqual(q2.title, "after hours the weeknd");
  console.log("offline Qobuz page check passed");
}

(async () => {
  offline();
  await offlineSpotify();
  if (process.env.SONGHOP_LIVE === "1") await live();
})().catch((e) => { console.error(e); process.exit(1); });
