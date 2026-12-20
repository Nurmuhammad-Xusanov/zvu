# zvu

A small Yandex Music client for the terminal, written in Rust. Plays audio natively with `rodio` + `symphonia` (no external player needed) and uses `cava` for the spectrum visualizer.

I built this because I wanted something fast and low on RAM that blends into both pure-black (`vantablack`) and light (`white`) terminal themes without visual clutter.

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

## Token setup

On first launch `zvu` will ask for your Yandex Music OAuth token and save it to `~/.config/zvu/config.toml`. You can also pass it via `YANDEX_MUSIC_TOKEN` in your environment.

To grab a token:

1. Log into Yandex in your browser and open:
   `https://oauth.yandex.ru/authorize?response_type=token&client_id=23cabbbdc6cd418abb4b39c32c41195d`
2. Approve access and copy the `access_token=...` value from the redirect URL.

## Controls

Press `h` inside the app anytime to open the controls overlay.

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
| `a` | Add selected track to queue |
| `/` | Search or filter the current list |
| `z` / `L` | Toggle lyrics focus mode |
| `v` | Cycle cava style |
| `Q` | Cycle audio quality (`320k` / `192k` / `128k`) |
| `t` | Cycle theme (`Adaptive` / `Vantablack` / `White`) |
| `w` | Refresh My Wave |
| `h` / `?` | Open help & status window |
| `q` | Quit |
