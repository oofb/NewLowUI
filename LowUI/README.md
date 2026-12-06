# LowUI

Clean, minimal, highly customizable Fabric main menu for **Minecraft Java 26.3** (inspired by HorizonUI).

- Live backgrounds: drop **GIF / MP4 / WEBM / MKV / MOV / PNG / JPG / WEBP** onto the game window
- Drop **MP3 / OGG / WAV / FLAC / M4A / OPUS** audio the same way (48 kHz, 16-bit, looped, fade-in)
- Everything is decoded by **FFmpeg** (60 / 90 / 120 fps and up to 2160p, configurable)
- Hover animations on all four screen edges + animated buttons
- Only the default Minecraft font, no extra assets

## Build the jar on GitHub

1. Create an empty repo and upload/push the **contents** of this zip (the `.github` folder must be in the repo root).
2. Open the **Actions** tab. The `build` workflow runs on every push (JDK 25).
3. Download the artifact **LowUI-jar**. Use the jar named `LowUI-1.0.0.jar` (not `-sources`).
4. Put it in `.minecraft/mods` together with **Fabric API for 26.3**.

Local build: JDK 25, then `./gradlew build` -> `build/libs/LowUI-1.0.0.jar`.

Versions are pinned in `gradle.properties` (copied from the official `fabric-example-mod` branch `26.3`:
Loom `1.19-SNAPSHOT`, Loader `0.20.1`, Fabric API `0.169.0+26.3`). If Gradle says one is missing,
check https://fabricmc.net/develop and bump the number.

## FFmpeg

Pick one:

- **After install:** copy `ffmpeg.exe` into `.minecraft/lowui/ffmpeg/` (an unzipped ffmpeg folder also works, LowUI searches it).
- **Bundled in the jar:** put `ffmpeg.exe` into `src/main/resources/lowui/ffmpeg/` before building. On first launch it is
  copied to `.minecraft/lowui/ffmpeg/`. GitHub refuses files over 100 MB, so use a slim ffmpeg build for this.
- Or have `ffmpeg` on your PATH.

## Use it

Start the game. LowUI replaces the title screen. Folders live in `.minecraft/lowui/`:

```
lowui/
  media/    backgrounds (gif, mp4, png ...)
  audio/    music files
  ffmpeg/   ffmpeg.exe
  config.json
```

| Mouse goes to | What happens |
|---|---|
| Top edge | Bar: Customize, Media Folder, Audio Folder, Reload |
| Bottom edge | Media controls: background prev/next, pause, audio prev/next, volume, mute |
| Right edge | Library: click any background or audio file to switch |
| Left edge | Glow hint (and the menu slides in if "Menu visibility: Left edge" is on) |

Drag and drop works anywhere on the window while the LowUI menu is open. The dropped file is copied into the right
folder and selected immediately.

**Customize** (menu button): menu position (left / center / right), button style (bar / box / underline / minimal),
accent color, dim, logo, text shadow, scale mode (cover / contain), max resolution, max FPS, random background,
audio file, volume, video's own sound, animation speed, parallax, edge panels, intro animation, press flash.
Click the left half of a value for previous, the right half for next. The logo text and any hex accent color
can be edited in `config.json`.

## Performance

RGBA frames travel through a pipe: 1080p60 is about 500 MB/s, 1440p120 about 1.8 GB/s. If the menu stutters,
lower **Max resolution** or **Max FPS** in Customize. The decoder never goes above the source video's own fps.
Decoding pauses by itself while the menu is not on screen, and everything stops once you join a world.

## Notes

- Audio plays through Java Sound, so the Minecraft music slider does not affect it. Set vanilla music to 0 in
  Options > Music & Sounds if you do not want both.
- Menu buttons: Singleplayer, Multiplayer, Options, Customize, Quit.
