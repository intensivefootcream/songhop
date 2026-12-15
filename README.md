<p align="center">
  <img src="docs/images/banner.png" alt="SongHop: share a song from your music app, get the link for your friend's app" width="100%">
</p>

<p align="center">
  <a href="../../releases/latest"><img alt="Download APK" src="https://img.shields.io/badge/Download-APK-FF5A7A?style=for-the-badge&logo=android&logoColor=white"></a>
  &nbsp;
  <a href="#android"><img alt="Android 10+" src="https://img.shields.io/badge/Android-10%2B-2B2350?style=for-the-badge"></a>
  &nbsp;
  <a href="#iphone-and-ipad"><img alt="iPhone and iPad: Shortcuts + web" src="https://img.shields.io/badge/iPhone-Shortcut%20%2B%20web-2B2350?style=for-the-badge&logo=apple&logoColor=white"></a>
  &nbsp;
  <a href="../../releases/latest"><img alt="Size about 70 KB" src="https://img.shields.io/badge/Size-~70%20KB-2B2350?style=for-the-badge"></a>
  &nbsp;
  <a href="#permissions"><img alt="SongHop server: none" src="https://img.shields.io/badge/SongHop%20server-none-2E9E5B?style=for-the-badge"></a>
</p>

<p align="center"><b>Share a song from your music app, pick your friend's app, and send them a link that opens right there. No account, no server, nothing to pay.</b></p>

---

## The problem

You want to send a friend a song. You use Apple Music, they use Spotify (or the other way round). Your link opens in an app they don't have, or on a web page that asks them to sign in.

