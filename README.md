# zvu

A small Yandex Music client for the terminal, written in Rust. Plays audio natively with `rodio` + `symphonia` (no external player needed) and uses `cava` for the spectrum visualizer.

There's also a lightweight Android app in [`android/`](android/) built with Kotlin, Compose, and Media3. It's around 3 MB installed and skips all the ads, clips, and extra SDKs the official app drags along.

![zvu dark](assets/zvu-dark.png)

![zvu light](assets/zvu-light.png)

## What it does

- Streams **My Wave** (auto-fetches the next batch before the queue runs out), **Liked** tracks, **Playlists**, and **Search**.
- Pure Rust audio playback (`rodio` + `symphonia` for MP3/AAC/FLAC/OGG) with seeking and volume control.
- Embeds `cava` directly in the UI with 3 modes (bars with peak-hold, mirrored waveform, blocks).
- Renders album covers via Sixel / Kitty graphics (falls back to half-blocks on terminals without pixel support).
- Synced LRC lyrics with a fullscreen focus mode (`z`).
- Switchable audio quality (`320k` / `192k` / `128k`).
- Adaptive theming that follows your terminal palette by default, plus explicit `vantablack` and `white` presets.

## Requirements

- `cava`
- `alsa-lib` headers (`alsa-lib` on Arch, `libasound2-dev` on Debian/Ubuntu)
- `rustc` and `cargo` to build from source
- A terminal with Sixel or Kitty graphics support (like `foot`, `kitty`, or `ghostty`) if you want crisp album art

## Build & install

```bash
git clone https://github.com/Nurmuhammad-Xusanov/zvu.git
cd zvu
cargo build --release
cp target/release/zvu ~/.local/bin/
```

## Android app

![zvu android](assets/zvu-android.png)

The Android client targets Android 16 (API 36, `minSdk 26`) and keeps memory usage low by streaming audio with a 4 MB buffer, sharing a single OkHttp pool, and caching covers as `RGB_565` with a 6 MB cap.

What's in it:
- My Wave with a smooth circular visualizer and mood/activity/style/language filters, plus dislike.
- Home feed (daily mixes, new releases, chart), Liked, Playlists (create, rename, delete, add tracks), History, Search (tracks, artists, albums, playlists), and Queue (reorder/remove).
- Clickable Artist and Album pages, including local listening time per artist and a private **zvu Rewind** summary.
- Private local audio import (MP3/FLAC with embedded cover art) — visible only inside `zvu`, assignable to Liked or any playlist.
- Full-screen background cava-style visualizer on Now Playing (double-tap the cover to toggle, persists across tracks).
- 10-band EQ (`31 Hz – 16 kHz`), bass boost, stereo/virtualizer, preamp, volume normalization, crossfade (`0–12s`), playback speed (`0.5x–2x`), and sleep timer.
- Synced LRC lyrics (tap any line to seek).
- Save tracks directly to `Music/zvu/` via MediaStore (no storage permission needed on Android 10+).
- Minimal Story Share Card with real album art for Telegram / Instagram Stories.
- Monochrome home screen widget (`4×1`), background playback with lock-screen, Bluetooth, and status bar controls.
- Adaptive, Vantablack, and White themes, plus `64k` / `128k` / `192k` / `320k` / `FLAC` quality options.
- No analytics, no ads, `allowBackup="false"`.

### Download

Grab the latest APK from [Releases](https://github.com/Nurmuhammad-Xusanov/zvu/releases/latest) (`zvu-v0.2.0.apk`, ~3.1 MB) or install it with `adb`:

```bash
adb install -r zvu-v0.2.0.apk
```

For automatic updates, add the GitHub repo URL to **Obtainium**.

| Metric | Official Yandex Music | zvu v0.2.0 |
| --- | --- | --- |
| APK size | ~150+ MB | **3.1 MB** |
| Cold launch | ~1–2 s | **~280 ms** |
| App heap (Java + Native + Code) | ~250–500 MB | **~55 MB** |
| Ads / clips / analytics SDKs | Yes | **None** |

### Build from source

```bash
cd android
./gradlew assembleRelease
```

The signed APK ends up at `android/app/build/outputs/apk/release/app-release.apk`.

## Token setup

You need an active Yandex Plus subscription for full track playback.

### Android (easiest)

1. Open **zvu** and tap **Open Yandex Login**.
2. Log in to your Yandex account and tap **Allow** / **Authorize**.
3. The browser will redirect to a page whose URL looks like:
   ```text
   https://music.yandex.ru/#access_token=y0_AgAAAA...&token_type=bearer...
   ```
4. Immediately tap the browser **address bar**, copy the **entire URL** (you do not need to trim it), go back to **zvu**, paste it into the token box, and tap **Connect**.
   - `zvu` extracts `access_token=...` automatically.

**If you can't copy it in time (common on mobile browsers):**
- Some browsers reload or strip the `#access_token=...` part right after redirecting.
- Turn on **Airplane mode** or quickly tap the **Stop (`X`)** button as soon as the address bar changes, then copy the URL.
- Or copy it on a **PC/laptop browser** and send only the `y0_...` token to your phone (e.g., via Saved Messages in Telegram).
- Make sure you're opening the link in a regular browser (Chrome, Firefox, Samsung Internet), not an in-app WebView like Telegram's built-in browser.

### Desktop (Linux)

1. Log into Yandex in your browser and open:
   `https://oauth.yandex.ru/authorize?response_type=token&client_id=23cabbbdc6cd418abb4b39c32c41195d`
2. Approve access and copy the `access_token=...` value from the redirect URL.
3. Paste it when `zvu` asks on first launch (saved to `~/.config/zvu/config.toml`), or pass it via `YANDEX_MUSIC_TOKEN` in your environment.

## Controls

Press `h` inside the desktop app anytime to open the controls overlay.

| Key | Action |
| --- | --- |
| `1` - `5` / `Tab` | Switch tabs (My Wave, Liked, Playlists, Search, Queue) |
| `j` / `k` or `↑` / `↓` | Move selection (`g` / `G` for top/bottom) |
| `Enter` | Play track or open playlist |
| `Space` | Play / pause |
| `n` / `p` | Next / previous track |
| `←` / `→` (`l`) | Seek -5s / +5s |
| `+` / `-` | Volume up / down |
| `S` / `x` | Shuffle-play the current list |
| `s` / `r` | Toggle shuffle / cycle repeat |
| `f` | Like or unlike the current track |
| `d` | Save current/selected track to `~/Music/zvu` |
| `a` | Add selected track to queue |
| `/` | Search or filter the current list |
| `z` / `L` | Toggle lyrics focus mode |
| `v` | Cycle cava style |
| `Q` | Cycle audio quality (`320k` / `192k` / `128k`) |
| `t` | Cycle theme (`Adaptive` / `Vantablack` / `White`) |
| `w` | Refresh My Wave |
| `h` / `?` | Open help & status window |
| `q` | Quit |
