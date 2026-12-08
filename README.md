# Vynl

**Turn any Spotify track or album into the full-quality cover and ready-to-post vinyl, card and story images.**

Vynl is a small native Android app. Copy a Spotify link, open the app, and it builds the artwork for you. No account, no login, no ads.

---

## What it does

- **Full-size cover** of any Spotify track or album, saved as a PNG.
- **Share-ready designs** built from that cover:
  - **Sleeve**: the cover with a vinyl record sliding out of it
  - **Disc**: the record on its own
  - **Card**: a wide player-style card with title and artist
  - **Story cover**: just the cover, sized for a 9:16 story
  - **Full story**: cover, vinyl, title, artist and lyrics in one story image
  - **Story disc**: the record in a story layout
- **Lyrics on the image** (optional): pick the lines you want and they are placed into the design.
- **Customisation**: text, background colours, rotation of the vinyl and a generated equalizer.
- **Download or share** the exact PNG you see in the preview.

## How to use it

1. In Spotify, tap **Share → Copy link** on a song or album.
2. Open Vynl. If a Spotify link is in your clipboard, it is loaded automatically. You can also paste one by hand.
3. Choose a style in the **Style** tab, edit things in **Text**, **Lyrics** and **More**.
4. Tap the preview to see it almost full-screen.
5. Tap **Download PNG** or **Share**.

## Install

1. Open the [Releases](../../releases) page.
2. Download `vynl.apk` from the newest release.
3. Open the file on your phone and allow installing from this source if Android asks.

Requires Android 10 (API 29) or newer. Updates install over the old version, because every build is signed with the same key.

## How it works

```
Spotify link ──► metadata ──► cover ──► Canvas render ──► PNG
                    │                        ▲
                    └──► lyrics (optional) ──┘
```

1. **Link parsing.** The app accepts `open.spotify.com` track and album links, including the `intl-xx` variants.
2. **Metadata and cover.** Title and cover come from Spotify's public oEmbed endpoint. Artist names come from the public embed page, with Odesli as a fallback. The cover is requested at the largest available size.
3. **Lyrics.** Looked up in open lyrics databases (LRCLIB, lyrics.ovh, NetEase). A result is accepted only if title and artist both match, so you never get the wrong song. If nothing matches the app says *Lyrics not found*. Spotify's own lyrics are not available to third-party apps.
4. **Rendering.** All designs are drawn with Android's `Canvas`. Shapes use clipping paths, so the disc is a true circle and the card has real rounded corners. Story layouts are sized from the free height so the cover and vinyl use as much space as possible.
5. **Export.** PNGs are written through `FileProvider`, so the same file can be saved or handed to any share target.

Everything runs on the phone. The only network calls are the ones listed above.

## Tech

| | |
|---|---|
| Language | Kotlin |
| UI | Views built in code, no XML layouts |
| Min / target SDK | 29 / 34 |
| Dependencies | `androidx.core` only |
| Build | Gradle 8.7, AGP 8.5.2, JDK 17 |

### Code layout

| File | Purpose |
|---|---|
| `MainActivity.kt` | Screen, tabs, preview, clipboard auto-load, export and share |
| `Render.kt` | Drawing of every style (sleeve, disc, card, story variants) |
| `Net.kt` | Spotify metadata, cover download and lyrics lookup |
| `Store.kt` | Saving and loading user settings |
| `AndroidManifest.xml`, `themes.xml`, `colors.xml`, `file_paths.xml`, icons | Android resources |

## Builds

Builds run on **GitHub Actions** (`.github/workflows/build.yml`). On every push to `main` the workflow:

1. places the files into a generated Android project,
2. builds `assembleRelease`,
3. signs the APK with a key that is created once and cached between runs,
4. publishes a release named `v<run number>` with `vynl.apk` attached.

The newest release is always the latest build.

## Notes

- Cover art and lyrics belong to their respective owners. Use exports for personal and social-media use.
- Vynl is not affiliated with Spotify.