- **Friends rarely share a service.** About 920 million people pay for music streaming, split across Spotify, Apple Music, Amazon, YouTube Music, Tencent and others ([MIDiA Research](https://www.midiaresearch.com/blog/music-subscriber-market-shares-q4-2025-the-chess-board-is-set)).
- **The popular fix broke in 2026.** Most "convert this link" Shortcuts and bots used the free song.link (Odesli) API. Linktree retired it, and it now answers `PUBLIC_API_ACCESS_DEPRECATED` ([SongPort](https://songport.link/blog/song-link-api-shutdown), [bug report](https://github.com/eeegoloauq/music-bot/issues/7)).
- **Converter apps usually need their own server or an account,** which means your listening goes through someone else's system, and the app stops when that server does.

## The fix

**SongHop does the lookup on your own phone.** It reads the song's name, artist and length from the link, asks your friend's service for the same recording, and opens the share menu again with the new link.

```mermaid
flowchart LR
    A["🎵 Your music app<br/>Share → SongHop"] --> B["📱 SongHop on your phone<br/><sub>reads title, artist, length</sub>"]
    B -->|"asks directly, over HTTPS"| C[("Apple Music · Deezer<br/>Spotify · YouTube…")]
    C --> B
    B --> D(["Share menu again<br/>with your friend's link"])
```

Matching uses the title, the main artist, the song length and, where Deezer knows it, the **ISRC** (the recording's ID that every service shares). Live versions, remixes and covers are kept apart from the original.

## What makes it different

| | Typical converter | SongHop |
|---|---|---|
| Account needed | Often | **Never** |
| Your links go through | The app maker's server | **Only the music services themselves** |
| Keeps working if the maker disappears | No, the server goes too | **Yes, there's no server** |
| Cost | Often a subscription | **Free, MIT licence** |
| Size | Several MB | **~75 KB APK; on iPhone a 1-action Shortcut** |
| Permissions | Varies | **Internet only** |

## Get it

| Platform | How | Link | Status |
|---|---|---|---|
| **Android 10+** (phones, tablets, Samsung DeX) | Install the APK | [Latest release](../../releases/latest) | ✅ Working build, live-tested in CI |
| **iPhone / iPad** | A 1-action Shortcut that opens the SongHop page | [➕ Add Shortcut](https://www.icloud.com/shortcuts/e335468914354fa9945622f60c9eb502) | ✅ Page tested in a browser at phone and tablet sizes · 🟡 Shortcut made on a real iPhone; full flow not yet confirmed |
| **Any browser** (computer, any phone) | Open the page and paste a link | [https://intensivefootcream.github.io/songhop/](https://intensivefootcream.github.io/songhop/) | ✅ Same page |

## Previews

| Android: pick your friend's app | Android: your friends' apps | Android: make TIDAL or Spotify exact | iPhone/web: pick an app | iPhone/web: share it |
|---|---|---|---|---|
| <img src="docs/images/preview-android-picker.png" width="170"> | <img src="docs/images/preview-android-home.png" width="170"> | <img src="docs/images/preview-android-exact.png" width="170"> | <img src="docs/images/preview-web-choose.png" width="170"> | <img src="docs/images/preview-web-done.png" width="170"> |
| Shared from Spotify, so Spotify is left out. ✅ exact · 🔍 search. | Tick the apps you want, see what your friend gets. | Tap **Make exact ›**: 4 steps with Copy and Paste buttons. | Real screenshot of the page. | ✅ exact or 🔍 search, then Share. |

<sub>Android images are previews drawn from the app's real text and layout. The web images are real screenshots (test data).</sub>

## Which links are exact

| Friend's app | What they get |
|---|---|
| **Apple Music** | The exact song or album |
| **Deezer** | The exact song or album (by ISRC when known) |
| **Spotify** | The exact song **if you add your own Spotify key** (see below). Otherwise a link that opens Spotify's search for the song. |
| **TIDAL** | The exact song **if you add your own free TIDAL key** (see below). Otherwise a TIDAL search. |
| **YouTube Music, YouTube, Qobuz, Amazon Music, SoundCloud** | A link that opens that app's search for the song |
| **Any app (song.link page)** | A web page with a button for every service |

Why not exact everywhere? Those services only hand out song links through developer APIs that need a key, and Qobuz gives API keys only to approved partners. SongHop has no key of its own, on purpose: a shared key would mean a SongHop account with Spotify or Google that could be rate-limited or switched off for everyone.

## Install

### Android

1. On your phone or tablet, open the [latest release](../../releases/latest) and tap **SongHop.apk**.
2. When asked, allow your browser to **install unknown apps**, then tap **Install**.
3. If Play Protect warns about an unknown developer, tap **More details → Install anyway**.
4. Open SongHop once to see how it works. That's all the setup.

### iPhone and iPad

**One tap:** on your iPhone, open **[➕ Add the SongHop Shortcut](https://www.icloud.com/shortcuts/e335468914354fa9945622f60c9eb502)** → **Add Shortcut**.
Then share a song from Apple Music or Spotify → **SongHop** → tap your friend's app → **Share**.

<details><summary>Or make it yourself (1 minute)</summary>

<img src="docs/images/iphone-setup.png" alt="iPhone setup in 3 steps" width="100%">

1. Open **Shortcuts** → **＋** → name it **SongHop**.
2. Add the action **Open URLs**. Paste this link, then tap **Shortcut Input** right after it:
   ```
   https://intensivefootcream.github.io/songhop/#
   ```
3. Tap **ⓘ** → turn on **Show in Share Sheet** → **Done**.

Now share a song from Apple Music or Spotify → **SongHop**. The SongHop page opens: tap your friend's app, then **Share**.

<sub>The picture is an illustration of the Shortcuts app, not a screenshot.</sub>

</details>

## Permissions

| Permission | Why | Required |
|---|---|---|
| Internet (Android) | To look the song up at the music services | Yes |
| Internet (iPhone page) | Same, from Safari | Yes |

**Privacy:** no account, no analytics, no ads, no SongHop server. Only the song link and its title and artist are sent, over HTTPS, and only to: Apple's iTunes Search, Deezer's public API, YouTube and SoundCloud's oEmbed, Spotify's embed page, and the Qobuz web page of a shared Qobuz link. Your optional Spotify and TIDAL keys stay on your device (Android app storage, or the browser's storage for the page) and are only sent to Spotify and TIDAL. On iPhone the page can only get a Spotify song's title, so it shows a few matches with cover art and you tap the right one (or add a Spotify key to skip that).

## Usage

- **Share → SongHop → pick an app.** The share menu opens again with the new link. You never need to copy or paste the link yourself.
- **One tap (Android):** set **Send as** to the app your friends use most. The list is skipped from then on. On iPhone, the app you used last is at the top.
- **Paste a link** only if a music app has no Share button: on Android open *Paste a link instead*, on iPhone open the [SongHop page](https://intensivefootcream.github.io/songhop/) and tap **Paste**.
- **Shorter list:** in **Your friends' apps**, untick the apps nobody you know uses. ✅/🔍 next to each app shows what your friend gets.
- **Songs and albums** work. Playlists, artists and podcasts can't be converted between services.

### Optional: exact Spotify links

| | Your friend gets |
|---|---|
| **Without a key** (default) | A Spotify search for the song. One extra tap. |
| **With your own key** | The exact song. |

Needs **Spotify Premium** · about 5 minutes · only once ([why](https://developer.spotify.com/documentation/web-api/tutorials/february-2026-migration-guide)). The app walks you through it with copy buttons: in **Your friends' apps**, tap **Make exact ›** next to Spotify (Android app or SongHop page).

1. Open the [Spotify developer dashboard](https://developer.spotify.com/dashboard) and log in.
2. Tap **Create app** and fill in:

   | Field | Paste this |
   |---|---|
   | App name | `SongHop` |
   | App description | `Converts music links` |
   | Redirect URI (then tap **Add**) | `https://github.com/intensivefootcream/songhop` |
   | Which API/SDKs? | ☑ **Web API** |

   Tick the terms box and tap **Save**. SongHop never uses the redirect URI, but Spotify requires one, and it must start with `https://`.
3. In your new app, open **Settings**. Copy the **Client ID**, then tap **View client secret** and copy it too.
4. Paste both into SongHop and tap **Save and test**.

### Optional: exact TIDAL links

| | Your friend gets |
|---|---|
| **Without a key** (default) | A TIDAL search for the song. One extra tap. |
| **With your own key** | The exact song. |

**Free** · needs a TIDAL login · about 3 minutes · only once. In **Your friends' apps**, tap **Make exact ›** next to TIDAL (Android app or SongHop page).

1. Open the [TIDAL developer dashboard](https://developer.tidal.com/dashboard) and log in with your TIDAL account.
2. Create an app and name it `SongHop`. Only if it asks for a redirect URI: `https://github.com/intensivefootcream/songhop`
3. Copy the **Client ID** and **Client Secret** it shows.
4. Paste both into SongHop and tap **Save and test**.

## Troubleshooting

<details><summary><b>SongHop isn't in the share menu (Android)</b></summary>

Open the share menu, scroll to the end of the app row and tap **More** or **Edit**, then pin SongHop. Some music apps first show their own share screen: choose **More** or **Copy link → paste in SongHop** there.
</details>

<details><summary><b>SongHop isn't in the share sheet (iPhone)</b></summary>

In the Shortcut, tap **ⓘ** and check **Show in Share Sheet** is on. In the share sheet, scroll the actions to the bottom, tap **Edit Actions** and add **SongHop** to Favorites so it's near the top.
</details>

<details><summary><b>The page says it couldn't read the link (iPhone)</b></summary>

Short links (like `spotify.link/…`) and TIDAL, Amazon or Qobuz track links can't be read inside a browser. Type the song name in the box that appears, or open the song in its app and share again.
</details>

<details><summary><b>I got a search link, not the exact song</b></summary>

That's expected for Spotify and TIDAL without a key and for YouTube Music, YouTube, Qobuz, Amazon Music and SoundCloud. For Apple Music and Deezer it means no result was close enough (title, artist and length) to be sure, so SongHop chose a search over a wrong song.
</details>

<details><summary><b>"Couldn't reach the music service"</b></summary>

Check the internet connection. If one service is down, pick **Any app (song.link page)**, which works from the original link alone.
</details>

<details><summary><b>Deezer links come out as searches</b></summary>

Deezer's public API sometimes refuses requests from cloud servers and VPNs ("Access Denied"). On a normal home or mobile connection it works. Turn off a VPN and try again.
</details>

<details><summary><b>Apple Music opens the wrong country's store</b></summary>

SongHop searches the store of your phone's region. A song that isn't sold in that country gets a search link instead.
</details>

## Build from source

### Android

Java, Android framework APIs only (no AndroidX, Kotlin or libraries). Gradle 8.14.3, Android Gradle Plugin 8.7.3, compileSdk/targetSdk 35, minSdk 29.

```bash
gradle :app:testReleaseUnitTest --tests 'app.songhop.MusicTest'   # offline tests
SONGHOP_LIVE=1 gradle :app:testReleaseUnitTest --tests 'app.songhop.LiveTest'  # real services
gradle :app:assembleRelease
```

Releasing: bump `versionCode`/`versionName`, add `release-notes/vX.Y.md`, then run [`release.yml`](.github/workflows/release.yml) with the version. It builds, signs, checks the signing certificate and publishes the release.

Signing: put your keystore at `app/keystore/songhop.jks` and set `SONGHOP_KEYSTORE_PASSWORD`. Without them the build uses the debug key. Keys are never committed.

### Web page (iPhone, iPad, any browser)

No build step: `web/` is published to GitHub Pages by [`.github/workflows/pages.yml`](.github/workflows/pages.yml). Test the converter in Node 22:

```bash
node web/test/node-test.js                 # offline checks
SONGHOP_LIVE=1 node web/test/node-test.js  # real services
```

### How the code is organised

| File | What it does |
|---|---|
| [`app/src/main/java/app/songhop/Music.java`](app/src/main/java/app/songhop/Music.java) | The converter: recognise links, read song details, find the match, build search links |
| [`app/src/main/java/app/songhop/Http.java`](app/src/main/java/app/songhop/Http.java) | Small HTTPS helper that follows short links |
| [`app/src/main/java/app/songhop/ShareActivity.java`](app/src/main/java/app/songhop/ShareActivity.java) | The share flow: pick an app, convert, share again |
| [`app/src/main/java/app/songhop/MainActivity.java`](app/src/main/java/app/songhop/MainActivity.java) | Home screen and settings, built in code |
| [`app/src/main/java/app/songhop/Prefs.java`](app/src/main/java/app/songhop/Prefs.java) | Settings stored on the device |
| [`web/index.html`](web/index.html) · [`web/core.js`](web/core.js) | The page for iPhone, iPad and browsers: the same converter in JavaScript, plus the screens |
| [`app/src/test/…`](app/src/test/java/app/songhop) · [`web/test/node-test.js`](web/test/node-test.js) | Offline tests and live tests against the real services |
| [`.github/workflows/build.yml`](.github/workflows/build.yml) | Builds the APK and runs every test on each push |

## Compatibility

| | Status |
|---|---|
| Android 10 to 15 | Builds and installs on API 29+; share flow built for phones, tablets and DeX windows |
| Samsung Galaxy Tab S11 Ultra | Main test device; **not yet tried on it at release time** |
| iPhone / iPad | Page tested in headless Chrome at phone and tablet sizes with test data; converter tested in Node against live services; **not yet tried in Safari on a real iPhone** |
| Converter, live | Checked on every push in GitHub Actions: Spotify, Apple Music, YouTube, YouTube Music, Deezer, TIDAL and Qobuz links, and exact TIDAL links |

Music services change their pages and APIs. If a service stops working, the CI live tests show it, and the other services keep working.

## Licence

[MIT](LICENSE) © intensivefootcream

<p align="center"><img src="docs/images/logo-128.png" width="64" alt="SongHop logo"></p>
