# LowUI

A clean, minimal, animated title screen for **Minecraft 26.3 (Fabric)**.

- Drag and drop **GIF, MP4, MKV, WEBM, MOV, PNG, JPG** onto the menu to set your background
- Drag and drop **MP3, OGG, WAV, FLAC, M4A** for music (48 kHz 16-bit stereo, looped)
- 30 / 60 / 90 / 120 FPS playback, quality up to 2160p, optional frame interpolation
- Text **glows in a colour taken from your background** (or pick a fixed colour)
- Hover animations on every button (highlight sweeps in from the side the mouse enters)
- Edge animations when the mouse reaches the left, right, top or bottom of the screen, plus mouse parallax
- Default Minecraft font only
- Everything is adjustable in the **Settings** button (top right)

## Build the jar on GitHub

1. Create a repo and upload everything in this folder (keep `.github/workflows/build.yml`).
2. Open the **Actions** tab, choose **Build LowUI**, press **Run workflow**
   (it also runs on every push to `main`).
3. When it finishes, open the run and download the **LowUI-jar** artifact.
4. Put the jar in `.minecraft/mods` together with Fabric API.

If you build locally instead: install JDK 25 and Gradle 9.6, then run `gradle build`.
The jar appears in `build/libs/`.

## FFmpeg

LowUI uses FFmpeg to decode everything. Any one of these works:

- **Drag `ffmpeg.exe` onto the LowUI screen in game** (easiest, it installs itself)
- Put it in `.minecraft/config/lowui/ffmpeg/ffmpeg.exe`
- Put it inside the jar before building: `src/main/resources/lowui/bin/ffmpeg.exe`
  (it is extracted on first launch; GitHub rejects single files over 100 MB, so use an "essentials" build)
- Or install FFmpeg system-wide so it is on your PATH

Get Windows builds from https://www.gyan.dev/ffmpeg/builds/ (use the `essentials` zip, take `bin/ffmpeg.exe`).

## Files

Everything lives in `.minecraft/config/lowui/`:

- `backgrounds/` your GIF / MP4 / PNG files
- `audio/` your music files
- `config.json` settings
- `ffmpeg.log` errors from FFmpeg, if a file will not play

## Notes

- Interpolation (`mci`) makes low-fps videos smoother but uses a lot of CPU. Leave it off for 60 fps sources.
- Minecraft's own menu music still plays. Turn Music down in vanilla options if you want only your audio.
- Mods button appears when Mod Menu is installed.
