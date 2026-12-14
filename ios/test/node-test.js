// Runs the iPhone converter (ios/SongHop.js) in Node with fetch, against the
// real services, using the same cases as the Android live tests.
// Usage: node ios/test/node-test.js            (offline checks only)
//        SONGHOP_LIVE=1 node ios/test/node-test.js
const assert = require("assert");
const path = require("path");
const S = require(path.join(__dirname, "..", "SongHop.js"));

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
const opt = { country: "us", spotifyClientId: process.env.SPOTIFY_CLIENT_ID, spotifyClientSecret: process.env.SPOTIFY_CLIENT_SECRET };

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
  console.log("live checks passed");
}

async function offlineSpotify() {
  const html = String.raw`<title>Never Gonna Give You Up - Rick Astley | Spotify</title>{"name":"Never Gonna \"Give\" You Up","uri":"spotify:track:4PTG3Z6ehGkBFwjybzWkR8","artists":[{"name":"Rick Astley","uri":"x"}],"duration":213573}`;
  const fake = { get: async (u) => ({ status: 200, url: u, body: html }) };
  const it = await S.read(fake, "https://open.spotify.com/track/4PTG3Z6ehGkBFwjybzWkR8");
  assert.deepStrictEqual([it.title, it.artist, it.durationSec], ['Never Gonna "Give" You Up', "Rick Astley", 213]);
  console.log("offline Spotify page check passed");
}

(async () => {
  offline();
  await offlineSpotify();
  if (process.env.SONGHOP_LIVE === "1") await live();
})().catch((e) => { console.error(e); process.exit(1); });
